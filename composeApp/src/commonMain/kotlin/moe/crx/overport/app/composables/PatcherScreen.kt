package moe.crx.overport.app.composables

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.model.MainViewModel
import moe.crx.overport.app.model.PatcherProgressStage
import moe.crx.overport.foveation.FoveationPreferences
import moe.crx.overport.utils.CantCheckoutException
import java.io.InputStream
import java.io.OutputStream

private data class LatchedApkMetadata(
    val name: String,
    val packageName: String,
    val version: String,
    val icon: ImageBitmap?,
)

@Composable
fun PatcherScreen(
    viewModel: MainViewModel,
    snackbarHostState: SnackbarHostState,
    openFile: () -> Unit,
    saveFile: (String) -> Unit,
    pendingInputFile: Pair<String, InputStream>?,
    onClearPendingInputFile: () -> Unit,
    saveFlow: MutableSharedFlow<OutputStream?>,
    foveationPreferences: FoveationPreferences = FoveationPreferences(),
    patchListState: LazyListState = rememberLazyListState(),
) {
    val strings = LocalAppStrings.current
    val currentStrings by rememberUpdatedState(strings)
    val scope = rememberCoroutineScope()
    var errorMessage by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    var patches by remember { mutableStateOf<Map<String, List<String>>>(mapOf()) }

    val inProgress = viewModel.working || viewModel.isApkLoaded()
    val isPatcherVisible = !viewModel.working && viewModel.isApkLoaded()
    val progressLabel = when (viewModel.currentProgressStage) {
        PatcherProgressStage.PREPARING -> strings.progressPreparing
        PatcherProgressStage.DECOMPILING -> strings.progressDecompiling
        PatcherProgressStage.PATCHING -> strings.progressPatching
        PatcherProgressStage.COMPILING -> strings.progressCompiling
        PatcherProgressStage.CLEANING -> strings.progressCleaning
        null -> null
    }
    var lastProgressLabel by remember { mutableStateOf<String?>(null) }
    if (progressLabel != null) {
        lastProgressLabel = progressLabel
    } else if (!inProgress) {
        lastProgressLabel = null
    }

    var lastLoadedApk by remember { mutableStateOf<LatchedApkMetadata?>(null) }
    if (isPatcherVisible) {
        lastLoadedApk = LatchedApkMetadata(
            name = viewModel.currentAppName() ?: "",
            packageName = viewModel.currentAppPackage() ?: "",
            version = viewModel.currentAppVersion() ?: "",
            icon = viewModel.currentAppIcon(),
        )
    }

    LaunchedEffect(saveFlow) {
        saveFlow.collect { stream ->
            val outputStream = stream ?: return@collect
            try {
                viewModel.process(patches)
                viewModel.export(outputStream)
                runCatching { outputStream.flush() }
                scope.launch {
                    snackbarHostState.showSnackbar(currentStrings.apkFileExported)
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Throwable) {
                ex.printStackTrace()
                errorMessage = currentStrings.unknownError to ex.stackTraceToString()
            } finally {
                withContext(NonCancellable) {
                    runCatching { outputStream.close() }
                    runCatching { viewModel.cancel() }
                }
            }
        }
    }

    FadeVisibility(!isPatcherVisible) {
        StartingCard(inProgress, lastProgressLabel) {
            openFile()
        }
    }

    FadeVisibility(isPatcherVisible) {
        val apk = lastLoadedApk ?: LatchedApkMetadata("", "", "", null)
        ApplicationInfoContent(
            apk.name,
            apk.packageName,
            apk.version,
            apk.icon,
            defaultFoveation = foveationPreferences,
            listState = patchListState,
            onCancel = {
                scope.launch {
                    viewModel.cancel()
                }
            },
            onConfirm = {
                patches = it
                saveFile(viewModel.patchedName())
            }
        )
    }

    if (pendingInputFile != null && !inProgress) {
        VersionManagerSheet(
            viewModel,
            onCancel = {
                runCatching { pendingInputFile.second.close() }
                onClearPendingInputFile()
            },
            onSelected = {
                val (name, stream) = pendingInputFile
                onClearPendingInputFile()
                scope.launch {
                    try {
                        viewModel.checkout(it, name)
                        viewModel.prepare(stream)
                    } catch (ex: CancellationException) {
                        withContext(NonCancellable) {
                            runCatching { viewModel.cancel() }
                        }
                        throw ex
                    } catch (_: CantCheckoutException) {
                        runCatching { viewModel.cancel() }
                        errorMessage =
                            currentStrings.cantCheckoutTitle to currentStrings.cantCheckoutMessage
                    } catch (ex: Throwable) {
                        ex.printStackTrace()
                        runCatching { viewModel.cancel() }
                        errorMessage = currentStrings.unknownError to ex.stackTraceToString()
                    } finally {
                        runCatching { stream.close() }
                    }
                }
            }
        )
    }

    errorMessage?.let {
        ErrorDialog(it.first, it.second) {
            errorMessage = null
        }
    }

    var lastProgressFloat by remember { mutableFloatStateOf(0f) }
    val currentProgress = viewModel.currentProgressFloat
    if (currentProgress != null) {
        lastProgressFloat = currentProgress.coerceIn(0f, 1f)
    }

    FadeVisibility(currentProgress != null && !isPatcherVisible) {
        val progressAnimation by animateFloatAsState(
            targetValue = lastProgressFloat,
            animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
            label = "patcherTopProgress",
        )
        LinearProgressIndicator(
            { progressAnimation },
            modifier = Modifier.fillMaxWidth(),
            drawStopIndicator = {}
        )
    }
}