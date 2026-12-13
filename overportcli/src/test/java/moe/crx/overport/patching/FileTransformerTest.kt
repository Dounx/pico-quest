package moe.crx.overport.patching

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class FileTransformerTest {

    @Test
    fun replaceHexSupportsWildcardsAndPreservesUnmatchedBytes(@TempDir tempDir: File) {
        val file = File(tempDir, "sample.so")
        file.writeBytes(
            byteArrayOf(
                0x00, 0x11, 0x22, 0x33, 0x44, 0x55,
                0x11, 0xAA.toByte(), 0x33, 0x44, 0xFF.toByte(),
            )
        )

        FileTransformer(file).replaceHex("11 ?? 33 44", "99 ?? 77 66")

        assertArrayEquals(
            byteArrayOf(
                0x00, 0x11, 0x22, 0x33, 0x44, 0x55,
                0x99.toByte(), 0xAA.toByte(), 0x77, 0x66, 0xFF.toByte(),
            ),
            file.readBytes(),
        )
    }

    @Test
    fun replaceHexLeavesFileUntouchedWhenPatternNotFound(@TempDir tempDir: File) {
        val file = File(tempDir, "nomatch.so")
        val original = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        file.writeBytes(original)

        FileTransformer(file).replaceHex("DE AD BE EF", "00 00 00 00")

        assertArrayEquals(original, file.readBytes())
    }

    @Test
    fun replaceSkipsWritingUntouchedFilesAndRewritesMatchedFiles(@TempDir tempDir: File) {
        val untouched = File(tempDir, "untouched.smali").apply {
            writeText(".class Lfoo/Bar;\nreturn-void\n")
            setLastModified(1_600_000_000_000L)
        }
        val initialMtime = untouched.lastModified()

        FileTransformer(untouched).replace("setDecorFitsSystemWindows", "")
        assertEquals(initialMtime, untouched.lastModified())

        val matched = File(tempDir, "matched.smali").apply {
            writeText("invoke-virtual {v0, v1}, Landroid/view/Window;->setDecorFitsSystemWindows(Z)V\nreturn-void")
        }
        FileTransformer(matched).replace(
            "invoke-virtual \\{(\\w+), (\\w+)\\}, Landroid/view/Window;->setDecorFitsSystemWindows\\(Z\\)V",
            "",
        )
        assertEquals("\nreturn-void", matched.readText())
    }
}
