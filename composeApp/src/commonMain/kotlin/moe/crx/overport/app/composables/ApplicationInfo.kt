package moe.crx.overport.app.composables

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.crx.overport.app.decodeBitmap
import moe.crx.overport.app.util.ModifierUtil.rounded
import moe.crx.overport.config.getApplicationInfo
import org.jetbrains.compose.resources.stringResource
import overportapp.composeapp.generated.resources.Res
import overportapp.composeapp.generated.resources.unknown_package
import java.util.*

private data class CachedAppMetadata(
    val icon: ImageBitmap?,
    val cover: ImageBitmap?,
    val label: String?,
)

private val appMetadataCache = mutableMapOf<String, CachedAppMetadata>()

@Composable
fun ApplicationInfo(
    applicationName: String,
    applicationPackage: String,
    applicationVersion: String,
    applicationIcon: ImageBitmap? = null,
    forceLocalInfo: Boolean = false,
    useCover: Boolean = false,
) {
    val cached = remember(applicationPackage) { appMetadataCache[applicationPackage] }
    var iconIsLoading by remember(applicationPackage) { mutableStateOf(cached == null) }
    var onlineIcon by remember(applicationPackage) { mutableStateOf(cached?.icon) }
    var onlineCover by remember(applicationPackage) { mutableStateOf(cached?.cover) }
    var onlineLabel by rememberSaveable(applicationPackage) { mutableStateOf(cached?.label) }

    LaunchedEffect(applicationPackage) {
        val existing = appMetadataCache[applicationPackage]
        if (existing != null) {
            onlineIcon = existing.icon
            onlineCover = existing.cover
            onlineLabel = existing.label
            iconIsLoading = false
            return@LaunchedEffect
        }

        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                val info = getApplicationInfo(applicationPackage)
                val associated = info?.images?.associateBy { it.imageType }.orEmpty()
                val icon = associated["APP_IMG_ICON"] ?: associated["APP_IMG_COVER_SQUARE"]
                val cover = associated["APP_IMG_COVER_SQUARE"] ?: associated["APP_IMG_ICON"]
                val iconBitmap = icon?.uri?.let {
                    runCatching { Base64.getDecoder().decode(it).decodeBitmap() }.getOrNull()
                }
                val coverBitmap = cover?.uri?.let {
                    runCatching { Base64.getDecoder().decode(it).decodeBitmap() }.getOrNull()
                }
                CachedAppMetadata(
                    icon = iconBitmap,
                    cover = coverBitmap,
                    label = info?.displayName,
                )
            }.getOrNull()
        }

        if (fetched != null) {
            appMetadataCache[applicationPackage] = fetched
            onlineIcon = fetched.icon
            onlineCover = fetched.cover
            onlineLabel = fetched.label
        }
        iconIsLoading = false
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            FadeVisibility(!iconIsLoading) {
                AnimatedContent((onlineCover.takeIf { useCover } ?: onlineIcon)
                    .takeIf { !forceLocalInfo } ?: applicationIcon) {
                    if (it == null) {
                        Icon(
                            Icons.Default.Widgets,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp)
                        )
                    } else {
                        Image(
                            it,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp).rounded(8.dp)
                        )
                    }
                }
            }
            FadeVisibility(iconIsLoading) {
                CircularProgressIndicator(modifier = Modifier.size(48.dp))
            }
        }
        Column(
            modifier = Modifier.height(48.dp),
            verticalArrangement = Arrangement.Center
        ) {
            AnimatedContent(onlineLabel.takeIf { !forceLocalInfo } ?: applicationName) {
                Text("$it ($applicationVersion)")
            }
            Text(
                applicationPackage ?: stringResource(Res.string.unknown_package),
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}
