package moe.crx.overport.app.composables

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.AndroidPlatform
import moe.crx.overport.app.getPlatform
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.input.picoSpatialInteractive
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
@Preview
fun StartingCard(
    showLoading: Boolean = false,
    currentString: String? = null,
    onCardClick: () -> Unit = {}
) {
    val strokeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val strings = LocalAppStrings.current
    val cardShape = RoundedCornerShape(28.dp)

    Card(
        shape = cardShape,
        modifier = Modifier
            .padding(20.dp)
            .fillMaxSize()
            .drawBehind {
                if (!showLoading) {
                    drawRoundRect(
                        color = strokeColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(
                                    14.dp.toPx(),
                                    10.dp.toPx()
                                ),
                                0f,
                            )
                        ),
                        cornerRadius = CornerRadius(28.dp.toPx())
                    )
                }
            }
            .picoSpatialInteractive(
                shape = cardShape,
                enabled = !showLoading,
                enableScale = false,
                showRestingBorder = false,
                onClick = if (!showLoading) onCardClick else null,
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
        )
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!showLoading) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                    modifier = Modifier.size(84.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.UploadFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.padding(top = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = strings.selectApkToBegin,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (getPlatform() !is AndroidPlatform) {
                        Text(
                            text = strings.orDragAndDrop,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                BreathingIcon(
                    modifier = Modifier
                        .padding(16.dp)
                        .rotate(30f)
                        .width(96.dp)
                        .height(96.dp)
                )
                Text(
                    text = currentString ?: strings.decodingApk,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
