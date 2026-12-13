package moe.crx.overport.app.composables

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import moe.crx.overport.app.LocalOverlayBackHandlerRegistry
import moe.crx.overport.app.i18n.LocalAppStrings

@Composable
fun ErrorDialog(title: String, message: String, onDismiss: () -> Unit) {
    val strings = LocalAppStrings.current
    val backRegistry = LocalOverlayBackHandlerRegistry.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    DisposableEffect(backRegistry) {
        val handler: () -> Boolean = {
            currentOnDismiss()
            true
        }
        backRegistry.push(handler)
        onDispose { backRegistry.remove(handler) }
    }
    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = { Text(title) },
        text = { Text(message, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            TextButton(onClick = { onDismiss() }) {
                Text(strings.actionDismiss)
            }
        },
    )
}
