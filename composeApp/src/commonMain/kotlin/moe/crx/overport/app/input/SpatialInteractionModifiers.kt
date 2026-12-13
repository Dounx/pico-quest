package moe.crx.overport.app.input

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
    onClick: (() -> Unit)? = null,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val haptic = LocalHapticFeedback.current
    val inputMode = LocalPicoInputMode.current

    val isHighlighted = enabled && (isHovered || isFocused)
    val targetScale = when {
        !enableScale || !isHighlighted -> 1.0f
        inputMode == PicoInputMode.EYE_HAND -> 1.028f
        else -> 1.018f
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = 120),
    )

    val highlightColor = when {
        isFocused -> MaterialTheme.colorScheme.primary
        isHovered -> MaterialTheme.colorScheme.secondary
        else -> Color.Transparent
    }
    val borderColor by animateColorAsState(
        targetValue = highlightColor,
        animationSpec = tween(durationMillis = 120),
    )

    val base = this
        .scale(animatedScale)
        .clip(shape)
        .border(
            width = if (isHighlighted) 2.5.dp else 1.dp,
            color = if (isHighlighted) borderColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
            shape = shape,
        )
        .hoverable(interactionSource = interactionSource, enabled = enabled)
        .focusable(enabled = enabled, interactionSource = interactionSource)
        .onKeyEvent { event ->
            if (enabled && onClick != null && event.type == KeyEventType.KeyUp && isActivationKey(event.key)) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
                true
            } else {
                false
            }
        }

    if (onClick != null) {
        base.clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )
    } else {
        base
    }
}

fun Modifier.picoGlobalShortcuts(
    isTextInputFocused: Boolean = false,
    onCommand: (PicoInputCommand) -> Unit,
): Modifier = onPreviewKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown) {
        return@onPreviewKeyEvent false
    }
    val command = mapKeyEventToCommand(event, isTextInputFocused)
    if (command != null) {
        onCommand(command)
        true
    } else {
        false
    }
}

private fun isActivationKey(key: Key): Boolean {
    return key == Key.Enter ||
        key == Key.NumPadEnter ||
        key == Key.Spacebar ||
        key == Key.DirectionCenter ||
        key == Key.ButtonA
}

private fun mapKeyEventToCommand(event: KeyEvent, isTextInputFocused: Boolean): PicoInputCommand? {
    val modifierPressed = event.isCtrlPressed || event.isMetaPressed
    return when {
        event.key == Key.Escape || event.key == Key.ButtonB -> PicoInputCommand.NavigateBack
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
