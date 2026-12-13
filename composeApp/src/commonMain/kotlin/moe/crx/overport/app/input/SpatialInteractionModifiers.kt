package moe.crx.overport.app.input

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

fun Modifier.picoSpatialInteractive(
    shape: Shape = RoundedCornerShape(20.dp),
    enabled: Boolean = true,
    enableScale: Boolean = true,
    showRestingBorder: Boolean = true,
    role: Role = Role.Button,
    onClick: (() -> Unit)? = null,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val inputMode = LocalPicoInputMode.current

    val isHighlighted = enabled && (isHovered || isFocused)
    val isActivePress = enabled && isPressed && onClick != null
    val targetScale = when {
        !enableScale -> 1.0f
        isActivePress -> 0.975f
        !isHighlighted -> 1.0f
        inputMode == PicoInputMode.EYE_HAND -> 1.028f
        else -> 1.018f
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "spatialScale",
    )

    val restingBorderColor = if (showRestingBorder) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    } else {
        Color.Transparent
    }
    val targetBorderColor = when {
        isActivePress -> MaterialTheme.colorScheme.primary
        enabled && isFocused -> MaterialTheme.colorScheme.primary
        enabled && isHovered -> MaterialTheme.colorScheme.secondary
        else -> restingBorderColor
    }
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = 160),
        label = "spatialBorderColor",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isHighlighted || isActivePress) 2.dp else 1.dp,
        animationSpec = tween(durationMillis = 160),
        label = "spatialBorderWidth",
    )

    val visualBase = this
        .graphicsLayer {
            scaleX = animatedScale
            scaleY = animatedScale
        }
        .clip(shape)
        .border(
            width = borderWidth,
            color = borderColor,
            shape = shape,
        )
        .hoverable(interactionSource = interactionSource, enabled = enabled)

    if (onClick != null) {
        visualBase
            .onKeyEvent { event ->
                if (enabled && event.type == KeyEventType.KeyUp && isControllerActivationKey(event.key)) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = role,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
    } else {
        visualBase
    }
}

fun Modifier.picoGlobalShortcuts(
    isTextInputFocused: Boolean = false,
    suppressNonBackShortcuts: Boolean = false,
    onCommand: (PicoInputCommand) -> Unit,
): Modifier = onPreviewKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown) {
        return@onPreviewKeyEvent false
    }
    val command = mapKeyEventToCommand(event, isTextInputFocused, suppressNonBackShortcuts)
    if (command != null) {
        onCommand(command)
        true
    } else {
        false
    }
}

private fun isControllerActivationKey(key: Key): Boolean {
    return key == Key.ButtonA
}

private fun mapKeyEventToCommand(
    event: KeyEvent,
    isTextInputFocused: Boolean,
    suppressNonBackShortcuts: Boolean,
): PicoInputCommand? {
    if (event.key == Key.Escape || event.key == Key.ButtonB) {
        return PicoInputCommand.NavigateBack
    }
    if (suppressNonBackShortcuts) {
        return null
    }
    val modifierPressed = event.isCtrlPressed || event.isMetaPressed
    return when {
        event.key == Key.ButtonL1 -> PicoInputCommand.PreviousTab
        event.key == Key.ButtonR1 -> PicoInputCommand.NextTab
        event.key == Key.ButtonX -> PicoInputCommand.Refresh
        event.key == Key.ButtonY -> PicoInputCommand.FocusSearch
        event.key == Key.F5 -> PicoInputCommand.Refresh
        modifierPressed && event.key == Key.F -> PicoInputCommand.FocusSearch
        modifierPressed && event.key == Key.R -> PicoInputCommand.Refresh
        modifierPressed && event.key == Key.L -> PicoInputCommand.OpenLogin
        modifierPressed && event.key == Key.One -> PicoInputCommand.SwitchTab(0)
        modifierPressed && event.key == Key.Two -> PicoInputCommand.SwitchTab(1)
        modifierPressed && event.key == Key.Three -> PicoInputCommand.SwitchTab(2)
        modifierPressed && event.key == Key.Four -> PicoInputCommand.SwitchTab(3)
        !isTextInputFocused && event.key == Key.Slash -> PicoInputCommand.FocusSearch
        else -> null
    }
}
