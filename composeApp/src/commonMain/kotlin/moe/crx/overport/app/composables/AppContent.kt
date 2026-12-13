package moe.crx.overport.app.composables

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BugReport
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import moe.crx.overport.app.model.FeedbackViewModel
import moe.crx.overport.app.model.MainViewModel
import moe.crx.overport.app.model.QuestLibraryViewModel
import moe.crx.overport.feedback.FeedbackIssueCategory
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
    val feedbackViewModel: FeedbackViewModel = viewModel {
        FeedbackViewModel(viewModel.dataDirectory, libraryViewModel.platformBridge)
    }

    LaunchedEffect(currentLanguage) {
        Locale.setDefault(currentLanguage.locale)
    }

    OverportTheme(darkTheme = true) {
        CompositionLocalProvider(
            LocalPicoInputMode provides inputSnapshot.activeMode,
            LocalInputSnapshot provides inputSnapshot,
            LocalAppLanguage provides currentLanguage,
            LocalAppStrings provides strings,
        ) {
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            var selectedTabIndex by remember { mutableIntStateOf(0) }
            var isSearchFocused by remember { mutableStateOf(false) }
            var isFeedbackTextFocused by remember { mutableStateOf(false) }
            val searchFocusRequester = remember { FocusRequester() }
            val libraryGridState = rememberLazyGridState()
            val tabsEnabled = !viewModel.working && !viewModel.isApkLoaded()
            val totalTabs = 4

            LaunchedEffect(feedbackViewModel.statusBanner) {
                val message = feedbackViewModel.statusBanner ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(message)
                feedbackViewModel.clearStatusBanner()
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
                        if (tabsEnabled) {
                            selectedTabIndex = 0
                            runCatching { searchFocusRequester.requestFocus() }
                        }
                    }
                    PicoInputCommand.Refresh -> {
                        if (selectedTabIndex == 0 && libraryViewModel.accountSession != null) {
                            libraryViewModel.refreshLibrary()
                        }
                    }
                    PicoInputCommand.OpenLogin -> {
                        if (tabsEnabled) {
                            selectedTabIndex = 0
                            if (libraryViewModel.accountSession == null) {
                                libraryViewModel.startNativeSsoLogin()
                            }
                        }
                    }
                    PicoInputCommand.NavigateBack -> {
                        when {
                            feedbackViewModel.showFeedbackDialog -> feedbackViewModel.dismissDialog()
                            updateViewModel.showUpdateDialog -> updateViewModel.dismissDialog()
                            libraryViewModel.activeSsoLogin != null -> libraryViewModel.cancelSsoLogin()
                            viewModel.isApkLoaded() && !viewModel.working -> scope.launch { viewModel.cancel() }
                            selectedTabIndex == 0 && libraryViewModel.searchQuery.isNotEmpty() -> {
                                libraryViewModel.searchQuery = ""
                            }
                            selectedTabIndex != 0 && tabsEnabled -> selectedTabIndex = 0
                        }
                    }
                    is PicoInputCommand.ScrollVertical -> {
                        if (selectedTabIndex == 0) {
                            scope.launch {
                                libraryGridState.animateScrollBy(command.deltaPx)
                            }
                        }
                    }
                }
            }

            LaunchedEffect(inputCommands) {
                inputCommands.collect { command ->
                    handleInputCommand(command)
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
                    gridState = libraryGridState,
                    onSearchFocusChanged = { focused -> isSearchFocused = focused },
                    onReportAppIssue = { app, defaultCategory, errorDetail ->
                        feedbackViewModel.openFeedbackForApp(
                            appName = app.displayName,
                            packageName = app.packageName,
                            appVersion = app.versionName,
                            defaultCategory = defaultCategory,
                            errorDetail = errorDetail,
                        )
                    },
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
                    openFlow = openFlow,
                    saveFlow = saveFlow,
                    foveationPreferences = foveationPreferences,
                    onReportPatchIssue = { appName, packageName, version, errorDetail ->
                        feedbackViewModel.openFeedbackForApp(
                            appName = appName,
                            packageName = packageName,
                            appVersion = version,
                            defaultCategory = FeedbackIssueCategory.PATCH_INSTALL_FAILED,
                            errorDetail = errorDetail,
                        )
                    },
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
                    feedbackViewModel = feedbackViewModel,
                    foveationPreferences = foveationPreferences,
                    onUpdateFoveation = { updated ->
                        foveationPreferences = updated
                        foveationStore.save(updated)
                    },
                    onSelectLanguage = { selected ->
                        currentLanguage = selected
                        languageStore.save(selected)
                    },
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
                    isTextInputFocused = isSearchFocused || isFeedbackTextFocused,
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
                                onClick = { feedbackViewModel.openGeneralFeedback() },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.BugReport,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                label = { Text(strings.feedbackReportAction) },
                                modifier = Modifier.padding(end = 8.dp),
                            )

                            AssistChip(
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
                                    Text("${strings.updateAvailable} v${availableUpdate?.version ?: ""}")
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

            if (updateViewModel.showUpdateDialog) {
                AppUpdateDialog(
                    updateViewModel = updateViewModel,
                    supportsDirectInstall = libraryViewModel.platformBridge.supportsDirectApkInstall,
                )
            }

            if (feedbackViewModel.showFeedbackDialog) {
                AppFeedbackDialog(
                    feedbackViewModel = feedbackViewModel,
                    onTextFocusChanged = { focused -> isFeedbackTextFocused = focused },
                )
            }
        }
    }
}
