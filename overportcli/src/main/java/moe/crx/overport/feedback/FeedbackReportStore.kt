package moe.crx.overport.feedback

import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class FeedbackReportStore(private val dataDirectory: File) {
    companion object {
        private const val REPORTS_DIR = "feedback_reports"
        private const val HISTORY_FILE = "feedback_history.json"
        private const val MAX_HISTORY_ENTRIES = 50
        private val fileTimestampFormat: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC)
        private val json = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
        }
    }

    private val reportsDir: File
        get() = File(dataDirectory, REPORTS_DIR)

    private val historyFile: File
        get() = File(reportsDir, HISTORY_FILE)

    fun saveReport(
        draft: QuestFeedbackDraft,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): SavedFeedbackReport {
        reportsDir.mkdirs()
        val timestamp = fileTimestampFormat.format(Instant.ofEpochMilli(nowEpochMs))
        val slugSource = draft.packageName.ifBlank { draft.appName }.ifBlank { "quest-app" }
        val sanitizedSlug = slugSource
            .lowercase()
            .replace(Regex("[^a-z0-9._-]+"), "-")
            .trim('-')
            .take(48)
            .ifBlank { "quest-app" }
        val reportId = "${timestamp}_${sanitizedSlug}_${nowEpochMs % 1000}"
        val markdownFile = File(reportsDir, "$reportId.md")
        val markdownContent = FeedbackReportBuilder.buildMarkdownReport(draft)
        markdownFile.writeText(markdownContent)

        val record = SavedFeedbackReport(
            id = reportId,
            createdAtEpochMs = nowEpochMs,
            appName = draft.appName.trim().ifBlank { draft.packageName.trim().ifBlank { "Unknown Quest App" } },
            packageName = draft.packageName.trim(),
            appVersion = draft.appVersion.trim(),
            category = draft.category,
            title = FeedbackReportBuilder.buildIssueTitle(draft),
            markdownFilePath = markdownFile.absolutePath,
            githubIssueUrl = FeedbackReportBuilder.buildGithubIssueUrl(draft),
        )

        val updated = (listOf(record) + loadHistory()).take(MAX_HISTORY_ENTRIES)
        runCatching {
            historyFile.writeText(json.encodeToString(updated))
        }
        return record
    }

    fun loadHistory(): List<SavedFeedbackReport> {
        if (!historyFile.isFile) {
            return emptyList()
        }
        return runCatching {
            json.decodeFromString<List<SavedFeedbackReport>>(historyFile.readText())
        }.getOrDefault(emptyList())
    }

    fun readReportMarkdown(report: SavedFeedbackReport): String? {
        val file = File(report.markdownFilePath)
        if (!file.isFile) {
            return null
        }
        return runCatching { file.readText() }.getOrNull()
    }
}
