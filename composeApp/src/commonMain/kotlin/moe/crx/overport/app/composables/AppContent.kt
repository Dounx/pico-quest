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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.SportsEsports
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.crx.overport.app.input.InputDeviceSnapshot
import moe.crx.overport.app.input.LocalInputSnapshot
import moe.crx.overport.app.input.LocalPicoInputMode
import moe.crx.overport.app.input.PicoInputCommand
import moe.crx.overport.app.input.PicoInputMode
import moe.crx.overport.app.input.picoGlobalShortcuts
import moe.crx.overport.app.model.GithubRelease
import moe.crx.overport.app.model.MainViewModel
import moe.crx.overport.app.model.QuestLibraryViewModel
import moe.crx.overport.app.theme.OverportTheme
import moe.crx.overport.versions.VersionManager
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import overportapp.composeapp.generated.resources.Res
import overportapp.composeapp.generated.resources.app_brand_name
import overportapp.composeapp.generated.resources.input_mode_controller
import overportapp.composeapp.generated.resources.input_mode_eye_hand
import overportapp.composeapp.generated.resources.input_mode_smartype
import overportapp.composeapp.generated.resources.input_nav_item
import overportapp.composeapp.generated.resources.library_nav_item
import overportapp.composeapp.generated.resources.patcher_nav_item
import overportapp.composeapp.generated.resources.picoquest_icon
import overportapp.composeapp.generated.resources.update_available
import java.io.InputStream
import java.io.OutputStream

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
    OverportTheme(darkTheme = true) {
        CompositionLocalProvider(
            LocalPicoInputMode provides inputSnapshot.activeMode,
            LocalInputSnapshot provides inputSnapshot,
        ) {
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            var selectedTabIndex by remember { mutableIntStateOf(0) }
            var isSearchFocused by remember { mutableStateOf(false) }
            val searchFocusRequester = remember { FocusRequester() }
            val libraryGridState = rememberLazyGridState()
            val tabsEnabled = !viewModel.working && !viewModel.isApkLoaded()

            fun handleInputCommand(command: PicoInputCommand) {
                when (command) {
                    is PicoInputCommand.SwitchTab -> {
                        if (tabsEnabled && command.index in 0..2) {
                            selectedTabIndex = command.index
                        }
                    }
                    PicoInputCommand.NextTab -> {
                        if (tabsEnabled) {
                            selectedTabIndex = (selectedTabIndex + 1) % 3
                        }
                    }
                    PicoInputCommand.PreviousTab -> {
                        if (tabsEnabled) {
                            selectedTabIndex = (selectedTabIndex + 2) % 3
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
                name = stringResource(Res.string.library_nav_item),
                selectedIcon = Icons.Filled.SportsEsports,
                icon = Icons.Outlined.SportsEsports,
            ) {
                QuestLibraryScreen(
                    viewModel = libraryViewModel,
                    snackbarHostState = snackbarHostState,
                    searchFocusRequester = searchFocusRequester,
                    gridState = libraryGridState,
                    onSearchFocusChanged = { focused -> isSearchFocused = focused },
                )
            }

            val patcherNavItem = BottomNavItem(
                name = stringResource(Res.string.patcher_nav_item),
                selectedIcon = Icons.Filled.Build,
                icon = Icons.Outlined.Build,
            ) {
                PatcherScreen(viewModel, snackbarHostState, openFile, saveFile, openFlow, saveFlow)
            }

            val controlsNavItem = BottomNavItem(
                name = stringResource(Res.string.input_nav_item),
                selectedIcon = Icons.Filled.Tune,
                icon = Icons.Outlined.Tune,
            ) {
                ControlsScreen(
                    platformBridge = libraryViewModel.platformBridge,
                    onSelectInputMode = onSelectInputMode,
                )
            }

            var versionToUpdate by remember { mutableStateOf<GithubRelease?>(null) }
            val urlHandler = LocalUriHandler.current

            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    versionToUpdate = viewModel.versionToUpdate()
                }
            }

            val modeIcon = when (inputSnapshot.activeMode) {
                PicoInputMode.EYE_HAND -> Icons.Default.PanTool
                PicoInputMode.CONTROLLER -> Icons.Default.Gamepad
                PicoInputMode.SMARTYPE_KEYBOARD -> Icons.Default.Keyboard
            }
            val modeLabel = when (inputSnapshot.activeMode) {
                PicoInputMode.EYE_HAND -> stringResource(Res.string.input_mode_eye_hand)
                PicoInputMode.CONTROLLER -> stringResource(Res.string.input_mode_controller)
                PicoInputMode.SMARTYPE_KEYBOARD -> stringResource(Res.string.input_mode_smartype)
            }

            DynamicScaffold(
                modifier = Modifier.picoGlobalShortcuts(
                    isTextInputFocused = isSearchFocused,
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
                                    contentDescription = stringResource(Res.string.app_brand_name),
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                )
                                Text(
                                    text = stringResource(Res.string.app_brand_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        },
                        actions = {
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

                            val isUpdateAvailable =
                                versionToUpdate?.name != null && versionToUpdate?.name != VersionManager.VERSION
                            FadeVisibility(isUpdateAvailable) {
                                FilledTonalButton(
                                    modifier = Modifier.padding(8.dp, 0.dp),
                                    onClick = { versionToUpdate?.htmlUrl?.let { urlHandler.openUri(it) } }
                                ) {
                                    Icon(
                                        Icons.Default.CloudDownload,
                                        contentDescription = null,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(Res.string.update_available),
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent
                        ),
                    )
                },
                navigationItems = listOf(libraryNavItem, patcherNavItem, controlsNavItem),
                selectedIndex = selectedTabIndex,
                onSelectIndex = { selectedTabIndex = it },
                itemsEnabled = tabsEnabled,
            )
        }
    }
}
