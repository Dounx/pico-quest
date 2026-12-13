package moe.crx.overport.app.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.LocalPermissionSnapshot
import moe.crx.overport.app.PlatformAppBridge
import moe.crx.overport.app.screenWidthDp
import moe.crx.overport.app.i18n.AppLanguage
import moe.crx.overport.app.i18n.LocalAppLanguage
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.input.picoSpatialInteractive
import moe.crx.overport.app.model.AppUpdateState
import moe.crx.overport.app.model.AppUpdateViewModel
import moe.crx.overport.app.model.UpdateErrorKind
import moe.crx.overport.foveation.FoveatedRenderingMode
import moe.crx.overport.foveation.FoveationLevel
import moe.crx.overport.foveation.FoveationPreferences
import moe.crx.overport.update.UpdateChannel
import moe.crx.overport.versions.VersionManager
import org.jetbrains.compose.resources.painterResource
import overportapp.composeapp.generated.resources.Res
import overportapp.composeapp.generated.resources.picoquest_icon

@Composable
fun SettingsScreen(
    platformBridge: PlatformAppBridge,
    metaAccountDisplayName: String?,
    updateViewModel: AppUpdateViewModel,
    foveationPreferences: FoveationPreferences,
    onUpdateFoveation: (FoveationPreferences) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val strings = LocalAppStrings.current
    val currentLanguage = LocalAppLanguage.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = strings.settingsTitle,
            style = MaterialTheme.typography.headlineSmall,
        )

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Column {
                        Text(
                            text = strings.settingsLanguageTitle,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = strings.settingsLanguageSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val isCompactLanguages = screenWidthDp() < 720.dp
                if (isCompactLanguages) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppLanguage.entries.forEach { language ->
                            LanguageOptionCard(
                                language = language,
                                selected = language == currentLanguage,
                                activeLabel = strings.settingsLanguageActive,
                                onClick = { onSelectLanguage(language) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AppLanguage.entries.forEach { language ->
                            val selected = language == currentLanguage
                            LanguageOptionCard(
                                language = language,
                                selected = selected,
                                activeLabel = strings.settingsLanguageActive,
                                onClick = { onSelectLanguage(language) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        }

        FoveatedRenderingSectionCard(
            platformBridge = platformBridge,
            preferences = foveationPreferences,
            onUpdatePreferences = onUpdateFoveation,
        )

        AppUpdateSectionCard(
            updateViewModel = updateViewModel,
            supportsDirectInstall = platformBridge.supportsDirectApkInstall,
        )

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Image(
                        painter = painterResource(Res.drawable.picoquest_icon),
                        contentDescription = strings.appBrandName,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Column {
                        Text(
                            text = strings.settingsAboutTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${strings.settingsVersionLabel} ${VersionManager.VERSION}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                SettingsInfoRow(
                    label = strings.settingsPlatformLabel,
                    value = if (platformBridge.isPicoSpacePro) strings.controlsPicoDetected else strings.controlsStandardRuntime,
                )
                SettingsInfoRow(
                    label = strings.settingsAccountLabel,
                    value = metaAccountDisplayName ?: strings.settingsNotSignedIn,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoveatedRenderingSectionCard(
    platformBridge: PlatformAppBridge,
    preferences: FoveationPreferences,
    onUpdatePreferences: (FoveationPreferences) -> Unit,
) {
    val strings = LocalAppStrings.current
    val foveationEnabled = preferences.mode != FoveatedRenderingMode.DISABLED
    val eyeTrackingGranted = LocalPermissionSnapshot.current.eyeTrackingPermissionGranted
    val isCompactModes = screenWidthDp() < 720.dp

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = tween(220))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.CenterFocusStrong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.foveationSectionTitle,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = strings.foveationSectionSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = strings.foveationModeLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val modes = listOf(
                Triple(
                    FoveatedRenderingMode.EYE_TRACKED,
                    strings.foveationModeEyeTracked,
                    strings.foveationModeEyeTrackedDesc,
                ),
                Triple(
                    FoveatedRenderingMode.FIXED,
                    strings.foveationModeFixed,
                    strings.foveationModeFixedDesc,
                ),
                Triple(
                    FoveatedRenderingMode.DISABLED,
                    strings.foveationModeDisabled,
                    strings.foveationModeDisabledDesc,
                ),
            )
            val renderModeCard: @Composable (Triple<FoveatedRenderingMode, String, String>, Modifier) -> Unit =
                { (mode, title, desc), cardModifier ->
                    val selected = preferences.mode == mode
                    SpatialSelectableCard(
                        selected = selected,
                        onClick = { onUpdatePreferences(preferences.copy(mode = mode)) },
                        modifier = cardModifier,
                        cornerRadius = 16.dp,
                    ) { colors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.titleColor,
                                modifier = Modifier.weight(1f),
                            )
                            SpatialSelectedCheckBadge(
                                selected = selected,
                                contentDescription = strings.settingsLanguageActive,
                                tint = colors.titleColor,
                            )
                        }
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.subtitleColor,
                        )
                    }
                }

            if (isCompactModes) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    modes.forEach { modeItem ->
                        renderModeCard(modeItem, Modifier.fillMaxWidth())
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    modes.forEach { modeItem ->
                        renderModeCard(modeItem, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }

            AnimatedVisibility(
                visible = foveationEnabled,
                enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(150)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.foveationLevelLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FoveationLevel.entries.forEach { level ->
                                val label = when (level) {
                                    FoveationLevel.LOW -> strings.foveationLevelLow
                                    FoveationLevel.MEDIUM -> strings.foveationLevelMedium
                                    FoveationLevel.HIGH -> strings.foveationLevelHigh
                                    FoveationLevel.TOP_HIGH -> strings.foveationLevelTopHigh
                                }
                                FilterChip(
                                    selected = preferences.level == level,
                                    onClick = { onUpdatePreferences(preferences.copy(level = level)) },
                                    label = { Text(label) },
                                    modifier = Modifier.height(44.dp),
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    UpdateToggleRow(
                        title = strings.foveationDynamicLabel,
                        subtitle = strings.foveationDynamicDesc,
                        checked = preferences.dynamicFoveation,
                        onCheckedChange = { onUpdatePreferences(preferences.copy(dynamicFoveation = it)) },
                    )

                    UpdateToggleRow(
                        title = strings.foveationSubsampledLabel,
                        subtitle = strings.foveationSubsampledDesc,
                        checked = preferences.subsampledLayout,
                        onCheckedChange = { onUpdatePreferences(preferences.copy(subsampledLayout = it)) },
                    )

                    AnimatedVisibility(
                        visible = preferences.mode == FoveatedRenderingMode.EYE_TRACKED && platformBridge.supportsDirectApkInstall,
                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val isCompactPermission = screenWidthDp() < 640.dp
                            val permissionMessage: @Composable (Modifier) -> Unit = { msgModifier ->
                                Row(
                                    modifier = msgModifier,
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Visibility,
                                        contentDescription = null,
                                        tint = if (eyeTrackingGranted) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.tertiary
                                        },
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = if (eyeTrackingGranted) {
                                            strings.foveationEyePermissionGranted
                                        } else {
                                            strings.foveationEyePermissionNeeded
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            if (isCompactPermission) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    permissionMessage(Modifier.fillMaxWidth())
                                    if (!eyeTrackingGranted) {
                                        OutlinedButton(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(42.dp),
                                            onClick = { platformBridge.requestEyeTrackingPermission() },
                                        ) {
                                            Text(strings.foveationGrantEyePermission)
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    permissionMessage(Modifier.weight(1f))
                                    if (!eyeTrackingGranted) {
                                        OutlinedButton(
                                            modifier = Modifier.height(42.dp),
                                            onClick = { platformBridge.requestEyeTrackingPermission() },
                                        ) {
                                            Text(strings.foveationGrantEyePermission)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppUpdateSectionCard(
    updateViewModel: AppUpdateViewModel,
    supportsDirectInstall: Boolean,
) {
    val strings = LocalAppStrings.current
    val state = updateViewModel.updateState
    val prefs = updateViewModel.preferences

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = tween(220))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val isCompactUpdate = screenWidthDp() < 640.dp
            val isBusy = state is AppUpdateState.Checking || state is AppUpdateState.Downloading
            val updateHeaderTitle: @Composable (Modifier) -> Unit = { titleModifier ->
                Row(
                    modifier = titleModifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.updateSectionTitle,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = strings.updateSectionSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val checkUpdateButton: @Composable (Modifier) -> Unit = { buttonModifier ->
                FilledTonalButton(
                    modifier = buttonModifier.height(48.dp),
                    enabled = !isBusy,
                    onClick = { updateViewModel.checkForUpdates(userInitiated = true) },
                ) {
                    if (state is AppUpdateState.Checking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (state is AppUpdateState.Checking) strings.updateChecking else strings.updateCheckNow)
                }
            }

            if (isCompactUpdate) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    updateHeaderTitle(Modifier.fillMaxWidth())
                    checkUpdateButton(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    updateHeaderTitle(Modifier.weight(1f))
                    checkUpdateButton(Modifier)
                }
            }

            when (state) {
                is AppUpdateState.UpToDate -> {
                    Text(
                        text = "${strings.updateUpToDate} (v${state.currentVersion})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                is AppUpdateState.Available -> {
                    val targetLabel = if (state.update.version.firstOrNull()?.isDigit() == true) {
                        "v${state.update.version}"
                    } else {
                        state.update.version
                    }
                    val actionLabel = if (supportsDirectInstall && !state.update.apkDownloadUrl.isNullOrBlank()) {
                        strings.updateDownloadInstall
                    } else {
                        strings.updateOpenRelease
                    }
                    if (isCompactUpdate) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "${strings.updateAvailableVersion}: $targetLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Button(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                onClick = { updateViewModel.openDialog() },
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(actionLabel)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "${strings.updateAvailableVersion}: $targetLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                modifier = Modifier.height(48.dp),
                                onClick = { updateViewModel.openDialog() },
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(actionLabel)
                            }
                        }
                    }
                }

                is AppUpdateState.Downloading -> {
                    val animatedProgress by animateFloatAsState(
                        targetValue = state.progress.coerceIn(0f, 1f),
                        animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
                        label = "settingsUpdateProgress",
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${strings.updateDownloading} ${(state.progress * 100f).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            OutlinedButton(
                                modifier = Modifier.height(38.dp),
                                onClick = { updateViewModel.cancelDownload() },
                            ) {
                                Text(strings.actionCancel)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                is AppUpdateState.ReadyToInstall -> {
                    Button(
                        modifier = Modifier.height(48.dp),
                        onClick = { updateViewModel.installDownloadedUpdate() },
                    ) {
                        Text(strings.updateInstallNow)
                    }
                }

                is AppUpdateState.Exported -> {
                    Text(
                        text = "${strings.updateSavedLocally}: ${state.apkFile.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                is AppUpdateState.Error -> {
                    val fallback = when (state.kind) {
                        UpdateErrorKind.CHECK_FAILED -> strings.updateErrorCheckFailed
                        UpdateErrorKind.DOWNLOAD_FAILED, UpdateErrorKind.INSTALL_FAILED -> strings.updateErrorDownloadFailed
                    }
                    Text(
                        text = state.rawMessage?.takeIf { it.isNotBlank() } ?: fallback,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                AppUpdateState.Idle, AppUpdateState.Checking -> {}
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Text(
                text = strings.updateChannelLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val channels = listOf(
                Triple(
                    UpdateChannel.STABLE,
                    strings.updateChannelStable,
                    strings.updateChannelStableDesc,
                ),
                Triple(
                    UpdateChannel.LATEST,
                    strings.updateChannelLatest,
                    strings.updateChannelLatestDesc,
                ),
            )
            val renderChannelCard: @Composable (Triple<UpdateChannel, String, String>, Modifier) -> Unit =
                { (channel, title, desc), cardModifier ->
                    val selected = prefs.channel == channel
                    SpatialSelectableCard(
                        selected = selected,
                        onClick = { updateViewModel.setUpdateChannel(channel) },
                        modifier = cardModifier,
                        cornerRadius = 16.dp,
                    ) { colors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.titleColor,
                                modifier = Modifier.weight(1f),
                            )
                            SpatialSelectedCheckBadge(
                                selected = selected,
                                contentDescription = strings.settingsLanguageActive,
                                tint = colors.titleColor,
                            )
                        }
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.subtitleColor,
                        )
                    }
                }

            if (isCompactUpdate) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    channels.forEach { channelItem ->
                        renderChannelCard(channelItem, Modifier.fillMaxWidth())
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    channels.forEach { channelItem ->
                        renderChannelCard(channelItem, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }

            UpdateToggleRow(
                title = strings.updateAutoCheckLabel,
                subtitle = strings.updateAutoCheckDesc,
                checked = prefs.autoCheckOnStartup,
                onCheckedChange = { updateViewModel.setAutoCheckOnStartup(it) },
            )
        }
    }
}

@Composable
private fun UpdateToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .picoSpatialInteractive(
                shape = RoundedCornerShape(14.dp),
                enableScale = false,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
            )
        }
    }
}

@Composable
private fun LanguageOptionCard(
    language: AppLanguage,
    selected: Boolean,
    activeLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badgeContainer by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = tween(200),
        label = "languageBadgeBg",
    )
    val badgeContent by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "languageBadgeFg",
    )

    SpatialSelectableCard(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(18.dp),
        verticalSpacing = 10.dp,
    ) { colors ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeContainer,
            ) {
                Text(
                    text = language.badge,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = badgeContent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            SpatialSelectedCheckBadge(
                selected = selected,
                contentDescription = activeLabel,
                tint = colors.titleColor,
                iconSize = 22.dp,
            )
        }

        Text(
            text = language.nativeName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.titleColor,
        )

        Spacer(Modifier.height(2.dp))

        Text(
            text = if (selected) activeLabel else language.englishName,
            style = MaterialTheme.typography.bodySmall,
            color = colors.subtitleColor,
        )
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}
