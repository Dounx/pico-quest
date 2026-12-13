package moe.crx.overport.versions

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class VersionManagerTest {

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                if (!name.endsWith("/")) {
                    zip.write(bytes)
                }
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun comparatorSatisfiesTimSortContractAndOrdersDescending() {
        val versions = listOf(
            "1.9.9", "2.0.0", "1.10.0", "1.9.9", "2.0.0-beta.1", "2.0.0-alpha.1",
            "0.9.5", "1.0.0", "1.0.0", "1.2.3", "1.2.10", "2.1.0",
            "1.3.0", "1.3.0-rc.1", "1.2.4", "1.9.10", "0.10.0", "2.0.1",
            "1.9.9", "2.0.0", "1.10.1", "1.10.0", "1.0.1", "0.9.9",
            "3.0.0", "2.9.9", "2.10.0", "2.10.0", "1.1.0", "1.1.1",
            "1.2.0", "1.2.1", "1.2.2", "1.2.3", "1.2.4", "1.2.5",
        ).map { OverportRelease(version = it) }

        val sorted = versions.sortedWith(VersionManager.RELEASE_DESCENDING_COMPARATOR)
        assertEquals("3.0.0", sorted.first().version)
        assertEquals("0.9.5", sorted.last().version)
        val idx200 = sorted.indexOfFirst { it.version == "2.0.0" }
        val idx199 = sorted.indexOfFirst { it.version == "1.9.9" }
        assertTrue(idx200 < idx199)
        assertEquals(0, VersionManager.RELEASE_DESCENDING_COMPARATOR.compare(
            OverportRelease("2.0.0"),
            OverportRelease("2.0.0"),
        ))
    }

    @Test
    fun incompatibilityCheckComparesVersionsProperly() {
        assertTrue(VersionManager.isIncompatible(OverportRelease("1.0.0", appRequired = "2.0.0")))
        assertFalse(VersionManager.isIncompatible(OverportRelease("1.0.0", appRequired = "1.2.9")))
        assertFalse(VersionManager.isIncompatible(OverportRelease("1.0.0", appRequired = VersionManager.VERSION)))
    }

    @Test
    fun extractZipSafelyCreatesNestedDirectoriesAndBlocksZipSlip(@TempDir tempDir: File) {
        val validZip = buildZip(
            mapOf("nested/dir/liboverport.so" to "binary-content".toByteArray()),
        )
        val validTarget = File(tempDir, "valid")
        VersionManager.extractZipSafely(validZip, validTarget)
        assertEquals("binary-content", File(validTarget, "nested/dir/liboverport.so").readText())

        val evilZip = buildZip(
            mapOf("../escaped.txt" to "bad".toByteArray()),
        )
        val evilTarget = File(tempDir, "evil")
        assertThrows(SecurityException::class.java) {
            VersionManager.extractZipSafely(evilZip, evilTarget)
        }
        assertFalse(File(tempDir, "escaped.txt").exists())
    }

    @Test
    fun checkoutCleansUpOnMaliciousOrCorruptArchive(@TempDir tempDir: File) {
        val indexJson = """
            {"releases":[{"version":"2.0.0","download_url":"https://example.invalid/bad.zip"}]}
        """.trimIndent().toByteArray()
        val evilZip = buildZip(mapOf("../../pwn.txt" to "x".toByteArray()))

        val manager = VersionManager(tempDir) { url, _ ->
            if (url.endsWith("index")) indexJson else evilZip
        }

        assertNull(manager.checkout("2.0.0"))
        assertFalse(tempDir.resolve("libraries/2.0.0").exists())
        val stagingLeftovers = tempDir.resolve("libraries").listFiles()?.filter { it.name.startsWith(".staging-") }.orEmpty()
        assertTrue(stagingLeftovers.isEmpty())
    }

    @Test
    fun concurrentCheckoutsAcrossInstancesSynchronizeAndExtractAtomically(@TempDir tempDir: File) {
        val indexJson = """
            {"releases":[{"version":"2.1.0","download_url":"https://example.invalid/good.zip"}]}
        """.trimIndent().toByteArray()
        val goodZip = buildZip(mapOf("arm64-v8a/liboverport.so" to "ok-binary".toByteArray()))
        val archiveDownloads = AtomicInteger(0)
        val startGate = CountDownLatch(1)

        val executor = Executors.newFixedThreadPool(2)
        try {
            val futures = (1..2).map {
                executor.submit<String?> {
                    val manager = VersionManager(tempDir) { url, _ ->
                        if (url.endsWith("index")) {
                            indexJson
                        } else {
                            archiveDownloads.incrementAndGet()
                            Thread.sleep(50)
                            goodZip
                        }
                    }
                    startGate.await(5, TimeUnit.SECONDS)
                    manager.checkout("2.1.0")
                }
            }
            startGate.countDown()
            val results = futures.map { it.get(10, TimeUnit.SECONDS) }
            assertEquals(listOf("2.1.0", "2.1.0"), results)
            assertEquals(1, archiveDownloads.get())
            assertEquals("ok-binary", tempDir.resolve("libraries/2.1.0/arm64-v8a/liboverport.so").readText())
            val stagingLeftovers = tempDir.resolve("libraries").listFiles()?.filter { it.name.startsWith(".staging-") }.orEmpty()
            assertTrue(stagingLeftovers.isEmpty())
        } finally {
            executor.shutdownNow()
        }
    }
}
