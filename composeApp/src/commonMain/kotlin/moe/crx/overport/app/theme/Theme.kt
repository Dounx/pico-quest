package moe.crx.overport.app.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = SpatialBlue80,
    onPrimary = SpatialBlue20,
    primaryContainer = SpatialBlue30,
    onPrimaryContainer = SpatialBlue90,
    secondary = SpatialSlate80,
    onSecondary = SpatialSlate20,
    secondaryContainer = SpatialSlate30,
    onSecondaryContainer = SpatialSlate90,
    tertiary = SpatialAmber80,
    onTertiary = SpatialAmber20,
    tertiaryContainer = SpatialAmber30,
    onTertiaryContainer = SpatialAmber90,
    background = SpatialBgDark,
    onBackground = SpatialOnSurface,
    surface = SpatialSurfaceDark,
    onSurface = SpatialOnSurface,
    surfaceVariant = SpatialSurfaceVariant,
    onSurfaceVariant = SpatialOnSurfaceVariant,
    surfaceContainerLowest = SpatialSurfaceLowest,
    surfaceContainerLow = SpatialSurfaceLow,
    surfaceContainer = SpatialSurfaceContainer,
    surfaceContainerHigh = SpatialSurfaceHigh,
    surfaceContainerHighest = SpatialSurfaceHighest,
    outline = SpatialOutline,
    outlineVariant = SpatialOutlineVariant,
    error = SpatialError80,
    onError = SpatialError20,
    errorContainer = SpatialError30,
    onErrorContainer = SpatialError90,
)

private val LightColorScheme = lightColorScheme(
    primary = SpatialBlue40,
    secondary = SpatialSlate40,
    tertiary = SpatialAmber40,
)

@Composable
fun OverportTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
