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
    fun stableChannelSelectsNewestStableAndIgnoresRollingAndPrereleases() {
        val releasesJson = """
            [
              {
                "tag_name": "latest",
                "name": "PicoQuest Latest (1.2.4-main.50)",
                "body": "CI main build",
                "html_url": "https://github.com/Dounx/pico-quest/releases/tag/latest",
                "published_at": "2026-12-13T12:00:00Z",
                "prerelease": true,
                "draft": false,
                "assets": [
                  {
                    "name": "PicoQuest-latest-pico-space-pro.apk",
                    "browser_download_url": "https://example.com/PicoQuest-latest-pico-space-pro.apk",
                    "size": 11000000
                  }
                ]
              },
              {
                "tag_name": "v1.3.0-beta.1",
                "name": "PicoQuest 1.3.0 Beta 1",
                "body": "Beta notes",
                "html_url": "https://github.com/Dounx/pico-quest/releases/tag/v1.3.0-beta.1",
                "published_at": "2026-12-12T10:00:00Z",
                "prerelease": true,
                "draft": false,
                "assets": []
              },
              {
                "tag_name": "v1.2.4",
                "name": "PicoQuest 1.2.4",
                "body": "Stable fixes",
                "html_url": "https://github.com/Dounx/pico-quest/releases/tag/v1.2.4",
                "published_at": "2026-12-11T10:00:00Z",
                "prerelease": false,
                "draft": false,
                "assets": [
                  {
                    "name": "composeApp-release-unsigned.apk",
                    "browser_download_url": "https://example.com/composeApp-release-unsigned.apk",
                    "size": 10000000
                  },
                  {
                    "name": "PicoQuest-v1.2.4-pico-space-pro.apk",
                    "browser_download_url": "https://example.com/PicoQuest-v1.2.4-pico-space-pro.apk",
                    "size": 10485760
                  }
                ]
              }
            ]
        """.trimIndent()

        val client = AppUpdateClient(fetcher = object : UpdateHttpFetcher {
            override fun get(url: String): String = releasesJson
        })

        val stableResult = client.checkForUpdate(currentVersion = "1.2.3", channel = UpdateChannel.STABLE)
        assertTrue(stableResult is UpdateCheckResult.UpdateAvailable)
        val stableUpdate = (stableResult as UpdateCheckResult.UpdateAvailable).update
        assertEquals("1.2.4", stableUpdate.version)
        assertEquals(UpdateChannel.STABLE, stableUpdate.channel)
        assertEquals("PicoQuest-v1.2.4-pico-space-pro.apk", stableUpdate.apkAssetName)
        assertFalse(stableUpdate.isPrerelease)

        val latestResult = client.checkForUpdate(currentVersion = "1.2.3", channel = UpdateChannel.LATEST)
        assertTrue(latestResult is UpdateCheckResult.UpdateAvailable)
        val latestUpdate = (latestResult as UpdateCheckResult.UpdateAvailable).update
        assertEquals("1.2.4-main.50", latestUpdate.version)
        assertEquals("latest", latestUpdate.tagName)
        assertEquals(UpdateChannel.LATEST, latestUpdate.channel)
        assertEquals("PicoQuest-latest-pico-space-pro.apk", latestUpdate.apkAssetName)
        assertTrue(latestUpdate.isPrerelease)

        val alreadyInstalledLatest = client.checkForUpdate(
            currentVersion = "1.2.3",
            channel = UpdateChannel.LATEST,
            installedLatestReleaseId = latestUpdate.releaseId,
        )
        assertTrue(alreadyInstalledLatest is UpdateCheckResult.UpToDate)
    }

    @Test
    fun reportsUpToDateWhenNoNewerStableReleaseExists() {
        val releasesJson = """
            [
              {
                "tag_name": "v1.2.3",
                "name": "PicoQuest 1.2.3",
                "body": "Current release",
                "html_url": "https://github.com/Dounx/pico-quest/releases/tag/v1.2.3",
                "published_at": "2026-12-10T10:00:00Z",
                "prerelease": false,
                "draft": false,
                "assets": []
              }
            ]
        """.trimIndent()

        val client = AppUpdateClient(fetcher = object : UpdateHttpFetcher {
            override fun get(url: String): String = releasesJson
        })

        val result = client.checkForUpdate(currentVersion = "1.2.3", channel = UpdateChannel.STABLE)
        assertTrue(result is UpdateCheckResult.UpToDate)
        assertEquals("1.2.3", (result as UpdateCheckResult.UpToDate).currentVersion)
    }

    @Test
    fun downloadsUpdateApkAndPersistsChannelPreferences(@TempDir tempDir: File) {
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                destination.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
                onBytesRead(4L, 4L)
            }
        }
        val client = AppUpdateClient(downloader = fakeDownloader)
        val update = AppUpdateInfo(
            version = "1.2.4-main.50",
            tagName = "latest",
            releaseId = "latest@2026-12-13T12:00:00Z",
            channel = UpdateChannel.LATEST,
            releaseName = "PicoQuest Latest (1.2.4-main.50)",
            changelog = "Main CI build",
            releaseUrl = "https://github.com/Dounx/pico-quest/releases/tag/latest",
            apkAssetName = "PicoQuest-latest-pico-space-pro.apk",
            apkDownloadUrl = "https://example.com/PicoQuest-latest-pico-space-pro.apk",
            apkSizeBytes = 4L,
            publishedAt = "2026-12-13T12:00:00Z",
            isPrerelease = true,
        )

        val updatesDir = tempDir.resolve("updates").apply { mkdirs() }
        val staleApk = File(updatesDir, "PicoQuest-old.apk").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val stalePart = File(updatesDir, "PicoQuest-broken.apk.part").apply { writeBytes(byteArrayOf(4, 5)) }

        var lastDownloaded = 0L
        val downloaded = client.downloadUpdateApk(update, updatesDir) { dl, _ ->
            lastDownloaded = dl
        }
        assertTrue(downloaded.isFile)
        assertFalse(staleApk.exists())
        assertFalse(stalePart.exists())
        assertEquals("PicoQuest-latest-pico-space-pro.apk", downloaded.name)
        assertEquals(4L, lastDownloaded)

        val store = UpdatePreferencesStore(tempDir)
        val expected = UpdatePreferences(
            autoCheckOnStartup = false,
            channel = UpdateChannel.LATEST,
            skippedVersion = "latest@2026-12-13T12:00:00Z",
            installedLatestReleaseId = "latest@2026-12-13T11:00:00Z",
        )
        store.save(expected)
        assertEquals(expected, store.load())
    }
}
