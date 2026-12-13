package moe.crx.overport.update

import moe.crx.overport.meta.MetaBinaryDownloader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AppUpdateClientTest {
    @Test
    fun comparesSemanticVersionsAccurately() {
        assertTrue(SemanticVersionComparator.isNewer("v1.2.4", "1.2.3"))
        assertTrue(SemanticVersionComparator.isNewer("1.2.10", "1.2.3"))
        assertTrue(SemanticVersionComparator.isNewer("2.0.0", "1.9.9"))
        assertTrue(SemanticVersionComparator.isNewer("1.3.0", "1.3.0-beta.1"))
        assertFalse(SemanticVersionComparator.isNewer("v1.2.3", "1.2.3"))
        assertFalse(SemanticVersionComparator.isNewer("1.2.2", "1.2.3"))
        assertFalse(SemanticVersionComparator.isNewer("1.2.3-beta.1", "1.2.3"))
    }

    @Test
    fun filtersDraftsAndPrereleasesAndSelectsBestApkAsset() {
        val releasesJson = """
            [
              {
                "tag_name": "v2.0.0",
                "name": "Draft Release",
                "draft": true,
                "prerelease": false,
                "html_url": "https://github.com/Dounx/pico-quest/releases/tag/v2.0.0",
                "assets": []
              },
              {
                "tag_name": "v1.4.0-beta.1",
                "name": "PicoQuest 1.4.0 Beta",
                "draft": false,
                "prerelease": true,
                "body": "Beta changes",
                "html_url": "https://github.com/Dounx/pico-quest/releases/tag/v1.4.0-beta.1",
                "assets": [
                  {"name": "PicoQuest-1.4.0-beta.1-release.apk", "browser_download_url": "https://cdn.example/beta.apk", "size": 5000}
                ]
              },
              {
                "tag_name": "v1.3.0",
                "name": "PicoQuest 1.3.0",
                "draft": false,
                "prerelease": false,
                "body": "Stable update notes",
                "html_url": "https://github.com/Dounx/pico-quest/releases/tag/v1.3.0",
                "assets": [
                  {"name": "PicoQuest-debug.apk", "browser_download_url": "https://cdn.example/debug.apk", "size": 4000},
                  {"name": "PicoQuest-1.3.0-release.apk", "browser_download_url": "https://cdn.example/release.apk", "size": 6000}
                ]
              }
            ]
        """.trimIndent()

        val client = AppUpdateClient(fetcher = object : UpdateHttpFetcher {
            override fun get(url: String): String = releasesJson
        })

        val stableResult = client.checkForUpdate(currentVersion = "1.2.3", includePrereleases = false)
        assertTrue(stableResult is UpdateCheckResult.UpdateAvailable)
        val stable = (stableResult as UpdateCheckResult.UpdateAvailable).update
        assertEquals("1.3.0", stable.version)
        assertEquals("https://cdn.example/release.apk", stable.apkDownloadUrl)
        assertEquals(6000L, stable.apkSizeBytes)

        val betaResult = client.checkForUpdate(currentVersion = "1.2.3", includePrereleases = true)
        assertTrue(betaResult is UpdateCheckResult.UpdateAvailable)
        assertEquals("1.4.0-beta.1", (betaResult as UpdateCheckResult.UpdateAvailable).update.version)

        val upToDate = client.checkForUpdate(currentVersion = "1.3.0", includePrereleases = false)
        assertTrue(upToDate is UpdateCheckResult.UpToDate)
    }

    @Test
    fun downloadsApkAndPersistsPreferences(@TempDir tempDir: File) {
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(5, 6, 7, 8))
                onBytesRead(4L, 4L)
            }
        }

        val client = AppUpdateClient(
            fetcher = object : UpdateHttpFetcher {
                override fun get(url: String): String = "[]"
            },
            downloader = fakeDownloader,
        )

        val info = AppUpdateInfo(
            version = "1.3.0",
            releaseName = "PicoQuest 1.3.0",
            changelog = "Notes",
            releaseUrl = "https://github.com/Dounx/pico-quest/releases/tag/v1.3.0",
            apkAssetName = "PicoQuest-1.3.0-release.apk",
            apkDownloadUrl = "https://cdn.example/release.apk",
            apkSizeBytes = 4L,
            publishedAt = "2026-12-13T00:00:00Z",
            isPrerelease = false,
        )

        var lastDownloaded = 0L
        val downloaded = client.downloadUpdateApk(info, tempDir) { bytes, _ ->
            lastDownloaded = bytes
        }
        assertTrue(downloaded.isFile)
        assertEquals("PicoQuest-1.3.0-release.apk", downloaded.name)
        assertEquals(4L, lastDownloaded)

        val store = UpdatePreferencesStore(tempDir)
        val saved = UpdatePreferences(autoCheckOnStartup = false, includePrereleases = true, skippedVersion = "1.3.0")
        store.save(saved)
        assertEquals(saved, store.load())
    }
}
