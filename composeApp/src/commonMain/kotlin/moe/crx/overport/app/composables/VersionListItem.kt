package moe.crx.overport.app.composables

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.input.picoSpatialInteractive
import moe.crx.overport.versions.OverportRelease
import moe.crx.overport.versions.VersionManager.Companion.isIncompatible

@Composable
fun VersionListItem(release: OverportRelease, index: Int, isInstalled: Boolean, onSelected: () -> Unit) {
    val strings = LocalAppStrings.current
    val incompatible = isIncompatible(release)
    val itemShape = RoundedCornerShape(14.dp)

    ListItem(
        modifier = Modifier
            .alpha(if (incompatible) 0.55f else 1f)
            .picoSpatialInteractive(
                shape = itemShape,
                enabled = !incompatible,
                onClick = onSelected,
            ),
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        headlineContent = {
            FlowRow(
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(release.version, style = MaterialTheme.typography.titleMedium)
                if (index == 0) {
                    Badge(
                        containerColor = Color(0xFF1565C0),
                        contentColor = Color.White,
                    ) {
                        Text(strings.tagLatest, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
                if (release.isExperimental) {
                    Badge(
                        containerColor = Color(0xFFB45309),
                        contentColor = Color.White,
                    ) {
                        Text(strings.tagExperimental, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
                if (release.isCustom) {
                    Badge(
                        containerColor = Color(0xFF9D174D),
                        contentColor = Color.White,
                    ) {
                        Text(strings.tagCustom, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
            }
        },
        supportingContent = {
            Text(
                text = when {
                    isInstalled && !incompatible -> strings.statusInstalled
                    isInstalled -> strings.statusInstalledIncompatible
                    !incompatible -> strings.statusNotInstalled
                    else -> strings.statusNotInstalledIncompatible
                },
                color = if (incompatible) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        },
        trailingContent = {
            if (!isInstalled && !incompatible) {
                Icon(
                    Icons.Default.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    )
}