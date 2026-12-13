package moe.crx.overport.app

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import moe.crx.overport.app.composables.AppContent
import moe.crx.overport.app.model.MainViewModel
import moe.crx.overport.app.model.QuestLibraryViewModel
import java.io.InputStream
import java.io.OutputStream

class MainActivity : ComponentActivity() {
    companion object {
        const val APK_MIMETYPE = "application/vnd.android.package-archive"
    }

    private val externalAuthCallbackChannel = Channel<String>(Channel.BUFFERED)
    private val resumeSignalChannel = Channel<Unit>(Channel.CONFLATED)
    private val permissionSnapshotFlow = MutableStateFlow(PlatformPermissionSnapshot())
    private lateinit var inputTracker: AndroidInputTracker
    private lateinit var platformBridge: AndroidPlatformAppBridge

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        platformBridge = AndroidPlatformAppBridge(applicationContext)
        refreshPermissions()
        inputTracker = AndroidInputTracker(applicationContext)
        inputTracker.start()
        setTheme(R.style.Theme_Overport)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        handleIncomingIntent(intent)
        setContent {
            ActivityContent(this)
        }
    }

    private fun refreshPermissions() {
        if (::platformBridge.isInitialized) {
            permissionSnapshotFlow.value = platformBridge.currentPermissionSnapshot()
        }
    }

    override fun onDestroy() {
        if (::inputTracker.isInitialized) {
            inputTracker.stop()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (::inputTracker.isInitialized) {
            inputTracker.refreshConnectedDevices()
        }
        refreshPermissions()
        resumeSignalChannel.trySend(Unit)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::inputTracker.isInitialized && inputTracker.onKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (::inputTracker.isInitialized && inputTracker.onGenericMotionEvent(event)) {
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (::inputTracker.isInitialized) {
            inputTracker.onTouchEvent(event)
        }
        return super.dispatchTouchEvent(event)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val dataString = intent?.dataString ?: return
        if (dataString.startsWith("oculus://", ignoreCase = true)) {
            externalAuthCallbackChannel.trySend(dataString)
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        val queried = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (col >= 0) cursor.getString(col) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        val raw = queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfter(':')?.substringAfterLast('/')
            ?: "application.apk"
        return raw.substringAfterLast('/').substringAfterLast('\\').ifBlank { "application.apk" }
    }

    @SuppressLint("Recycle")
    @Composable
    private fun ActivityContent(activity: MainActivity) {
        val requestEyeTrackingLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            refreshPermissions()
        }
        val viewModel: MainViewModel = viewModel { MainViewModel(activity.filesDir, BitmapIconResizer) }
        val libraryViewModel: QuestLibraryViewModel = viewModel {
            QuestLibraryViewModel(activity.filesDir, activity.platformBridge)
        }
        val activeAndroidBridge = libraryViewModel.platformBridge as? AndroidPlatformAppBridge
        val inputSnapshot by inputTracker.snapshot.collectAsState()
        val permissionSnapshot by permissionSnapshotFlow.collectAsState()
        val openFlow = remember { MutableSharedFlow<Pair<String, InputStream>?>(extraBufferCapacity = 1) }
        val saveFlow = remember { MutableSharedFlow<OutputStream?>(extraBufferCapacity = 1) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(activeAndroidBridge) {
            activeAndroidBridge?.eyeTrackingPermissionRequests?.collect {
                runCatching {
                    requestEyeTrackingLauncher.launch(AndroidPlatformAppBridge.PICO_EYE_TRACKING_PERMISSION)
                }
            }
        }

        LaunchedEffect(Unit) {
            externalAuthCallbackChannel.receiveAsFlow().collect { uri ->
                libraryViewModel.handleExternalCallbackUri(uri)
            }
        }

        LaunchedEffect(Unit) {
            resumeSignalChannel.receiveAsFlow().collect {
                libraryViewModel.refreshInstalledStates()
            }
        }

        val openApkFile = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            val stream = uri?.let {
                runCatching { activity.contentResolver.openInputStream(it) }.getOrNull()
            }
            if (uri == null || stream == null) {
                scope.launch {
                    openFlow.emit(null)
                }
                return@rememberLauncherForActivityResult
            }

            val fileName = resolveDisplayName(uri)

            scope.launch {
                openFlow.emit(fileName to stream)
            }
        }

        val saveApkFile = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(APK_MIMETYPE)
        ) { uri ->
            val stream = uri?.let {
                runCatching { activity.contentResolver.openOutputStream(it) }.getOrNull()
            }
            if (uri == null || stream == null) {
                scope.launch {
                    saveFlow.emit(null)
                }
                return@rememberLauncherForActivityResult
            }

            scope.launch {
                saveFlow.emit(stream)
            }
        }

        AppContent(
            viewModel = viewModel,
            libraryViewModel = libraryViewModel,
            openFile = { openApkFile.launch(arrayOf(APK_MIMETYPE)) },
            saveFile = { name -> saveApkFile.launch(name) },
            openFlow = openFlow,
            saveFlow = saveFlow,
            inputSnapshot = inputSnapshot,
            permissionSnapshot = permissionSnapshot,
            inputCommands = inputTracker.commands,
            onSelectInputMode = { mode -> inputTracker.selectMode(mode) },
        )
    }
}
