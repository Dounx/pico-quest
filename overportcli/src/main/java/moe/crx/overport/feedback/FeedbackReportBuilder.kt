package moe.crx.overport.feedback

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object FeedbackReportBuilder {
    const val DEFAULT_REPO_OWNER = "Dounx"
    const val DEFAULT_REPO_NAME = "pico-quest"
    private const val MAX_GITHUB_BODY_CHARS = 3600

    fun buildIssueTitle(draft: QuestFeedbackDraft): String {
        val cleanName = draft.appName.trim().ifBlank {
            draft.packageName.trim().ifBlank { "Unknown Quest App" }
        }
        val cleanPkg = draft.packageName.trim()
        val target = if (cleanPkg.isNotBlank() && !cleanName.equals(cleanPkg, ignoreCase = true)) {
            "$cleanName ($cleanPkg)"
        } else {
            cleanName
        }
        return "[App Compatibility] $target - ${draft.category.englishTitle}"
    }

    fun buildMarkdownReport(
        draft: QuestFeedbackDraft,
        maxLength: Int? = null,
    ): String {
        val cleanName = draft.appName.trim().ifBlank { "Unknown" }
        val cleanPkg = draft.packageName.trim().ifBlank { "Unknown" }
        val cleanVersion = draft.appVersion.trim().ifBlank { "Unknown" }
        val cleanDescription = draft.description.trim().ifBlank { "(No additional description provided)" }

        val fullReport = buildString {
            appendLine("## Quest App Compatibility Report")
            appendLine()
            appendLine("### Target Application")
            appendLine("- **App Name**: $cleanName")
            appendLine("- **Package Name**: `$cleanPkg`")
            appendLine("- **App Version**: `$cleanVersion`")
            appendLine("- **Issue Category**: ${draft.category.englishTitle}")
            appendLine()
            appendLine("### Issue Description")
            appendLine(cleanDescription)

            if (draft.errorDetail.isNotBlank()) {
                appendLine()
                appendLine("### Error Summary")
                appendLine("```text")
                appendLine(draft.errorDetail.trim().take(1500))
                appendLine("```")
            }

            if (draft.includeDiagnostics) {
                val diag = draft.diagnostics
                appendLine()
                appendLine("### Device & Runtime Diagnostics")
                appendLine("- **PicoQuest Version**: `${diag.picoQuestVersion.ifBlank { "Unknown" }}`")
                appendLine("- **Platform**: ${diag.platformName.ifBlank { "Unknown" }}")
                appendLine("- **Device Model**: ${diag.deviceModel.ifBlank { "Unknown" }}")
                appendLine("- **OS Version**: ${diag.osVersion.ifBlank { "Unknown" }}")
                appendLine("- **Pico Space Pro Detected**: ${if (diag.isPicoSpacePro) "Yes" else "No"}")
                if (diag.activeInputMode.isNotBlank()) {
                    appendLine("- **Active Input Mode**: ${diag.activeInputMode}")
                }

                if (draft.diagnosticLog.isNotBlank()) {
                    appendLine()
                    appendLine("### Recent Diagnostic Log")
                    appendLine("```text")
                    appendLine(draft.diagnosticLog.trim().take(2000))
                    appendLine("```")
                }
            }
        }.trim()

        if (maxLength == null || fullReport.length <= maxLength) {
            return fullReport
        }

        val suffix = "\n\n... (truncated for URL limit; full report saved locally in PicoQuest)"
        val allowed = (maxLength - suffix.length).coerceAtLeast(120)
        return fullReport.take(allowed).trimEnd() + suffix
    }

    fun buildGithubIssueUrl(
        draft: QuestFeedbackDraft,
        repoOwner: String = DEFAULT_REPO_OWNER,
        repoName: String = DEFAULT_REPO_NAME,
    ): String {
        val title = buildIssueTitle(draft)
        val body = buildMarkdownReport(draft, maxLength = MAX_GITHUB_BODY_CHARS)
        val labels = listOf("app-compatibility", draft.category.githubLabel)
            .distinct()
            .joinToString(",")
        return "https://github.com/$repoOwner/$repoName/issues/new" +
            "?title=${encodeQueryComponent(title)}" +
            "&labels=${encodeQueryComponent(labels)}" +
            "&body=${encodeQueryComponent(body)}"
    }

    private fun encodeQueryComponent(value: String): String {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
    }
}
