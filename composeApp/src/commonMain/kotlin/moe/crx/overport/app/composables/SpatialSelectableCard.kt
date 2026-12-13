package moe.crx.overport.app.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.input.picoSpatialInteractive

@Immutable
data class SpatialSelectableColors(
    val titleColor: Color,
    val subtitleColor: Color,
    val accentColor: Color,
)

@Composable
fun SpatialSelectableCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    unselectedContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    verticalSpacing: Dp = 6.dp,
    content: @Composable ColumnScope.(SpatialSelectableColors) -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            unselectedContainerColor
        },
        animationSpec = tween(durationMillis = 200),
        label = "selectableCardContainer",
    )
    val titleColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 200),
        label = "selectableCardTitle",
    )
    val subtitleColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 200),
        label = "selectableCardSubtitle",
    )
    val accentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(durationMillis = 200),
        label = "selectableCardAccent",
    )

    val colors = SpatialSelectableColors(
        titleColor = titleColor,
        subtitleColor = subtitleColor,
        accentColor = accentColor,
    )

    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = modifier.picoSpatialInteractive(
            shape = shape,
            onClick = onClick,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        ) {
            content(colors)
        }
    }
}

@Composable
fun SpatialSelectedCheckBadge(
    selected: Boolean,
    contentDescription: String?,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    iconSize: Dp = 18.dp,
) {
    AnimatedVisibility(
        visible = selected,
        enter = scaleIn(tween(180)) + fadeIn(tween(160)),
        exit = scaleOut(tween(140)) + fadeOut(tween(120)),
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}
