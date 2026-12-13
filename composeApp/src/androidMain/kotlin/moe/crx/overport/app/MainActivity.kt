package moe.crx.overport.app

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableSharedFlow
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

    private val externalAuthCallbackFlow = MutableSharedFlow<String>(extraBufferCapacity = 4)
    private val resumeSignalFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTheme(R.style.Theme_Overport)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        handleIncomingIntent(intent)
        setContent {
            ActivityContent(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumeSignalFlow.tryEmit(Unit)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val dataString = intent?.dataString ?: return
        if (dataString.startsWith("oculus://", ignoreCase = true)) {
            externalAuthCallbackFlow.tryEmit(dataString)
        }
    }

    @SuppressLint("Recycle")
    @Composable
    private fun ActivityContent(activity: MainActivity) {
        val platformBridge = remember { AndroidPlatformAppBridge(activity.applicationContext) }
        val viewModel: MainViewModel = viewModel { MainViewModel(activity.filesDir, BitmapIconResizer) }
        val libraryViewModel: QuestLibraryViewModel = viewModel {
            QuestLibraryViewModel(activity.filesDir, platformBridge)
        }
        val openFlow = remember { MutableSharedFlow<Pair<String, InputStream>?>() }
        val saveFlow = remember { MutableSharedFlow<OutputStream?>() }
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            externalAuthCallbackFlow.collect { uri ->
                libraryViewModel.handleExternalCallbackUri(uri)
            }
        }

        LaunchedEffect(Unit) {
            resumeSignalFlow.collect {
                libraryViewModel.refreshInstalledStates()
            }
        }

        val openApkFile = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri == null) {
                scope.launch {
                    openFlow.emit(null)
                }
                return@rememberLauncherForActivityResult
            }

            val stream = activity.contentResolver.openInputStream(uri) ?: return@rememberLauncherForActivityResult
            val fileName = uri.lastPathSegment?.substringAfter(':') ?: "application.apk"

            scope.launch {
                openFlow.emit(fileName to stream)
            }
        }

        val saveApkFile = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(APK_MIMETYPE)
        ) { uri ->
            if (uri == null) {
                scope.launch {
                    saveFlow.emit(null)
                }
                return@rememberLauncherForActivityResult
            }

            val stream = activity.contentResolver.openOutputStream(uri) ?: return@rememberLauncherForActivityResult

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
        )
    }
}
