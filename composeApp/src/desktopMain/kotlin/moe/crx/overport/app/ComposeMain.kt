package moe.crx.overport.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.lifecycle.viewmodel.compose.viewModel
import com.formdev.flatlaf.util.SystemFileChooser
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import moe.crx.overport.app.composables.AppContent
import moe.crx.overport.app.i18n.AppLanguageStore
import moe.crx.overport.app.i18n.stringsFor
import moe.crx.overport.app.input.InputDeviceSnapshot
import moe.crx.overport.app.input.PicoInputMode
import moe.crx.overport.app.model.MainViewModel
import moe.crx.overport.app.model.QuestLibraryViewModel
import moe.crx.overport.utils.DesktopUtil.defaultWorkspace
import moe.crx.overport.utils.ImageIOIconResizer
import org.jetbrains.compose.resources.painterResource
import overportapp.composeapp.generated.resources.Res
import overportapp.composeapp.generated.resources.picoquest_icon
import java.awt.datatransfer.DataFlavor
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
fun main(args: Array<String>) = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "PicoQuest",
        icon = painterResource(Res.drawable.picoquest_icon),
    ) {
        val dataDir = defaultWorkspace()
        dataDir.mkdirs()

        val languageStore = remember(dataDir) { AppLanguageStore(dataDir) }
        val platformBridge = remember { DesktopPlatformAppBridge() }
        val viewModel: MainViewModel = viewModel { MainViewModel(dataDir, ImageIOIconResizer) }
        val libraryViewModel: QuestLibraryViewModel = viewModel {
            QuestLibraryViewModel(dataDir, platformBridge)
        }
        val openFlow = remember { MutableSharedFlow<Pair<String, InputStream>?>(extraBufferCapacity = 1) }
        val saveFlow = remember { MutableSharedFlow<OutputStream?>(extraBufferCapacity = 1) }
        var lastOpenedDirectory by remember { mutableStateOf("") }
        var desktopInputMode by remember { mutableStateOf(PicoInputMode.SMARTYPE_KEYBOARD) }
        val scope = rememberCoroutineScope()

        fun openFile(file: File?) {
            if (file == null || !file.isFile) {
                scope.launch {
                    openFlow.emit(null)
                }
                return
            }

            scope.launch {
                val stream = runCatching { FileInputStream(file) }.getOrNull()
                if (stream == null) {
                    openFlow.emit(null)
                } else {
                    lastOpenedDirectory = file.absoluteFile.parentFile?.absolutePath ?: ""
                    openFlow.emit(file.name to stream)
                }
            }
        }

        val dragAndDropTarget = remember {
            object : DragAndDropTarget {
                override fun onDrop(event: DragAndDropEvent): Boolean {
                    val value: List<File>? = event.awtTransferable
                        .takeIf { it.isDataFlavorSupported(DataFlavor.javaFileListFlavor) }
                        ?.getTransferData(DataFlavor.javaFileListFlavor)
                        ?.let { it as? List<*> }
                        ?.filterIsInstance<File>()

                    if (value?.size == 1) {
                        scope.launch {
                            openFile(value.first())
                        }

                        return true
                    }

                    return false
                }
            }
        }

        LaunchedEffect(args) {
            if (args.isNotEmpty()) {
                openFile(File(args.first()))
            }
        }

        Box(
            modifier = Modifier.fillMaxSize().dragAndDropTarget(
                shouldStartDragAndDrop = { !viewModel.working && !viewModel.isApkLoaded() },
                target = dragAndDropTarget
            )
        ) {
            AppContent(
                viewModel = viewModel,
                libraryViewModel = libraryViewModel,
                openFile = {
                    val fileDialog = SystemFileChooser().apply {
                        dialogTitle = stringsFor(languageStore.load()).selectApkToBegin
                        if (lastOpenedDirectory.isNotBlank()) {
                            currentDirectory = File(lastOpenedDirectory)
                        }
                        selectedFile = null
                    }

                    val file = if (fileDialog.showOpenDialog(window) != SystemFileChooser.APPROVE_OPTION) null else {
                        fileDialog.selectedFile
                    }

                    openFile(file)
                },
                saveFile = { name ->
                    val fileDialog = SystemFileChooser().apply {
                        dialogTitle = stringsFor(languageStore.load()).selectApkToBegin
                        if (lastOpenedDirectory.isNotBlank()) {
                            currentDirectory = File(lastOpenedDirectory)
                        }
                        selectedFile = File(lastOpenedDirectory.ifBlank { "." }, name)
                    }

                    val file = if (fileDialog.showSaveDialog(window) != SystemFileChooser.APPROVE_OPTION) null else {
                        fileDialog.selectedFile
                    }

                    scope.launch {
                        val stream = file?.let { runCatching { FileOutputStream(it) }.getOrNull() }
                        saveFlow.emit(stream)
                    }
                },
                openFlow = openFlow,
                saveFlow = saveFlow,
                inputSnapshot = InputDeviceSnapshot(
                    activeMode = desktopInputMode,
                    controllerConnected = false,
                    smartypeConnected = true,
                    smartypeDeviceName = "Desktop Keyboard",
                    eyeHandAvailable = false,
                ),
                onSelectInputMode = { desktopInputMode = it },
            )
        }
    }
}
