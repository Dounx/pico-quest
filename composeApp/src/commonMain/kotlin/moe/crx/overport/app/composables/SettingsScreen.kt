package moe.crx.overport.app.composables

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.PlatformAppBridge
import moe.crx.overport.app.i18n.AppLanguage
import moe.crx.overport.app.i18n.LocalAppLanguage
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.input.picoSpatialInteractive
import moe.crx.overport.app.model.AppUpdateState
import moe.crx.overport.app.model.AppUpdateViewModel
import moe.crx.overport.app.model.FeedbackViewModel
import moe.crx.overport.foveation.FoveatedRenderingMode
import moe.crx.overport.foveation.FoveationLevel
import moe.crx.overport.foveation.FoveationPreferences
import moe.crx.overport.versions.VersionManager
import org.jetbrains.compose.resources.painterResource
import overportapp.composeapp.generated.resources.Res
import overportapp.composeapp.generated.resources.picoquest_icon

@Composable
fun SettingsScreen(
    platformBridge: PlatformAppBridge,
    metaAccountDisplayName: String?,
    updateViewModel: AppUpdateViewModel,
    feedbackViewModel: FeedbackViewModel,
    foveationPreferences: FoveationPreferences,
    onUpdateFoveation: (FoveationPreferences) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
) {
    val strings = LocalAppStrings.current
    val currentLanguage = LocalAppLanguage.current
    val scrollState = rememberScrollState()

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

        FoveatedRenderingSectionCard(
            platformBridge = platformBridge,
            preferences = foveationPreferences,
            onUpdatePreferences = onUpdateFoveation,
        )

        AppUpdateSectionCard(
            updateViewModel = updateViewModel,
            supportsDirectInstall = platformBridge.supportsDirectApkInstall,
        )

        AppFeedbackSectionCard(feedbackViewModel = feedbackViewModel)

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

@Composable
private fun FoveatedRenderingSectionCard(
    platformBridge: PlatformAppBridge,
    preferences: FoveationPreferences,
    onUpdatePreferences: (FoveationPreferences) -> Unit,
) {
    val strings = LocalAppStrings.current
    val foveationEnabled = preferences.mode != FoveatedRenderingMode.DISABLED
    val eyeTrackingGranted = platformBridge.isEyeTrackingPermissionGranted()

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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                modes.forEach { (mode, title, desc) ->
                    val selected = preferences.mode == mode
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .picoSpatialInteractive(
                                shape = RoundedCornerShape(16.dp),
                                onClick = { onUpdatePreferences(preferences.copy(mode = mode)) },
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = strings.settingsLanguageActive,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }

            if (foveationEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.foveationLevelLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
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

                if (preferences.mode == FoveatedRenderingMode.EYE_TRACKED && platformBridge.supportsDirectApkInstall) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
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

@Composable
private fun AppFeedbackSectionCard(
    feedbackViewModel: FeedbackViewModel,
) {
    val strings = LocalAppStrings.current
    val reports = feedbackViewModel.recentReports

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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.BugReport,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.feedbackSectionTitle,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = strings.feedbackSectionSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FilledTonalButton(
                    modifier = Modifier.height(48.dp),
                    onClick = { feedbackViewModel.openGeneralFeedback() },
                ) {
                    Icon(Icons.Default.BugReport, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.feedbackOpenFormButton)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            if (reports.isEmpty()) {
                Text(
                    text = strings.feedbackNoReportsYet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "${strings.feedbackRecentReportsLabel} (${reports.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                reports.take(3).forEach { report ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = report.appName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(categoryLabel(report.category, strings))
                                        if (report.packageName.isNotBlank()) {
                                            append(" • ")
                                            append(report.packageName)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    feedbackViewModel.copySavedReport(report, strings.feedbackCopiedBanner)
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = strings.feedbackCopyReport,
                                )
                            }
                            IconButton(
                                onClick = { feedbackViewModel.openSavedReportGithub(report) },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.OpenInBrowser,
                                    contentDescription = strings.feedbackSubmitGithub,
                                )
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
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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

                val isBusy = state is AppUpdateState.Checking || state is AppUpdateState.Downloading
                FilledTonalButton(
                    modifier = Modifier.height(48.dp),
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

            when (state) {
                is AppUpdateState.UpToDate -> {
                    Text(
                        text = "${strings.updateUpToDate} (v${state.currentVersion})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                is AppUpdateState.Available -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${strings.updateAvailableVersion}: v${state.update.version}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Button(
                            modifier = Modifier.height(48.dp),
                            onClick = { updateViewModel.openDialog() },
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (supportsDirectInstall && !state.update.apkDownloadUrl.isNullOrBlank()) {
                                    strings.updateDownloadInstall
                                } else {
                                    strings.updateOpenRelease
                                }
                            )
                        }
                    }
                }

                is AppUpdateState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${strings.updateDownloading} ${(state.progress * 100f).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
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
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                AppUpdateState.Idle, AppUpdateState.Checking -> {}
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            UpdateToggleRow(
                title = strings.updateAutoCheckLabel,
                subtitle = strings.updateAutoCheckDesc,
                checked = prefs.autoCheckOnStartup,
                onCheckedChange = { updateViewModel.setAutoCheckOnStartup(it) },
            )

            UpdateToggleRow(
                title = strings.updatePrereleaseLabel,
                subtitle = strings.updatePrereleaseDesc,
                checked = prefs.includePrereleases,
                onCheckedChange = { updateViewModel.setIncludePrereleases(it) },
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
                onCheckedChange = onCheckedChange,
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
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        modifier = modifier.picoSpatialInteractive(
            shape = RoundedCornerShape(18.dp),
            onClick = onClick,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                ) {
                    Text(
                        text = language.badge,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                if (selected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = activeLabel,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Text(
                text = language.nativeName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = if (selected) activeLabel else language.englishName,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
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
        )
    }
}
