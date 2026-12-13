package moe.crx.overport.app.composables

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import moe.crx.overport.app.i18n.AppStrings
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.input.LocalPicoInputMode
import moe.crx.overport.app.input.picoSpatialInteractive
import moe.crx.overport.app.model.FeedbackViewModel
import moe.crx.overport.feedback.FeedbackIssueCategory

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppFeedbackDialog(
    feedbackViewModel: FeedbackViewModel,
    onTextFocusChanged: (Boolean) -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val activeInputMode = LocalPicoInputMode.current
    val inputModeName = activeInputMode.name
    val canSubmit = (feedbackViewModel.appName.isNotBlank() || feedbackViewModel.packageName.isNotBlank()) &&
        !feedbackViewModel.isSubmitting

    Dialog(
        onDismissRequest = { feedbackViewModel.dismissDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 700.dp)
                .heightIn(max = 680.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.feedbackDialogTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = strings.feedbackDialogSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OutlinedTextField(
                        value = feedbackViewModel.appName,
                        onValueChange = { feedbackViewModel.appName = it },
                        label = { Text(strings.feedbackAppNameLabel) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { onTextFocusChanged(it.isFocused) },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = feedbackViewModel.packageName,
                            onValueChange = { feedbackViewModel.packageName = it },
                            label = { Text(strings.feedbackPackageNameLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .onFocusChanged { onTextFocusChanged(it.isFocused) },
                        )
                        OutlinedTextField(
                            value = feedbackViewModel.appVersion,
                            onValueChange = { feedbackViewModel.appVersion = it },
                            label = { Text(strings.feedbackAppVersionLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(0.8f)
                                .onFocusChanged { onTextFocusChanged(it.isFocused) },
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.feedbackCategoryLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FeedbackIssueCategory.entries.forEach { option ->
                                FilterChip(
                                    selected = feedbackViewModel.category == option,
                                    onClick = { feedbackViewModel.category = option },
                                    label = { Text(categoryLabel(option, strings)) },
                                    modifier = Modifier.height(44.dp),
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = feedbackViewModel.description,
                        onValueChange = { feedbackViewModel.description = it },
                        label = { Text(strings.feedbackDescriptionLabel) },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { onTextFocusChanged(it.isFocused) },
                    )

                    if (feedbackViewModel.errorDetail.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = feedbackViewModel.errorDetail.take(360),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .picoSpatialInteractive(
                                shape = RoundedCornerShape(14.dp),
                                enableScale = false,
                                onClick = {
                                    feedbackViewModel.includeDiagnostics = !feedbackViewModel.includeDiagnostics
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.feedbackIncludeDiagnosticsLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = strings.feedbackIncludeDiagnosticsDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = feedbackViewModel.includeDiagnostics,
                                onCheckedChange = { feedbackViewModel.includeDiagnostics = it },
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        enabled = !feedbackViewModel.isSubmitting,
                        onClick = { feedbackViewModel.dismissDialog() },
                    ) {
                        Text(strings.actionCancel)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            modifier = Modifier.height(48.dp),
                            enabled = canSubmit,
                            onClick = {
                                feedbackViewModel.copyCurrentReport(
                                    activeInputMode = inputModeName,
                                    copiedMessage = strings.feedbackCopiedBanner,
                                )
                            },
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.feedbackCopyReport)
                        }

                        FilledTonalButton(
                            modifier = Modifier.height(48.dp),
                            enabled = canSubmit,
                            onClick = {
                                feedbackViewModel.saveLocally(
                                    activeInputMode = inputModeName,
                                    successPrefix = strings.feedbackSavedBanner,
                                )
                            },
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.feedbackSaveLocal)
                        }

                        Button(
                            modifier = Modifier.height(48.dp),
                            enabled = canSubmit,
                            onClick = {
                                feedbackViewModel.submitToGithub(
                                    activeInputMode = inputModeName,
                                    successMessage = strings.feedbackOpenedGithubBanner,
                                )
                            },
                        ) {
                            if (feedbackViewModel.isSubmitting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(strings.feedbackSubmitGithub)
                        }
                    }
                }
            }
        }
    }
}

fun categoryLabel(category: FeedbackIssueCategory, strings: AppStrings): String = when (category) {
    FeedbackIssueCategory.CRASH_ON_LAUNCH -> strings.feedbackCategoryCrash
    FeedbackIssueCategory.BLACK_SCREEN -> strings.feedbackCategoryBlackScreen
    FeedbackIssueCategory.INPUT_CONTROLLER -> strings.feedbackCategoryInput
    FeedbackIssueCategory.GRAPHICS_AUDIO -> strings.feedbackCategoryGraphicsAudio
    FeedbackIssueCategory.ENTITLEMENT_LOGIN -> strings.feedbackCategoryEntitlement
    FeedbackIssueCategory.PATCH_INSTALL_FAILED -> strings.feedbackCategoryPatchInstall
    FeedbackIssueCategory.OTHER -> strings.feedbackCategoryOther
}
