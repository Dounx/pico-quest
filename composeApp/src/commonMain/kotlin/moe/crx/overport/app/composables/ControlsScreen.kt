package moe.crx.overport.app.composables

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.LocalPermissionSnapshot
import moe.crx.overport.app.PlatformAppBridge
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.input.LocalInputSnapshot
import moe.crx.overport.app.input.PicoInputMode
import moe.crx.overport.app.screenWidthDp

@Composable
fun ControlsScreen(
    platformBridge: PlatformAppBridge,
    onSelectInputMode: (PicoInputMode) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val snapshot = LocalInputSnapshot.current
    val permissions = LocalPermissionSnapshot.current
    val canInstallPackages = permissions.canRequestPackageInstalls
    val strings = LocalAppStrings.current
    val screenWidth = screenWidthDp()
    val isCompactCards = screenWidth < 720.dp
    val isCompactHeader = screenWidth < 640.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = strings.controlsTitle,
            style = MaterialTheme.typography.headlineSmall,
        )

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val statusSummary: @Composable (Modifier) -> Unit = { summaryModifier ->
                Row(
                    modifier = summaryModifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(
                        imageVector = if (canInstallPackages) Icons.Default.CheckCircle else Icons.Default.Security,
                        contentDescription = null,
                        tint = if (canInstallPackages) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        },
                        modifier = Modifier.size(32.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (platformBridge.isPicoSpacePro) strings.controlsPicoDetected else strings.controlsStandardRuntime,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = if (!platformBridge.supportsDirectApkInstall) {
                                strings.controlsDesktopExportHint
                            } else if (canInstallPackages) {
                                strings.controlsInstallReady
                            } else {
                                strings.controlsInstallNeedPermission
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val needsGrantButton = platformBridge.supportsDirectApkInstall && !canInstallPackages
            if (isCompactHeader) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    statusSummary(Modifier.fillMaxWidth())
                    if (needsGrantButton) {
                        Button(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            onClick = { platformBridge.openUnknownSourcesSettings() },
                        ) {
                            Text(strings.controlsGrantInstall)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    statusSummary(Modifier.weight(1f))
                    if (needsGrantButton) {
                        Button(
                            modifier = Modifier.height(52.dp),
                            onClick = { platformBridge.openUnknownSourcesSettings() },
                        ) {
                            Text(strings.controlsGrantInstall)
                        }
                    }
                }
            }
        }

        val renderModeCards: @Composable (Modifier) -> Unit = { cardModifier ->
            InputModeCard(
                title = strings.inputModeEyeHand,
                status = if (snapshot.eyeHandAvailable) strings.statusReady else strings.statusUnavailable,
                description = strings.inputHintEyeHand,
                icon = Icons.Default.PanTool,
                selected = snapshot.activeMode == PicoInputMode.EYE_HAND,
                onClick = { onSelectInputMode(PicoInputMode.EYE_HAND) },
                modifier = cardModifier,
            )

            InputModeCard(
                title = strings.inputModeController,
                status = if (snapshot.controllerConnected) strings.statusConnected else strings.statusStandby,
                description = strings.inputHintController,
                icon = Icons.Default.SportsEsports,
                selected = snapshot.activeMode == PicoInputMode.CONTROLLER,
                onClick = { onSelectInputMode(PicoInputMode.CONTROLLER) },
                modifier = cardModifier,
            )

            InputModeCard(
                title = strings.inputModeSmartype,
                status = snapshot.smartypeDeviceName ?: if (snapshot.smartypeConnected) strings.statusConnected else strings.statusStandby,
                description = strings.inputHintSmartype,
                icon = Icons.Default.Keyboard,
                selected = snapshot.activeMode == PicoInputMode.SMARTYPE_KEYBOARD,
                onClick = { onSelectInputMode(PicoInputMode.SMARTYPE_KEYBOARD) },
                modifier = cardModifier,
            )
        }

        if (isCompactCards) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                renderModeCards(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                renderModeCards(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun InputModeCard(
    title: String,
    status: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SpatialSelectableCard(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 22.dp,
        unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentPadding = PaddingValues(20.dp),
        verticalSpacing = 10.dp,
    ) { colors ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentColor,
                modifier = Modifier.size(30.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.titleColor,
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accentColor,
                )
            }
            SpatialSelectedCheckBadge(
                selected = selected,
                contentDescription = null,
                tint = colors.titleColor,
                iconSize = 20.dp,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = colors.subtitleColor,
        )
    }
}
