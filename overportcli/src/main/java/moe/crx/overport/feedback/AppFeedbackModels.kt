package moe.crx.overport.feedback

import kotlinx.serialization.Serializable

@Serializable
enum class FeedbackIssueCategory(
    val englishTitle: String,
    val githubLabel: String,
) {
    CRASH_ON_LAUNCH("Crash on Launch", "crash"),
    BLACK_SCREEN("Black Screen / Stuck Loading", "black-screen"),
    INPUT_CONTROLLER("Controller / Hand Input Issue", "input"),
    GRAPHICS_AUDIO("Graphics / Audio Glitch", "rendering"),
    ENTITLEMENT_LOGIN("Meta Entitlement / Login Blocked", "entitlement"),
    PATCH_INSTALL_FAILED("Patch or Install Failed", "patch-failed"),
    OTHER("Other Compatibility Issue", "compatibility"),
}

@Serializable
data class DeviceDiagnostics(
    val picoQuestVersion: String = "",
    val platformName: String = "",
    val deviceModel: String = "",
    val osVersion: String = "",
    val isPicoSpacePro: Boolean = false,
    val activeInputMode: String = "",
)

data class QuestFeedbackDraft(
    val appName: String = "",
    val packageName: String = "",
    val appVersion: String = "",
    val category: FeedbackIssueCategory = FeedbackIssueCategory.CRASH_ON_LAUNCH,
    val description: String = "",
    val errorDetail: String = "",
    val includeDiagnostics: Boolean = true,
    val diagnostics: DeviceDiagnostics = DeviceDiagnostics(),
    val diagnosticLog: String = "",
)

@Serializable
data class SavedFeedbackReport(
    val id: String,
    val createdAtEpochMs: Long,
    val appName: String,
    val packageName: String,
    val appVersion: String,
    val category: FeedbackIssueCategory,
    val title: String,
    val markdownFilePath: String,
    val githubIssueUrl: String,
)
