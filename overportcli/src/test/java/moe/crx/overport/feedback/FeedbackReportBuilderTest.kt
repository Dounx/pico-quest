package moe.crx.overport.feedback

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files

class FeedbackReportBuilderTest {

    @Test
    fun buildsStructuredIssueTitleWithPackageName() {
        val draft = QuestFeedbackDraft(
            appName = "Beat Saber",
            packageName = "com.beatgames.beatsaber",
            category = FeedbackIssueCategory.CRASH_ON_LAUNCH,
        )

        val title = FeedbackReportBuilder.buildIssueTitle(draft)
        assertEquals(
            "[App Compatibility] Beat Saber (com.beatgames.beatsaber) - Crash on Launch",
            title,
        )
    }

    @Test
    fun includesOrOmitsDiagnosticsAccordingToPreference() {
        val base = QuestFeedbackDraft(
            appName = "Superhot VR",
            packageName = "com.superhot.vr",
            appVersion = "1.4.2",
            category = FeedbackIssueCategory.BLACK_SCREEN,
            description = "Screen stays black after splash logo.",
            diagnostics = DeviceDiagnostics(
                picoQuestVersion = "1.2.3",
                platformName = "Android (PICO OS 6)",
                deviceModel = "Pico Space Pro",
                osVersion = "Android 16 (API 36)",
                isPicoSpacePro = true,
                activeInputMode = "Controller",
            ),
            diagnosticLog = "E/OpenXR: xrCreateInstance failed",
        )

        val withDiag = FeedbackReportBuilder.buildMarkdownReport(base.copy(includeDiagnostics = true))
        assertTrue(withDiag.contains("Pico Space Pro"))
        assertTrue(withDiag.contains("xrCreateInstance failed"))

        val withoutDiag = FeedbackReportBuilder.buildMarkdownReport(base.copy(includeDiagnostics = false))
        assertFalse(withoutDiag.contains("Device & Runtime Diagnostics"))
        assertFalse(withoutDiag.contains("xrCreateInstance failed"))
        assertTrue(withoutDiag.contains("Screen stays black after splash logo."))
    }

    @Test
    fun buildsEncodedAndLengthBoundedGithubIssueUrl() {
        val hugeLog = "E/Crash: " + "x".repeat(6000)
        val draft = QuestFeedbackDraft(
            appName = "Sample App",
            packageName = "com.example.sample",
            category = FeedbackIssueCategory.PATCH_INSTALL_FAILED,
            description = "Fails during patching",
            diagnosticLog = hugeLog,
        )

        val url = FeedbackReportBuilder.buildGithubIssueUrl(draft)
        assertTrue(url.startsWith("https://github.com/Dounx/pico-quest/issues/new?"))
        assertTrue(url.contains("labels=app-compatibility%2Cpatch-failed"))
        assertTrue(url.contains("Sample%20App"))
        assertTrue(url.length < 15000)
    }

    @Test
    fun persistsAndLoadsFeedbackHistoryInNewestFirstOrder() {
        val tempDir = Files.createTempDirectory("picoquest-feedback-test").toFile()
        try {
            val store = FeedbackReportStore(tempDir)
            val first = store.saveReport(
                QuestFeedbackDraft(
                    appName = "App One",
                    packageName = "com.demo.one",
                    category = FeedbackIssueCategory.CRASH_ON_LAUNCH,
                    description = "First crash",
                ),
                nowEpochMs = 1_700_000_000_000L,
            )
            val second = store.saveReport(
                QuestFeedbackDraft(
                    appName = "App Two",
                    packageName = "com.demo.two",
                    category = FeedbackIssueCategory.INPUT_CONTROLLER,
                    description = "Grip button unresponsive",
                ),
                nowEpochMs = 1_700_000_060_000L,
            )

            val history = store.loadHistory()
            assertEquals(2, history.size)
            assertEquals(second.id, history[0].id)
            assertEquals(first.id, history[1].id)

            val savedMarkdown = store.readReportMarkdown(second)
            assertNotNull(savedMarkdown)
            assertTrue(savedMarkdown!!.contains("Grip button unresponsive"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
