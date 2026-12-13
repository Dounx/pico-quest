package moe.crx.overport.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.i18n.LocalAppStrings
import java.awt.Desktop
import java.net.URI

@Composable
actual fun MetaSsoLoginView(
    loginUrl: String,
    onCallbackUri: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var callbackInput by remember { mutableStateOf("") }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = strings.metaWebViewTitle,
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = strings.metaDesktopLoginGuide,
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                modifier = Modifier.height(52.dp),
                onClick = {
                    runCatching {
                        if (Desktop.isDesktopSupported()) {
                            Desktop.getDesktop().browse(URI(loginUrl))
                        }
                    }
                }
            ) {
                Text(strings.metaOpenLoginPage)
            }
            OutlinedTextField(
                value = callbackInput,
                onValueChange = { callbackInput = it },
                label = { Text(strings.metaCallbackUriLabel) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    modifier = Modifier.height(52.dp),
                    onClick = onCancel,
                ) {
                    Text(strings.actionCancel)
                }
                Button(
                    modifier = Modifier.height(52.dp),
                    enabled = callbackInput.isNotBlank(),
                    onClick = { onCallbackUri(callbackInput.trim()) },
                ) {
                    Text(strings.metaCompleteSignIn)
                }
            }
        }
    }
}
