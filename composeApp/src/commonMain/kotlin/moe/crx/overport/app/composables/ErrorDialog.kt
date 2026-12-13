package moe.crx.overport.app.composables

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.i18n.LocalAppStrings

@Composable
fun ErrorDialog(
    title: String,
    message: String,
    onReportIssue: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = { Text(title) },
        text = { Text(message, modifier = Modifier.verticalScroll(rememberScrollState())) },
        dismissButton = if (onReportIssue != null) {
            {
                FilledTonalButton(onClick = onReportIssue) {
                    Icon(Icons.Default.BugReport, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.feedbackReportAction)
                }
            }
        } else {
            null
        },
        confirmButton = {
            TextButton(onClick = { onDismiss() }) {
                Text(strings.actionDismiss)
            }
        },
    )
}
