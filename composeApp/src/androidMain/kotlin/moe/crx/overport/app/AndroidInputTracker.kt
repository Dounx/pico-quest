package moe.crx.overport.app

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.crx.overport.app.input.InputDeviceSnapshot
import moe.crx.overport.app.input.PicoInputCommand
import moe.crx.overport.app.input.PicoInputMode
import kotlin.math.abs

class AndroidInputTracker(context: Context) : InputManager.InputDeviceListener {
    private data class CachedDeviceClass(
        val isController: Boolean,
        val isSmartypeOrKeyboard: Boolean,
        val isVirtual: Boolean,
    )

    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private val deviceClassCache = mutableMapOf<Int, CachedDeviceClass>()
    private val _snapshot = MutableStateFlow(InputDeviceSnapshot())
    val snapshot: StateFlow<InputDeviceSnapshot> = _snapshot.asStateFlow()

    val commands = MutableSharedFlow<PicoInputCommand>(extraBufferCapacity = 16)

    fun start() {
        refreshConnectedDevices()
        inputManager.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
    }

    fun stop() {
        inputManager.unregisterInputDeviceListener(this)
        deviceClassCache.clear()
    }

    fun selectMode(mode: PicoInputMode) {
        _snapshot.value = _snapshot.value.copy(activeMode = mode)
    }

    private fun classifyDevice(deviceId: Int, device: InputDevice?, sources: Int): CachedDeviceClass {
        if (deviceId >= 0) {
            deviceClassCache[deviceId]?.let { return it }
        }
        val resolvedDevice = device ?: if (deviceId >= 0) inputManager.getInputDevice(deviceId) else null
        val nameLower = resolvedDevice?.name?.lowercase() ?: ""
        val effectiveSources = resolvedDevice?.sources ?: sources
        val classified = CachedDeviceClass(
            isController = isControllerSource(effectiveSources, nameLower),
            isSmartypeOrKeyboard = resolvedDevice != null &&
                !resolvedDevice.isVirtual &&
                isSmartypeOrKeyboardSource(resolvedDevice, effectiveSources, nameLower),
            isVirtual = resolvedDevice?.isVirtual ?: true,
        )
        if (deviceId >= 0 && resolvedDevice != null) {
            deviceClassCache[deviceId] = classified
        }
        return classified
    }

    fun refreshConnectedDevices() {
        deviceClassCache.clear()
        var hasController = false
        var hasSmartype = false
        var smartypeName: String? = null

        inputManager.inputDeviceIds.forEach { deviceId ->
            val device = inputManager.getInputDevice(deviceId) ?: return@forEach
            val sources = device.sources
            val nameLower = device.name.lowercase()
            val isController = isControllerSource(sources, nameLower)
            val isSmartype = !device.isVirtual && isSmartypeOrKeyboardSource(device, sources, nameLower)
            deviceClassCache[deviceId] = CachedDeviceClass(
                isController = isController,
                isSmartypeOrKeyboard = isSmartype,
                isVirtual = device.isVirtual,
            )
            if (device.isVirtual) {
                return@forEach
            }
            if (isController) {
                hasController = true
            }
            if (isSmartype) {
                hasSmartype = true
                if (smartypeName == null || nameLower.contains("smartype")) {
                    smartypeName = device.name
                }
            }
        }

        val current = _snapshot.value
        val nextActive = when {
            hasSmartype && !current.smartypeConnected -> PicoInputMode.SMARTYPE_KEYBOARD
            hasController && !current.controllerConnected -> PicoInputMode.CONTROLLER
            else -> current.activeMode
        }

        _snapshot.value = current.copy(
            activeMode = nextActive,
            controllerConnected = hasController,
            smartypeConnected = hasSmartype,
            smartypeDeviceName = smartypeName,
            eyeHandAvailable = true,
        )
    }

    fun onKeyEvent(event: KeyEvent): Boolean {
        val sources = event.source
        val deviceClass = classifyDevice(event.deviceId, event.device, sources)

        when {
            isControllerKeyCode(event.keyCode) || deviceClass.isController -> {
                updateActiveMode(PicoInputMode.CONTROLLER)
            }
            deviceClass.isSmartypeOrKeyboard -> {
                updateActiveMode(PicoInputMode.SMARTYPE_KEYBOARD)
            }
        }

        if (event.action != KeyEvent.ACTION_DOWN) {
            return false
        }

        val command = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_L1 -> PicoInputCommand.PreviousTab
            KeyEvent.KEYCODE_BUTTON_R1 -> PicoInputCommand.NextTab
            KeyEvent.KEYCODE_BUTTON_B -> PicoInputCommand.NavigateBack
            KeyEvent.KEYCODE_BUTTON_X -> PicoInputCommand.Refresh
            KeyEvent.KEYCODE_BUTTON_Y -> PicoInputCommand.FocusSearch
            else -> null
        }

        if (command != null) {
            commands.tryEmit(command)
            return true
        }
        return false
    }

    fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val sources = event.source
        val deviceClass = classifyDevice(event.deviceId, event.device, sources)
        val isTouchpadOrMouse = (sources and InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD ||
            (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE

        when {
            deviceClass.isController -> {
                updateActiveMode(PicoInputMode.CONTROLLER)
                if (event.action == MotionEvent.ACTION_MOVE) {
                    val rightStickY = event.getAxisValue(MotionEvent.AXIS_RZ)
                    val leftStickY = event.getAxisValue(MotionEvent.AXIS_Y)
                    val axis = if (abs(rightStickY) > 0.25f) rightStickY else if (abs(leftStickY) > 0.35f) leftStickY else 0f
                    if (axis != 0f) {
                        commands.tryEmit(PicoInputCommand.ScrollVertical(axis * 48f))
                        return true
                    }
                }
            }
            isTouchpadOrMouse -> {
                updateActiveMode(PicoInputMode.SMARTYPE_KEYBOARD)
                if (event.action == MotionEvent.ACTION_SCROLL) {
                    val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                    if (vScroll != 0f) {
                        commands.tryEmit(PicoInputCommand.ScrollVertical(-vScroll * 96f))
                    }
                }
            }
            event.action == MotionEvent.ACTION_HOVER_MOVE || event.action == MotionEvent.ACTION_HOVER_ENTER -> {
                if (!deviceClass.isController && !isTouchpadOrMouse) {
                    updateActiveMode(PicoInputMode.EYE_HAND)
                }
            }
        }
        return false
    }

    fun onTouchEvent(event: MotionEvent) {
        val sources = event.source
        val deviceClass = classifyDevice(event.deviceId, event.device, sources)
        when {
            deviceClass.isController -> updateActiveMode(PicoInputMode.CONTROLLER)
            (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ||
                (sources and InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD -> {
                updateActiveMode(PicoInputMode.SMARTYPE_KEYBOARD)
            }
            else -> updateActiveMode(PicoInputMode.EYE_HAND)
        }
    }

    override fun onInputDeviceAdded(deviceId: Int) {
        refreshConnectedDevices()
    }

    override fun onInputDeviceRemoved(deviceId: Int) {
        refreshConnectedDevices()
    }

    override fun onInputDeviceChanged(deviceId: Int) {
        refreshConnectedDevices()
    }

    private fun updateActiveMode(mode: PicoInputMode) {
        if (_snapshot.value.activeMode != mode) {
            _snapshot.value = _snapshot.value.copy(activeMode = mode)
        }
    }

    private fun isControllerSource(sources: Int, nameLower: String): Boolean {
        val hasGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        val hasJoystick = (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        val hasControllerName = nameLower.contains("controller") || nameLower.contains("gamepad")
        return hasGamepad || hasJoystick || hasControllerName
    }

    private fun isSmartypeOrKeyboardSource(device: InputDevice, sources: Int, nameLower: String): Boolean {
        val hasAlphaKeyboard = (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
            device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
        val hasTouchpad = (sources and InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD
        val hasSmartypeName = nameLower.contains("smartype") || nameLower.contains("pico keyboard")
        return hasAlphaKeyboard || hasTouchpad || hasSmartypeName
    }

    private fun isControllerKeyCode(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_BUTTON_A ||
            keyCode == KeyEvent.KEYCODE_BUTTON_B ||
            keyCode == KeyEvent.KEYCODE_BUTTON_X ||
            keyCode == KeyEvent.KEYCODE_BUTTON_Y ||
            keyCode == KeyEvent.KEYCODE_BUTTON_L1 ||
            keyCode == KeyEvent.KEYCODE_BUTTON_R1 ||
            keyCode == KeyEvent.KEYCODE_BUTTON_L2 ||
            keyCode == KeyEvent.KEYCODE_BUTTON_R2 ||
            keyCode == KeyEvent.KEYCODE_BUTTON_THUMBL ||
            keyCode == KeyEvent.KEYCODE_BUTTON_THUMBR
    }
}
