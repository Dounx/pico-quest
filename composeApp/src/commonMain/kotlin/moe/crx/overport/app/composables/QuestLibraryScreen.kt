package moe.crx.overport.app.composables

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import moe.crx.overport.app.MetaSsoLoginView
import moe.crx.overport.app.input.picoSpatialInteractive
import moe.crx.overport.app.model.AppInstallState
import moe.crx.overport.app.model.InstallStage
import moe.crx.overport.app.model.LibraryFilterMode
import moe.crx.overport.app.model.QuestLibraryViewModel
import moe.crx.overport.meta.QuestLibraryApp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import overportapp.composeapp.generated.resources.Res
import overportapp.composeapp.generated.resources.action_cancel
import overportapp.composeapp.generated.resources.action_confirm
import overportapp.composeapp.generated.resources.app_brand_name
import overportapp.composeapp.generated.resources.meta_action_download
import overportapp.composeapp.generated.resources.meta_action_install
import overportapp.composeapp.generated.resources.meta_action_launch
import overportapp.composeapp.generated.resources.meta_action_retry
import overportapp.composeapp.generated.resources.meta_empty_library
import overportapp.composeapp.generated.resources.meta_filter_all
import overportapp.composeapp.generated.resources.meta_filter_available
import overportapp.composeapp.generated.resources.meta_filter_installed
import overportapp.composeapp.generated.resources.meta_refresh_library
import overportapp.composeapp.generated.resources.meta_search_placeholder
import overportapp.composeapp.generated.resources.meta_sign_in_button
import overportapp.composeapp.generated.resources.meta_sign_in_subtitle
import overportapp.composeapp.generated.resources.meta_sign_in_title
import overportapp.composeapp.generated.resources.meta_sign_in_token_button
import overportapp.composeapp.generated.resources.meta_sign_out
import overportapp.composeapp.generated.resources.meta_stage_downloading
import overportapp.composeapp.generated.resources.meta_stage_installing
import overportapp.composeapp.generated.resources.meta_stage_patching
import overportapp.composeapp.generated.resources.meta_stage_runtime
import overportapp.composeapp.generated.resources.meta_status_installed
import overportapp.composeapp.generated.resources.meta_step_download
import overportapp.composeapp.generated.resources.meta_step_play
import overportapp.composeapp.generated.resources.meta_step_signin
import overportapp.composeapp.generated.resources.meta_token_dialog_title
import overportapp.composeapp.generated.resources.meta_token_label
import overportapp.composeapp.generated.resources.picoquest_icon

@Composable
fun QuestLibraryScreen(
    viewModel: QuestLibraryViewModel,
    snackbarHostState: SnackbarHostState,
    searchFocusRequester: FocusRequester = remember { FocusRequester() },
    gridState: LazyGridState = rememberLazyGridState(),
    onSearchFocusChanged: (Boolean) -> Unit = {},
) {
    var showTokenDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.statusBanner) {
        val message = viewModel.statusBanner ?: return@LaunchedEffect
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
            authError = viewModel.authError,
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
                onSearchFocusChanged = onSearchFocusChanged,
            )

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
                            Text("Loading Meta Quest library...")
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
                                text = viewModel.libraryError ?: "",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Button(
                                modifier = Modifier.height(52.dp),
                                onClick = { viewModel.refreshLibrary() },
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.meta_action_retry))
                            }
                        }
                    }
                }

                else -> {
                    val apps = viewModel.filteredApps()
                    if (apps.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(Res.string.meta_empty_library),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
                                LaunchedEffect(app.appId) {
                                    viewModel.loadCoverIfNeeded(app)
                                }
                                QuestAppCard(
                                    app = app,
                                    coverBitmap = viewModel.coverBitmaps[app.appId],
                                    installState = viewModel.appStates[app.appId] ?: AppInstallState.Idle,
                                    onDownloadAndInstall = { viewModel.downloadPatchAndInstall(app) },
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
        MetaTokenDialog(
            onDismiss = { showTokenDialog = false },
            onSubmit = { token ->
                showTokenDialog = false
                viewModel.loginWithAccessToken(token)
            },
        )
    }
}

@Composable
private fun MetaSignInLanding(
    isAuthenticating: Boolean,
    authError: String?,
    onSignInMeta: () -> Unit,
    onSignInToken: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.86f),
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
                    contentDescription = stringResource(Res.string.app_brand_name),
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(20.dp)),
                )

                Text(
                    text = stringResource(Res.string.meta_sign_in_title),
                    style = MaterialTheme.typography.headlineMedium,
                )

                Text(
                    text = stringResource(Res.string.meta_sign_in_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AssistChip(
                        onClick = {},
                        label = { Text(stringResource(Res.string.meta_step_signin)) },
                    )
                    AssistChip(
                        onClick = {},
                        label = { Text(stringResource(Res.string.meta_step_download)) },
                    )
                    AssistChip(
                        onClick = {},
                        label = { Text(stringResource(Res.string.meta_step_play)) },
                    )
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            modifier = Modifier.height(56.dp),
                            onClick = onSignInMeta,
                        ) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(Res.string.meta_sign_in_button))
                        }

                        OutlinedButton(
                            modifier = Modifier.height(56.dp),
                            onClick = onSignInToken,
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(Res.string.meta_sign_in_token_button))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountHeaderBar(
    displayName: String,
    appCount: Int,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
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
                    text = "$appCount Quest Apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                modifier = Modifier.height(48.dp),
                enabled = !isLoading,
                onClick = onRefresh,
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.meta_refresh_library))
            }
            OutlinedButton(
                modifier = Modifier.height(48.dp),
                onClick = onSignOut,
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.meta_sign_out))
            }
        }
    }
}

@Composable
private fun SearchAndFilterRow(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    filterMode: LibraryFilterMode,
    onFilterChange: (LibraryFilterMode) -> Unit,
    searchFocusRequester: FocusRequester,
    onSearchFocusChanged: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(stringResource(Res.string.meta_search_placeholder)) },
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
            modifier = Modifier
                .weight(1f)
                .focusRequester(searchFocusRequester)
                .onFocusChanged { onSearchFocusChanged(it.isFocused) },
        )

        FilterChip(
            selected = filterMode == LibraryFilterMode.ALL,
            onClick = { onFilterChange(LibraryFilterMode.ALL) },
            label = { Text(stringResource(Res.string.meta_filter_all)) },
            modifier = Modifier.height(48.dp),
        )
        FilterChip(
            selected = filterMode == LibraryFilterMode.INSTALLED,
            onClick = { onFilterChange(LibraryFilterMode.INSTALLED) },
            label = { Text(stringResource(Res.string.meta_filter_installed)) },
            modifier = Modifier.height(48.dp),
        )
        FilterChip(
            selected = filterMode == LibraryFilterMode.AVAILABLE,
            onClick = { onFilterChange(LibraryFilterMode.AVAILABLE) },
            label = { Text(stringResource(Res.string.meta_filter_available)) },
            modifier = Modifier.height(48.dp),
        )
    }
}

@Composable
private fun QuestAppCard(
    app: QuestLibraryApp,
    coverBitmap: ImageBitmap?,
    installState: AppInstallState,
    onDownloadAndInstall: () -> Unit,
    onInstallReady: () -> Unit,
    onLaunch: () -> Unit,
) {
    val primaryCardAction: (() -> Unit)? = when (installState) {
        is AppInstallState.Working -> null
        AppInstallState.Installed -> onLaunch
        is AppInstallState.ReadyToInstall -> onInstallReady
        is AppInstallState.Exported -> onDownloadAndInstall
        is AppInstallState.Failed -> onDownloadAndInstall
        AppInstallState.Idle -> onDownloadAndInstall
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .picoSpatialInteractive(
                shape = RoundedCornerShape(22.dp),
                enabled = primaryCardAction != null,
                onClick = primaryCardAction,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    if (coverBitmap != null) {
                        Image(
                            bitmap = coverBitmap,
                            contentDescription = app.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Apps,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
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
                        InstallStage.PREPARING_RUNTIME -> stringResource(Res.string.meta_stage_runtime)
                        InstallStage.DOWNLOADING -> stringResource(Res.string.meta_stage_downloading)
                        InstallStage.PATCHING -> stringResource(Res.string.meta_stage_patching)
                        InstallStage.INSTALLING -> stringResource(Res.string.meta_stage_installing)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stageLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LinearProgressIndicator(
                            progress = { installState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = installState.detail,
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
                            Text(stringResource(Res.string.meta_action_launch))
                        }
                        FilledTonalButton(
                            modifier = Modifier.height(52.dp),
                            onClick = onDownloadAndInstall,
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.meta_status_installed))
                        }
                    }
                }

                is AppInstallState.ReadyToInstall -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (installState.needsPermission) {
                            Text(
                                text = "Enable Install Unknown Apps, then tap Install APK.",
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
                            Text(stringResource(Res.string.meta_action_install))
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
                            Text(stringResource(Res.string.meta_action_download))
                        }
                    }
                }

                is AppInstallState.Failed -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = installState.message,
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
                            Text(stringResource(Res.string.meta_action_retry))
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
                        Text(stringResource(Res.string.meta_action_download))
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
    var tokenInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.meta_token_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Paste your Meta FRL / OC user access token to access your Quest library.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(stringResource(Res.string.meta_token_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                enabled = tokenInput.isNotBlank(),
                onClick = { onSubmit(tokenInput.trim()) },
            ) {
                Text(stringResource(Res.string.action_confirm))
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
