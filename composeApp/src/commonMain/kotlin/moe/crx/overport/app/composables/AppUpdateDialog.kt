package moe.crx.overport.app.composables

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.LocalOverlayBackHandlerRegistry
import moe.crx.overport.app.LocalPermissionSnapshot
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.model.AppUpdateState
import moe.crx.overport.app.model.AppUpdateViewModel
import moe.crx.overport.app.model.UpdateErrorKind
import moe.crx.overport.update.UpdateChannel

@Composable
fun AppUpdateDialog(
    updateViewModel: AppUpdateViewModel,
    supportsDirectInstall: Boolean,
) {
    val strings = LocalAppStrings.current
    val permissions = LocalPermissionSnapshot.current
    val backRegistry = LocalOverlayBackHandlerRegistry.current
    val update = updateViewModel.availableUpdate() ?: return
    val state = updateViewModel.updateState
    val currentState by rememberUpdatedState(state)

    DisposableEffect(backRegistry) {
        val handler: () -> Boolean = {
            if (currentState !is AppUpdateState.Downloading) {
                updateViewModel.dismissDialog()
            }
            true
        }
        backRegistry.push(handler)
        onDispose { backRegistry.remove(handler) }
    }

    AlertDialog(
        onDismissRequest = {
            if (state !is AppUpdateState.Downloading) {
                updateViewModel.dismissDialog()
            }
        },
        icon = {
            Icon(
                imageVector = Icons.Default.CloudDownload,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            val channelLabel = if (update.channel == UpdateChannel.LATEST) {
                strings.updateChannelLatest
            } else {
                strings.updateChannelStable
            }
            val targetLabel = if (update.version.firstOrNull()?.isDigit() == true) {
                "v${update.version}"
            } else {
                update.version
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${strings.updateAvailableVersion} ($channelLabel)")
                Text(
                    text = "v${updateViewModel.currentVersion} -> $targetLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = if (state is AppUpdateState.Downloading) 140.dp else 180.dp),
                ) {
                    Text(
                        text = update.changelog.ifBlank { strings.updateNoChangelog },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(14.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }

                when (state) {
                    is AppUpdateState.Downloading -> {
                        val percent = (state.progress * 100f).toInt()
                        val animatedProgress by animateFloatAsState(
                            targetValue = state.progress.coerceIn(0f, 1f),
                            animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
                            label = "dialogUpdateProgress",
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = strings.updateDownloading,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    is AppUpdateState.ReadyToInstall -> {
                        if (state.needsPermission && !permissions.canRequestPackageInstalls) {
                            Text(
                                text = strings.metaInstallPermissionHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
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

                    else -> {}
                }
            }
        },
        dismissButton = {
            if (state is AppUpdateState.Downloading) {
                TextButton(onClick = { updateViewModel.cancelDownload() }) {
                    Text(strings.actionCancel)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { updateViewModel.skipCurrentUpdate() }) {
                        Text(strings.updateSkipVersion)
                    }
                    TextButton(onClick = { updateViewModel.dismissDialog() }) {
                        Text(strings.updateLater)
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is AppUpdateState.Downloading -> {
                    Button(
                        enabled = false,
                        modifier = Modifier.height(48.dp),
                        onClick = {},
                    ) {
                        Text(strings.updateDownloading)
                    }
                }

                is AppUpdateState.ReadyToInstall -> {
                    Button(
                        modifier = Modifier.height(48.dp),
                        onClick = { updateViewModel.installDownloadedUpdate() },
                    ) {
                        Icon(Icons.Default.InstallMobile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.updateInstallNow)
                    }
                }

                else -> {
                    val canDownloadApk = supportsDirectInstall && !update.apkDownloadUrl.isNullOrBlank()
                    Button(
                        modifier = Modifier.height(48.dp),
                        onClick = {
                            if (canDownloadApk) {
                                updateViewModel.downloadAndInstallUpdate()
                            } else {
                                updateViewModel.openReleasePage()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (canDownloadApk) Icons.Default.CloudDownload else Icons.Default.OpenInBrowser,
                            contentDescription = null,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (canDownloadApk) strings.updateDownloadInstall else strings.updateOpenRelease)
                    }
                }
            }
        },
    )
}
