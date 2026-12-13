package moe.crx.overport.app.composables

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import moe.crx.overport.app.LocalOverlayBackHandlerRegistry
import moe.crx.overport.app.LocalPermissionSnapshot
import moe.crx.overport.app.OverlayBackHandlerRegistry
import moe.crx.overport.app.PlatformBackHandler
import moe.crx.overport.app.PlatformPermissionSnapshot
import moe.crx.overport.app.i18n.AppLanguageStore
import moe.crx.overport.app.i18n.LocalAppLanguage
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.i18n.stringsFor
import moe.crx.overport.app.input.InputDeviceSnapshot
import moe.crx.overport.app.input.LocalInputSnapshot
import moe.crx.overport.app.input.LocalPicoInputMode
import moe.crx.overport.app.input.PicoInputCommand
import moe.crx.overport.app.input.PicoInputMode
import moe.crx.overport.app.input.picoGlobalShortcuts
import moe.crx.overport.app.model.AppUpdateViewModel
import moe.crx.overport.app.model.MainViewModel
import moe.crx.overport.app.model.QuestLibraryViewModel
import moe.crx.overport.foveation.FoveationPreferencesStore
import moe.crx.overport.app.theme.OverportTheme
import org.jetbrains.compose.resources.painterResource
import overportapp.composeapp.generated.resources.Res
import overportapp.composeapp.generated.resources.picoquest_icon
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppContent(
    viewModel: MainViewModel,
    libraryViewModel: QuestLibraryViewModel,
    openFile: () -> Unit,
    saveFile: (String) -> Unit,
    openFlow: MutableSharedFlow<Pair<String, InputStream>?>,
    saveFlow: MutableSharedFlow<OutputStream?>,
    inputSnapshot: InputDeviceSnapshot = InputDeviceSnapshot(),
    permissionSnapshot: PlatformPermissionSnapshot = PlatformPermissionSnapshot(
        canRequestPackageInstalls = libraryViewModel.platformBridge.canRequestPackageInstalls(),
        eyeTrackingPermissionGranted = libraryViewModel.platformBridge.isEyeTrackingPermissionGranted(),
    ),
    inputCommands: Flow<PicoInputCommand> = emptyFlow(),
    onSelectInputMode: (PicoInputMode) -> Unit = {},
) {
    val languageStore = remember(viewModel.dataDirectory) { AppLanguageStore(viewModel.dataDirectory) }
    var currentLanguage by remember { mutableStateOf(languageStore.load()) }
    val strings = remember(currentLanguage) { stringsFor(currentLanguage) }
    val foveationStore = remember(viewModel.dataDirectory) { FoveationPreferencesStore(viewModel.dataDirectory) }
    var foveationPreferences by remember { mutableStateOf(foveationStore.load()) }
    val updateViewModel: AppUpdateViewModel = viewModel {
        AppUpdateViewModel(viewModel.dataDirectory, libraryViewModel.platformBridge)
    }

    LaunchedEffect(currentLanguage) {
        Locale.setDefault(currentLanguage.locale)
    }

    OverportTheme(darkTheme = true) {
        val backHandlerRegistry = remember { OverlayBackHandlerRegistry() }
        CompositionLocalProvider(
            LocalPicoInputMode provides inputSnapshot.activeMode,
            LocalInputSnapshot provides inputSnapshot,
            LocalPermissionSnapshot provides permissionSnapshot,
            LocalOverlayBackHandlerRegistry provides backHandlerRegistry,
            LocalAppLanguage provides currentLanguage,
            LocalAppStrings provides strings,
        ) {
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
            var pendingOpenFile by remember { mutableStateOf<Pair<String, InputStream>?>(null) }
            var isSearchFocused by remember { mutableStateOf(false) }
            var focusSearchRequestToken by remember { mutableIntStateOf(0) }
            val searchFocusRequester = remember { FocusRequester() }
            val libraryGridState = rememberLazyGridState()
            val patcherListState = rememberLazyListState()
            val controlsScrollState = rememberScrollState()
            val settingsScrollState = rememberScrollState()
            val updateDialogVisible = updateViewModel.showUpdateDialog && updateViewModel.availableUpdate() != null
            val hasBlockingOverlay = backHandlerRegistry.hasActiveOverlay ||
                libraryViewModel.activeSsoLogin != null ||
                updateDialogVisible
            val tabsEnabled = !viewModel.working && !viewModel.isApkLoaded() && !hasBlockingOverlay
            val totalTabs = 4

            DisposableEffect(Unit) {
                onDispose {
                    runCatching { pendingOpenFile?.second?.close() }
                }
            }

            LaunchedEffect(openFlow) {
                openFlow.collect { incoming ->
                    if (incoming == null) {
                        return@collect
                    }
                    if (viewModel.working || viewModel.isApkLoaded()) {
                        runCatching { incoming.second.close() }
                        return@collect
                    }
                    if (pendingOpenFile?.second !== incoming.second) {
                        runCatching { pendingOpenFile?.second?.close() }
                    }
                    pendingOpenFile = incoming
                    selectedTabIndex = 1
                }
            }

            fun handleInputCommand(command: PicoInputCommand) {
                when (command) {
                    is PicoInputCommand.SwitchTab -> {
                        if (tabsEnabled && command.index in 0 until totalTabs) {
                            selectedTabIndex = command.index
                        }
                    }
                    PicoInputCommand.NextTab -> {
                        if (tabsEnabled) {
                            selectedTabIndex = (selectedTabIndex + 1) % totalTabs
                        }
                    }
                    PicoInputCommand.PreviousTab -> {
                        if (tabsEnabled) {
                            selectedTabIndex = (selectedTabIndex + totalTabs - 1) % totalTabs
                        }
                    }
                    PicoInputCommand.FocusSearch -> {
                        if (!hasBlockingOverlay && tabsEnabled && libraryViewModel.accountSession != null) {
                            selectedTabIndex = 0
                            focusSearchRequestToken++
                        }
                    }
                    PicoInputCommand.Refresh -> {
                        if (!hasBlockingOverlay && selectedTabIndex == 0 && libraryViewModel.accountSession != null) {
                            libraryViewModel.refreshLibrary()
                        }
                    }
                    PicoInputCommand.OpenLogin -> {
                        if (!hasBlockingOverlay && tabsEnabled) {
                            selectedTabIndex = 0
                            if (libraryViewModel.accountSession == null) {
                                libraryViewModel.startNativeSsoLogin()
                            }
                        }
                    }
                    PicoInputCommand.NavigateBack -> {
                        when {
                            backHandlerRegistry.dispatchBack() -> Unit
                            updateDialogVisible -> {
                                if (updateViewModel.updateState !is moe.crx.overport.app.model.AppUpdateState.Downloading) {
                                    updateViewModel.dismissDialog()
                                }
                            }
                            libraryViewModel.activeSsoLogin != null -> libraryViewModel.cancelSsoLogin()
                            viewModel.isApkLoaded() && !viewModel.working -> scope.launch { viewModel.cancel() }
                            selectedTabIndex == 0 && libraryViewModel.searchQuery.isNotEmpty() -> {
                                libraryViewModel.searchQuery = ""
                            }
                            selectedTabIndex != 0 && tabsEnabled -> selectedTabIndex = 0
                        }
                    }
                    is PicoInputCommand.ScrollVertical -> {
                        if (!hasBlockingOverlay) {
                            scope.launch {
                                when (selectedTabIndex) {
                                    0 -> libraryGridState.scrollBy(command.deltaPx)
                                    1 -> if (viewModel.isApkLoaded()) {
                                        patcherListState.scrollBy(command.deltaPx)
                                    }
                                    2 -> controlsScrollState.scrollBy(command.deltaPx)
                                    3 -> settingsScrollState.scrollBy(command.deltaPx)
                                }
                            }
                        }
                    }
                }
            }

            val currentHandleInputCommand by rememberUpdatedState(::handleInputCommand)

            val shouldHandleSystemBack = hasBlockingOverlay ||
                viewModel.working ||
                viewModel.isApkLoaded() ||
                (selectedTabIndex == 0 && libraryViewModel.searchQuery.isNotEmpty()) ||
                selectedTabIndex != 0

            PlatformBackHandler(enabled = shouldHandleSystemBack) {
                currentHandleInputCommand(PicoInputCommand.NavigateBack)
            }

            LaunchedEffect(inputCommands) {
                inputCommands.collect { command ->
                    currentHandleInputCommand(command)
                }
            }

            val libraryNavItem = BottomNavItem(
                name = strings.navLibrary,
                selectedIcon = Icons.Filled.Apps,
                icon = Icons.Outlined.Apps,
            ) {
                QuestLibraryScreen(
                    viewModel = libraryViewModel,
                    snackbarHostState = snackbarHostState,
                    searchFocusRequester = searchFocusRequester,
                    focusSearchRequestToken = focusSearchRequestToken,
                    onConsumeFocusSearchRequest = { focusSearchRequestToken = 0 },
                    gridState = libraryGridState,
                    onSearchFocusChanged = { focused -> isSearchFocused = focused },
                )
            }

            val patcherNavItem = BottomNavItem(
                name = strings.navPatcher,
                selectedIcon = Icons.Filled.AutoFixHigh,
                icon = Icons.Outlined.AutoFixHigh,
            ) {
                PatcherScreen(
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    openFile = openFile,
                    saveFile = saveFile,
                    pendingInputFile = pendingOpenFile,
                    onClearPendingInputFile = { pendingOpenFile = null },
                    saveFlow = saveFlow,
                    foveationPreferences = foveationPreferences,
                    patchListState = patcherListState,
                )
            }

            val controlsNavItem = BottomNavItem(
                name = strings.navControls,
                selectedIcon = Icons.Filled.Tune,
                icon = Icons.Outlined.Tune,
            ) {
                ControlsScreen(
                    platformBridge = libraryViewModel.platformBridge,
                    onSelectInputMode = onSelectInputMode,
                    scrollState = controlsScrollState,
                )
            }

            val settingsNavItem = BottomNavItem(
                name = strings.navSettings,
                selectedIcon = Icons.Filled.Settings,
                icon = Icons.Outlined.Settings,
            ) {
                SettingsScreen(
                    platformBridge = libraryViewModel.platformBridge,
                    metaAccountDisplayName = libraryViewModel.accountSession?.displayName,
                    updateViewModel = updateViewModel,
                    foveationPreferences = foveationPreferences,
                    onUpdateFoveation = { updated ->
                        foveationPreferences = updated
                        foveationStore.save(updated)
                    },
                    onSelectLanguage = { selected ->
                        currentLanguage = selected
                        languageStore.save(selected)
                    },
                    scrollState = settingsScrollState,
                )
            }

            val modeIcon = when (inputSnapshot.activeMode) {
                PicoInputMode.EYE_HAND -> Icons.Default.PanTool
                PicoInputMode.CONTROLLER -> Icons.Default.Gamepad
                PicoInputMode.SMARTYPE_KEYBOARD -> Icons.Default.Keyboard
            }
            val modeLabel = when (inputSnapshot.activeMode) {
                PicoInputMode.EYE_HAND -> strings.inputModeEyeHand
                PicoInputMode.CONTROLLER -> strings.inputModeController
                PicoInputMode.SMARTYPE_KEYBOARD -> strings.inputModeSmartype
            }

            DynamicScaffold(
                modifier = Modifier.picoGlobalShortcuts(
                    isTextInputFocused = isSearchFocused,
                    suppressNonBackShortcuts = hasBlockingOverlay,
                    onCommand = ::handleInputCommand,
                ),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Image(
                                    painter = painterResource(Res.drawable.picoquest_icon),
                                    contentDescription = strings.appBrandName,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                )
                                Text(
                                    text = strings.appBrandName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        },
                        actions = {
                            AssistChip(
                                enabled = tabsEnabled,
                                onClick = {
                                    if (tabsEnabled) {
                                        selectedTabIndex = 2
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = modeIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                label = { Text(modeLabel) },
                                modifier = Modifier.padding(end = 8.dp),
                            )

                            val availableUpdate = updateViewModel.availableUpdate()
                            var lastBadgeVersion by remember { mutableStateOf("") }
                            val currentBadgeVersion = availableUpdate?.version?.let { ver ->
                                if (ver.firstOrNull()?.isDigit() == true) "v$ver" else ver
                            }
                            if (currentBadgeVersion != null) {
                                lastBadgeVersion = currentBadgeVersion
                            }
                            FadeVisibility(availableUpdate != null) {
                                FilledTonalButton(
                                    modifier = Modifier.padding(8.dp, 0.dp),
                                    onClick = { updateViewModel.openDialog() }
                                ) {
                                    Icon(
                                        Icons.Default.CloudDownload,
                                        contentDescription = null,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("${strings.updateAvailable} $lastBadgeVersion".trim())
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent
                        ),
                    )
                },
                navigationItems = listOf(libraryNavItem, patcherNavItem, controlsNavItem, settingsNavItem),
                selectedIndex = selectedTabIndex,
                onSelectIndex = { selectedTabIndex = it },
                itemsEnabled = tabsEnabled,
            )

            if (updateDialogVisible) {
                AppUpdateDialog(
                    updateViewModel = updateViewModel,
                    supportsDirectInstall = libraryViewModel.platformBridge.supportsDirectApkInstall,
                )
            }
        }
    }
}
