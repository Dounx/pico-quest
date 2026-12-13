package moe.crx.overport.patching

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class PatcherContextTest {

    @Test
    fun distinctNamespacesIsolateWorkingPaths(@TempDir tempDir: File) {
        val ctxA = PatcherContext("latest", tempDir, "a.apk", "", namespace = "quest_app_a")
        val ctxB = PatcherContext("latest", tempDir, "b.apk", "", namespace = "quest_app_b")

        assertNotEquals(ctxA.workingDir, ctxB.workingDir)
        assertNotEquals(ctxA.inputApk, ctxB.inputApk)
        assertNotEquals(ctxA.outputApk, ctxB.outputApk)

        ctxA.workingDir.mkdirs()
        File(ctxA.workingDir, "marker.txt").writeText("A")
        ctxB.workingDir.mkdirs()
        File(ctxB.workingDir, "marker.txt").writeText("B")

        ctxA.cleanup()

        assertFalse(ctxA.workingDir.exists())
        assertTrue(ctxB.workingDir.exists())
        assertEquals("B", File(ctxB.workingDir, "marker.txt").readText())
    }
}
