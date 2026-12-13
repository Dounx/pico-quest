package moe.crx.overport.app.composables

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
import moe.crx.overport.app.PlatformAppBridge
import moe.crx.overport.app.input.LocalInputSnapshot
import moe.crx.overport.app.input.PicoInputMode
import moe.crx.overport.app.input.picoSpatialInteractive
import org.jetbrains.compose.resources.stringResource
import overportapp.composeapp.generated.resources.Res
import overportapp.composeapp.generated.resources.controls_grant_install
import overportapp.composeapp.generated.resources.controls_install_ready
import overportapp.composeapp.generated.resources.controls_title
import overportapp.composeapp.generated.resources.input_hint_controller
import overportapp.composeapp.generated.resources.input_hint_eye_hand
import overportapp.composeapp.generated.resources.input_hint_smartype
import overportapp.composeapp.generated.resources.input_mode_controller
import overportapp.composeapp.generated.resources.input_mode_eye_hand
import overportapp.composeapp.generated.resources.input_mode_smartype

@Composable
fun ControlsScreen(
    platformBridge: PlatformAppBridge,
    onSelectInputMode: (PicoInputMode) -> Unit,
) {
    val snapshot = LocalInputSnapshot.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(Res.string.controls_title),
            style = MaterialTheme.typography.headlineSmall,
        )

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    imageVector = if (platformBridge.canRequestPackageInstalls()) Icons.Default.CheckCircle else Icons.Default.Security,
                    contentDescription = null,
                    tint = if (platformBridge.canRequestPackageInstalls()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                    modifier = Modifier.size(32.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (platformBridge.isPicoSpacePro) "Pico Space Pro / PICO OS 6 Detected" else "Standard Runtime",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (!platformBridge.supportsDirectApkInstall) {
                            "Desktop mode exports patched Pico Space Pro APKs locally."
                        } else if (platformBridge.canRequestPackageInstalls()) {
                            stringResource(Res.string.controls_install_ready)
                        } else {
                            "Grant Unknown Apps permission for one-click Quest app installation."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (platformBridge.supportsDirectApkInstall && !platformBridge.canRequestPackageInstalls()) {
                    Button(
                        modifier = Modifier.height(52.dp),
                        onClick = { platformBridge.openUnknownSourcesSettings() },
                    ) {
                        Text(stringResource(Res.string.controls_grant_install))
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            InputModeCard(
                title = stringResource(Res.string.input_mode_eye_hand),
                status = if (snapshot.eyeHandAvailable) "Ready" else "Unavailable",
                description = stringResource(Res.string.input_hint_eye_hand),
                icon = Icons.Default.PanTool,
                selected = snapshot.activeMode == PicoInputMode.EYE_HAND,
                onClick = { onSelectInputMode(PicoInputMode.EYE_HAND) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )

            InputModeCard(
                title = stringResource(Res.string.input_mode_controller),
                status = if (snapshot.controllerConnected) "Connected" else "Standby",
                description = stringResource(Res.string.input_hint_controller),
                icon = Icons.Default.SportsEsports,
                selected = snapshot.activeMode == PicoInputMode.CONTROLLER,
                onClick = { onSelectInputMode(PicoInputMode.CONTROLLER) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )

            InputModeCard(
                title = stringResource(Res.string.input_mode_smartype),
                status = snapshot.smartypeDeviceName ?: if (snapshot.smartypeConnected) "Connected" else "Standby",
                description = stringResource(Res.string.input_hint_smartype),
                icon = Icons.Default.Keyboard,
                selected = snapshot.activeMode == PicoInputMode.SMARTYPE_KEYBOARD,
                onClick = { onSelectInputMode(PicoInputMode.SMARTYPE_KEYBOARD) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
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
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
        ),
        modifier = modifier.picoSpatialInteractive(
            shape = RoundedCornerShape(22.dp),
            onClick = onClick,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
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
