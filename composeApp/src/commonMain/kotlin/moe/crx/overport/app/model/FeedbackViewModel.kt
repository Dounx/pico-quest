package moe.crx.overport.app.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.crx.overport.app.PlatformAppBridge
import moe.crx.overport.feedback.FeedbackIssueCategory
import moe.crx.overport.feedback.FeedbackReportBuilder
import moe.crx.overport.feedback.FeedbackReportStore
import moe.crx.overport.feedback.QuestFeedbackDraft
import moe.crx.overport.feedback.SavedFeedbackReport
import java.io.File

class FeedbackViewModel(
    dataDirectory: File,
    private val platformBridge: PlatformAppBridge,
) : ViewModel() {
    private val store = FeedbackReportStore(dataDirectory)

    var showFeedbackDialog by mutableStateOf(false)
        private set

    var appName by mutableStateOf("")
    var packageName by mutableStateOf("")
    var appVersion by mutableStateOf("")
    var category by mutableStateOf(FeedbackIssueCategory.CRASH_ON_LAUNCH)
    var description by mutableStateOf("")
    var errorDetail by mutableStateOf("")
    var includeDiagnostics by mutableStateOf(true)

    var isSubmitting by mutableStateOf(false)
        private set

    var recentReports by mutableStateOf<List<SavedFeedbackReport>>(emptyList())
        private set

    var statusBanner by mutableStateOf<String?>(null)
        private set

    init {
        refreshHistory()
    }

    fun clearStatusBanner() {
        statusBanner = null
    }

    fun openGeneralFeedback() {
        appName = ""
        packageName = ""
        appVersion = ""
        category = FeedbackIssueCategory.CRASH_ON_LAUNCH
        description = ""
        errorDetail = ""
        includeDiagnostics = true
        showFeedbackDialog = true
    }

    fun openFeedbackForApp(
        appName: String,
        packageName: String,
        appVersion: String = "",
        defaultCategory: FeedbackIssueCategory = FeedbackIssueCategory.CRASH_ON_LAUNCH,
        errorDetail: String = "",
    ) {
        this.appName = appName
        this.packageName = packageName
        this.appVersion = appVersion
        this.category = defaultCategory
        this.description = ""
        this.errorDetail = errorDetail
        this.includeDiagnostics = true
        this.showFeedbackDialog = true
    }

    fun dismissDialog() {
        if (!isSubmitting) {
            showFeedbackDialog = false
        }
    }

    fun submitToGithub(activeInputMode: String, successMessage: String) {
        if (isSubmitting) {
            return
        }
        viewModelScope.launch {
            isSubmitting = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val draft = buildCurrentDraft(activeInputMode)
                    store.saveReport(draft)
                }
            }
            result.onSuccess { saved ->
                recentReports = store.loadHistory()
                platformBridge.openExternalUrl(saved.githubIssueUrl)
                statusBanner = successMessage
                showFeedbackDialog = false
            }.onFailure { error ->
                statusBanner = error.message ?: "Failed to save feedback report."
            }
            isSubmitting = false
        }
    }

    fun saveLocally(activeInputMode: String, successPrefix: String) {
        if (isSubmitting) {
            return
        }
        viewModelScope.launch {
            isSubmitting = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val draft = buildCurrentDraft(activeInputMode)
                    store.saveReport(draft)
                }
            }
            result.onSuccess { saved ->
                recentReports = store.loadHistory()
                statusBanner = "$successPrefix: ${File(saved.markdownFilePath).name}"
                showFeedbackDialog = false
            }.onFailure { error ->
                statusBanner = error.message ?: "Failed to save feedback report."
            }
            isSubmitting = false
        }
    }

    fun copyCurrentReport(activeInputMode: String, copiedMessage: String) {
        if (isSubmitting) {
            return
        }
        viewModelScope.launch {
            isSubmitting = true
            val markdown = withContext(Dispatchers.IO) {
                FeedbackReportBuilder.buildMarkdownReport(buildCurrentDraft(activeInputMode))
            }
            val copied = platformBridge.copyToClipboard("PicoQuest Feedback Report", markdown)
            statusBanner = if (copied) copiedMessage else "Unable to access clipboard."
            isSubmitting = false
        }
    }

    fun copySavedReport(report: SavedFeedbackReport, copiedMessage: String) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                store.readReportMarkdown(report) ?: report.title
            }
            val copied = platformBridge.copyToClipboard(report.title, content)
            statusBanner = if (copied) copiedMessage else "Unable to access clipboard."
        }
    }

    fun openSavedReportGithub(report: SavedFeedbackReport) {
        platformBridge.openExternalUrl(report.githubIssueUrl)
    }

    private fun refreshHistory() {
        viewModelScope.launch {
            recentReports = withContext(Dispatchers.IO) {
                store.loadHistory()
            }
        }
    }

    private fun buildCurrentDraft(activeInputMode: String): QuestFeedbackDraft {
        val diagnostics = platformBridge.collectDeviceDiagnostics(activeInputMode)
        val logExcerpt = if (includeDiagnostics) {
            platformBridge.collectRecentLogExcerpt(packageName)
        } else {
            ""
        }
        return QuestFeedbackDraft(
            appName = appName.trim(),
            packageName = packageName.trim(),
            appVersion = appVersion.trim(),
            category = category,
            description = description.trim(),
            errorDetail = errorDetail.trim(),
            includeDiagnostics = includeDiagnostics,
            diagnostics = diagnostics,
            diagnosticLog = logExcerpt,
        )
    }
}
