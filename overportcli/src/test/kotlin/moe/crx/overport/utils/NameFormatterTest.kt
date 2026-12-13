package moe.crx.overport.utils

import moe.crx.overport.patching.PatcherContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class NameFormatterTest {

    @Test
    fun `formats standard apk filename`(@TempDir tempDir: File) {
        val context = PatcherContext("1.0.0", tempDir, "BeatSaber.apk", NameFormatter.DEFAULT_FORMAT)
        assertEquals("BeatSaber.output.apk", NameFormatter.format(NameFormatter.DEFAULT_FORMAT, context))
    }

    @Test
    fun `defaults extension to apk for extensionless SAF document ids`(@TempDir tempDir: File) {
        val context = PatcherContext("1.0.0", tempDir, "1000012345", NameFormatter.DEFAULT_FORMAT)
        assertEquals("1000012345.output.apk", NameFormatter.format(NameFormatter.DEFAULT_FORMAT, context))
        assertEquals("1000012345.apk", NameFormatter.format("{filenameext}", context))
    }

    @Test
    fun `strips directory separators and preserves multi-dot base names`(@TempDir tempDir: File) {
        val context = PatcherContext("1.0.0", tempDir, "Download/com.game.v2.apk", NameFormatter.DEFAULT_FORMAT)
        assertEquals("com.game.v2.output.apk", NameFormatter.format(NameFormatter.DEFAULT_FORMAT, context))
    }

    @Test
    fun `handles trailing dot without empty extension`(@TempDir tempDir: File) {
        val context = PatcherContext("1.0.0", tempDir, "game.", NameFormatter.DEFAULT_FORMAT)
        assertEquals("game.output.apk", NameFormatter.format(NameFormatter.DEFAULT_FORMAT, context))
    }
}
