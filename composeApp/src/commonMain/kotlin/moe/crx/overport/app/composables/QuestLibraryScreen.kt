package moe.crx.overport.app.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.LocalPermissionSnapshot
import moe.crx.overport.app.MetaSsoLoginView
import moe.crx.overport.app.screenWidthDp
import moe.crx.overport.app.i18n.AppStrings
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.input.picoSpatialInteractive
import moe.crx.overport.app.model.AppInstallState
import moe.crx.overport.app.model.InstallStage
import moe.crx.overport.app.model.LibraryBannerMessage
import moe.crx.overport.app.model.LibraryErrorKind
import moe.crx.overport.app.model.LibraryErrorMessage
import moe.crx.overport.app.model.LibraryFilterMode
import moe.crx.overport.app.model.QuestLibraryViewModel
import moe.crx.overport.app.model.WorkingDetail
import moe.crx.overport.meta.QuestLibraryApp
import org.jetbrains.compose.resources.painterResource
import overportapp.composeapp.generated.resources.Res
import overportapp.composeapp.generated.resources.picoquest_icon

@Composable
fun QuestLibraryScreen(
    viewModel: QuestLibraryViewModel,
    snackbarHostState: SnackbarHostState,
    searchFocusRequester: FocusRequester = remember { FocusRequester() },
    focusSearchRequestToken: Int = 0,
    onConsumeFocusSearchRequest: () -> Unit = {},
    gridState: LazyGridState = rememberLazyGridState(),
    onSearchFocusChanged: (Boolean) -> Unit = {},
) {
    val strings = LocalAppStrings.current
    var showTokenDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.statusBanner, strings) {
        val banner = viewModel.statusBanner ?: return@LaunchedEffect
        val message = when (banner) {
            LibraryBannerMessage.InstallerOpened -> strings.metaBannerInstallerOpened
            LibraryBannerMessage.InstallPermissionRequired -> strings.metaBannerInstallPermission
            is LibraryBannerMessage.ExportedLocally -> "${strings.metaBannerExportedPrefix} ${banner.path}"
            is LibraryBannerMessage.LaunchFailed -> "${strings.metaBannerLaunchFailedPrefix} ${banner.appName}"
        }
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatusBanner()
    }

    val pendingSso = viewModel.activeSsoLogin
    if (pendingSso != null) {
        MetaSsoLoginView(
            loginUrl = pendingSso.loginUrl,
            onCallbackUri = { uri -> viewModel.completeSsoCallback(uri) },
            onCancel = { viewModel.cancelSsoLogin() },
        )
        return
    }

    val session = viewModel.accountSession
    if (session == null) {
        MetaSignInLanding(
            isAuthenticating = viewModel.isAuthenticating,
            authError = viewModel.authError?.resolve(strings),
            onSignInMeta = { viewModel.startNativeSsoLogin() },
            onSignInToken = { showTokenDialog = true },
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AccountHeaderBar(
                displayName = session.displayName,
                appCount = viewModel.libraryApps.size,
                isLoading = viewModel.isLoadingLibrary,
                onRefresh = { viewModel.refreshLibrary() },
                onSignOut = { viewModel.signOut() },
            )

            SearchAndFilterRow(
                searchQuery = viewModel.searchQuery,
                onSearchChange = { viewModel.searchQuery = it },
                filterMode = viewModel.filterMode,
                onFilterChange = { viewModel.filterMode = it },
                searchFocusRequester = searchFocusRequester,
                focusSearchRequestToken = focusSearchRequestToken,
                onConsumeFocusSearchRequest = onConsumeFocusSearchRequest,
                onSearchFocusChanged = onSearchFocusChanged,
            )

            val inlineRefreshError = if (viewModel.libraryApps.isNotEmpty()) {
                viewModel.libraryError?.resolve(strings)
            } else {
                null
            }
            var lastInlineRefreshError by remember { mutableStateOf("") }
            if (inlineRefreshError != null) {
                lastInlineRefreshError = inlineRefreshError
            }
            AnimatedVisibility(
                visible = inlineRefreshError != null,
                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = lastInlineRefreshError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            enabled = !viewModel.isLoadingLibrary,
                            onClick = { viewModel.refreshLibrary() },
                        ) {
                            Text(
                                text = strings.metaActionRetry,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        IconButton(onClick = { viewModel.clearLibraryError() }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = strings.actionDismiss,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            when {
                viewModel.isLoadingLibrary && viewModel.libraryApps.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(strings.metaLoadingLibrary)
                        }
                    }
                }

                viewModel.libraryError != null && viewModel.libraryApps.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = viewModel.libraryError?.resolve(strings) ?: "",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Button(
                                modifier = Modifier.height(52.dp),
                                onClick = { viewModel.refreshLibrary() },
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.metaActionRetry)
                            }
                        }
                    }
                }

                else -> {
                    val apps = viewModel.filteredApps()
                    if (apps.isEmpty()) {
                        val isFilteredEmpty = viewModel.libraryApps.isNotEmpty()
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = if (isFilteredEmpty) strings.metaNoMatchingApps else strings.metaEmptyLibrary,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (isFilteredEmpty) {
                                    OutlinedButton(
                                        modifier = Modifier.height(48.dp),
                                        onClick = {
                                            viewModel.searchQuery = ""
                                            viewModel.filterMode = LibraryFilterMode.ALL
                                        },
                                    ) {
                                        Text(strings.metaResetFilters)
                                    }
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(minSize = 310.dp),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(apps, key = { it.appId }) { app ->
                                LaunchedEffect(app.appId, viewModel.coverLoadGeneration) {
                                    viewModel.loadCoverIfNeeded(app)
                                }
                                QuestAppCard(
                                    app = app,
                                    coverBitmap = viewModel.coverBitmaps[app.appId],
                                    installState = viewModel.appStates[app.appId] ?: AppInstallState.Idle,
                                    onDownloadAndInstall = { viewModel.downloadPatchAndInstall(app) },
                                    onCancelDownload = { viewModel.cancelDownload(app.appId) },
                                    onInstallReady = { viewModel.installReadyApp(app) },
                                    onLaunch = { viewModel.launchApp(app) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTokenDialog) {
        val backRegistry = moe.crx.overport.app.LocalOverlayBackHandlerRegistry.current
        DisposableEffect(backRegistry) {
            val handler: () -> Boolean = {
                showTokenDialog = false
                true
            }
            backRegistry.push(handler)
            onDispose { backRegistry.remove(handler) }
        }
        MetaTokenDialog(
            onDismiss = { showTokenDialog = false },
            onSubmit = { token ->
                showTokenDialog = false
                viewModel.loginWithAccessToken(token)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaSignInLanding(
    isAuthenticating: Boolean,
    authError: String?,
    onSignInMeta: () -> Unit,
    onSignInToken: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 760.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Image(
                    painter = painterResource(Res.drawable.picoquest_icon),
                    contentDescription = strings.appBrandName,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(20.dp)),
                )

                Text(
                    text = strings.metaSignInTitle,
                    style = MaterialTheme.typography.headlineMedium,
                )

                Text(
                    text = strings.metaSignInSubtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LandingStepPill(strings.metaStepSignIn)
                    LandingStepPill(strings.metaStepDownload)
                    LandingStepPill(strings.metaStepPlay)
                }

                if (!authError.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = authError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }

                if (isAuthenticating) {
                    CircularProgressIndicator()
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            modifier = Modifier.height(56.dp),
                            onClick = onSignInMeta,
                        ) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(strings.metaSignInButton)
                        }

                        OutlinedButton(
                            modifier = Modifier.height(56.dp),
                            onClick = onSignInToken,
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(strings.metaSignInTokenButton)
                        }
                    }
                }
            }
        }
    }
}

private fun WorkingDetail.resolve(strings: AppStrings): String = when (this) {
    WorkingDetail.CheckingRuntime -> strings.metaDetailCheckingRuntime
    is WorkingDetail.DownloadingFile -> "$fileName ($percent%)"
    WorkingDetail.DecompilingAndPatching -> strings.metaDetailDecompiling
    is WorkingDetail.ApplyingPatch -> strings.patchNames[patchKey] ?: patchKey
    WorkingDetail.SigningApk -> strings.metaDetailSigning
    WorkingDetail.StagingObb -> strings.metaDetailStagingObb
    WorkingDetail.LaunchingInstaller -> strings.metaDetailLaunchingInstaller
}

private fun LibraryErrorMessage.resolve(strings: AppStrings): String {
    if (!rawMessage.isNullOrBlank()) {
        return rawMessage
    }
    return when (kind) {
        LibraryErrorKind.START_LOGIN -> strings.metaErrorStartLogin
        LibraryErrorKind.CALLBACK_FAILED -> strings.metaErrorCallbackFailed
        LibraryErrorKind.TOKEN_SIGN_IN -> strings.metaErrorTokenSignIn
        LibraryErrorKind.LOAD_LIBRARY -> strings.metaErrorLoadLibrary
        LibraryErrorKind.DOWNLOAD_ADAPT -> strings.metaErrorDownloadAdapt
    }
}

@Composable
private fun LandingStepPill(text: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountHeaderBar(
    displayName: String,
    appCount: Int,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val isCompact = screenWidthDp() < 640.dp

    val identityRow: @Composable (Modifier) -> Unit = { identityModifier ->
        Row(
            modifier = identityModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$appCount ${strings.questAppsCountSuffix}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    val actionButtons: @Composable () -> Unit = {
        FilledTonalButton(
            modifier = Modifier.height(48.dp),
            enabled = !isLoading,
            onClick = onRefresh,
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(strings.metaRefreshLibrary)
        }
        OutlinedButton(
            modifier = Modifier.height(48.dp),
            onClick = onSignOut,
        ) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(strings.metaSignOut)
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        if (isCompact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                identityRow(Modifier.fillMaxWidth())
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    actionButtons()
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                identityRow(Modifier.weight(1f))
                actionButtons()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchAndFilterRow(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    filterMode: LibraryFilterMode,
    onFilterChange: (LibraryFilterMode) -> Unit,
    searchFocusRequester: FocusRequester,
    focusSearchRequestToken: Int,
    onConsumeFocusSearchRequest: () -> Unit,
    onSearchFocusChanged: (Boolean) -> Unit,
) {
    val strings = LocalAppStrings.current
    val isCompact = screenWidthDp() < 760.dp

    DisposableEffect(Unit) {
        onDispose { onSearchFocusChanged(false) }
    }

    LaunchedEffect(focusSearchRequestToken) {
        if (focusSearchRequestToken > 0) {
            runCatching { searchFocusRequester.requestFocus() }
            onConsumeFocusSearchRequest()
        }
    }

    val searchField: @Composable (Modifier) -> Unit = { fieldModifier ->
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(strings.metaSearchPlaceholder) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = null)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = fieldModifier
                .focusRequester(searchFocusRequester)
                .onFocusChanged { onSearchFocusChanged(it.isFocused) },
        )
    }

    val filterChips: @Composable () -> Unit = {
        FilterChip(
            selected = filterMode == LibraryFilterMode.ALL,
            onClick = { onFilterChange(LibraryFilterMode.ALL) },
            label = { Text(strings.metaFilterAll) },
            modifier = Modifier.height(48.dp),
        )
        FilterChip(
            selected = filterMode == LibraryFilterMode.INSTALLED,
            onClick = { onFilterChange(LibraryFilterMode.INSTALLED) },
            label = { Text(strings.metaFilterInstalled) },
            modifier = Modifier.height(48.dp),
        )
        FilterChip(
            selected = filterMode == LibraryFilterMode.AVAILABLE,
            onClick = { onFilterChange(LibraryFilterMode.AVAILABLE) },
            label = { Text(strings.metaFilterAvailable) },
            modifier = Modifier.height(48.dp),
        )
    }

    if (isCompact) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            searchField(Modifier.fillMaxWidth())
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filterChips()
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            searchField(Modifier.weight(1f))
            filterChips()
        }
    }
}

@Composable
private fun QuestAppCard(
    app: QuestLibraryApp,
    coverBitmap: ImageBitmap?,
    installState: AppInstallState,
    onDownloadAndInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallReady: () -> Unit,
    onLaunch: () -> Unit,
) {
    val strings = LocalAppStrings.current

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .picoSpatialInteractive(
                shape = RoundedCornerShape(22.dp),
                enabled = installState !is AppInstallState.Working,
                onClick = null,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = tween(200))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Crossfade(
                        targetState = coverBitmap,
                        animationSpec = tween(220),
                        label = "questCoverFade",
                    ) { bitmap ->
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = app.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Apps,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = app.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (app.packageName.isNotBlank()) {
                        Text(
                            text = app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (app.versionName.isNotBlank()) {
                            Text(
                                text = "v${app.versionName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        val totalBytes = app.binarySizeBytes + app.obbSizeBytes
                        if (totalBytes > 0L) {
                            Text(
                                text = formatSizeBytes(totalBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!app.obbBinaryId.isNullOrBlank()) {
                            Text(
                                text = "OBB",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                }
            }

            when (installState) {
                is AppInstallState.Working -> {
                    val stageLabel = when (installState.stage) {
                        InstallStage.PREPARING_RUNTIME -> strings.metaStageRuntime
                        InstallStage.DOWNLOADING -> strings.metaStageDownloading
                        InstallStage.PATCHING -> strings.metaStagePatching
                        InstallStage.INSTALLING -> strings.metaStageInstalling
                    }
                    val animatedProgress by animateFloatAsState(
                        targetValue = installState.progress.coerceIn(0f, 1f),
                        animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
                        label = "questInstallProgress",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stageLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onCancelDownload) {
                                Text(strings.actionCancel)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = installState.detail.resolve(strings),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                AppInstallState.Installed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            onClick = onLaunch,
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.metaActionLaunch)
                        }
                        FilledTonalButton(
                            modifier = Modifier.height(52.dp),
                            onClick = onDownloadAndInstall,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.metaActionReinstall)
                        }
                    }
                }

                is AppInstallState.ReadyToInstall -> {
                    val permissions = LocalPermissionSnapshot.current
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (installState.needsPermission && !permissions.canRequestPackageInstalls) {
                            Text(
                                text = strings.metaInstallPermissionHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                        Button(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            onClick = onInstallReady,
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.metaActionInstall)
                        }
                    }
                }

                is AppInstallState.Exported -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = installState.apkFile.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FilledTonalButton(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            onClick = onDownloadAndInstall,
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.metaActionDownload)
                        }
                    }
                }

                is AppInstallState.Failed -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = installState.error.resolve(strings),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Button(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            onClick = onDownloadAndInstall,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.metaActionRetry)
                        }
                    }
                }

                AppInstallState.Idle -> {
                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        onClick = onDownloadAndInstall,
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.metaActionDownload)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaTokenDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var tokenInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.metaTokenDialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = strings.metaTokenDialogBody,
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(strings.metaTokenLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.actionCancel)
            }
        },
        confirmButton = {
            Button(
                enabled = tokenInput.isNotBlank(),
                onClick = { onSubmit(tokenInput.trim()) },
            ) {
                Text(strings.actionConfirm)
            }
        },
    )
}

private fun formatSizeBytes(bytes: Long): String {
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format("%.2f GB", bytes / gb)
        bytes >= mb -> String.format("%.1f MB", bytes / mb)
        bytes >= kb -> String.format("%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}
