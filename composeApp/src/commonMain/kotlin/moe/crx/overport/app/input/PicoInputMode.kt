package moe.crx.overport.app.input

import androidx.compose.runtime.compositionLocalOf

enum class PicoInputMode {
    EYE_HAND,
    CONTROLLER,
    SMARTYPE_KEYBOARD,
}

data class InputDeviceSnapshot(
    val activeMode: PicoInputMode = PicoInputMode.EYE_HAND,
    val controllerConnected: Boolean = false,
    val smartypeConnected: Boolean = false,
    val smartypeDeviceName: String? = null,
    val eyeHandAvailable: Boolean = true,
)

sealed class PicoInputCommand {
    data class SwitchTab(val index: Int) : PicoInputCommand()
    data object NextTab : PicoInputCommand()
    data object PreviousTab : PicoInputCommand()
    data object FocusSearch : PicoInputCommand()
    data object Refresh : PicoInputCommand()
    data object OpenLogin : PicoInputCommand()
    data object NavigateBack : PicoInputCommand()
    data class ScrollVertical(val deltaPx: Float) : PicoInputCommand()
}

val LocalPicoInputMode = compositionLocalOf { PicoInputMode.EYE_HAND }
val LocalInputSnapshot = compositionLocalOf { InputDeviceSnapshot() }
