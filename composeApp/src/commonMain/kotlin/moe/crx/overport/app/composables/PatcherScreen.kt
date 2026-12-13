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

@Composable
fun PatcherScreen(
    viewModel: MainViewModel,
    snackbarHostState: SnackbarHostState,
    openFile: () -> Unit,
    saveFile: (String) -> Unit,
    openFlow: MutableSharedFlow<Pair<String, InputStream>?>,
    saveFlow: MutableSharedFlow<OutputStream?>,
    foveationPreferences: FoveationPreferences = FoveationPreferences(),
    patchListState: LazyListState = rememberLazyListState(),
) {
    val strings = LocalAppStrings.current
    val currentStrings by rememberUpdatedState(strings)
    val scope = rememberCoroutineScope()
    var inputFile by remember { mutableStateOf<Pair<String, InputStream>?>(null) }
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

    DisposableEffect(Unit) {
        onDispose {
            runCatching { inputFile?.second?.close() }
        }
    }

    LaunchedEffect(openFlow) {
        openFlow.collect { incoming ->
            if (incoming?.second !== inputFile?.second) {
                runCatching { inputFile?.second?.close() }
            }
            inputFile = incoming
        }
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
        StartingCard(inProgress, progressLabel) {
            openFile()
        }
    }

    FadeVisibility(isPatcherVisible) {
        ApplicationInfoContent(
            viewModel.currentAppName() ?: "",
            viewModel.currentAppPackage() ?: "",
            viewModel.currentAppVersion() ?: "",
            viewModel.currentAppIcon(),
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

    if (inputFile != null && !inProgress) {
        VersionManagerSheet(
            viewModel,
            onCancel = {
                runCatching { inputFile?.second?.close() }
                inputFile = null
            },
            onSelected = {
                scope.launch {
                    val (name, stream) = inputFile ?: return@launch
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
                        inputFile = null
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

    FadeVisibility(viewModel.currentProgressFloat != null && !isPatcherVisible) {
        val progressAnimation by animateFloatAsState(
            targetValue = viewModel.currentProgressFloat ?: 0f,
            animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
        )
        LinearProgressIndicator(
            { progressAnimation },
            modifier = Modifier.fillMaxWidth(),
            drawStopIndicator = {}
        )
    }
}