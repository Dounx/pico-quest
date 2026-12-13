package moe.crx.overport.update

import kotlinx.serialization.json.Json
import moe.crx.overport.meta.DefaultMetaBinaryDownloader
import moe.crx.overport.meta.MetaBinaryDownloader
import moe.crx.overport.versions.VersionManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.StandardCharsets

interface UpdateHttpFetcher {
    fun get(url: String): String
}

class DefaultUpdateHttpFetcher(
    private val connectTimeoutMs: Int = 10000,
    private val readTimeoutMs: Int = 15000,
) : UpdateHttpFetcher {
    override fun get(url: String): String {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = connectTimeoutMs
        connection.readTimeout = readTimeoutMs
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "PicoQuest/${VersionManager.VERSION}")
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readBytes().toString(StandardCharsets.UTF_8) } ?: ""
            if (status !in 200..299) {
                throw IllegalStateException("Update server returned HTTP $status.")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }
}

class UpdatePreferencesStore(private val dataDirectory: File) {
    companion object {
        private const val FILE_NAME = "update_preferences.json"
        private val json = Json { ignoreUnknownKeys = true }
    }

    private val file: File
        get() = File(dataDirectory, FILE_NAME)

    fun load(): UpdatePreferences {
        if (!file.isFile) {
            return UpdatePreferences()
        }
        return runCatching {
            json.decodeFromString<UpdatePreferences>(file.readText())
        }.getOrDefault(UpdatePreferences())
    }

    fun save(preferences: UpdatePreferences) {
        runCatching {
            dataDirectory.mkdirs()
            file.writeText(json.encodeToString(preferences))
        }
    }
}

class AppUpdateClient(
    private val releasesApiUrl: String = DEFAULT_RELEASES_API_URL,
    private val fetcher: UpdateHttpFetcher = DefaultUpdateHttpFetcher(),
    private val downloader: MetaBinaryDownloader = DefaultMetaBinaryDownloader(),
) {
    companion object {
        const val DEFAULT_RELEASES_API_URL = "https://api.github.com/repos/Dounx/pico-quest/releases"
        private val json = Json { ignoreUnknownKeys = true }
    }

    fun checkForUpdate(
        currentVersion: String = VersionManager.VERSION,
        includePrereleases: Boolean = false,
    ): UpdateCheckResult {
        val raw = fetcher.get(releasesApiUrl)
        val releases = json.decodeFromString<List<GithubReleaseInfo>>(raw)
            .filter { !it.draft }
            .filter { includePrereleases || !it.prerelease }

        val candidates = releases.mapNotNull { release ->
            val version = SemanticVersionComparator.normalize(release.tagName.ifBlank { release.name })
            if (version.isBlank()) {
                null
            } else {
                version to release
            }
        }

        val latest = candidates.maxWithOrNull { left, right ->
            SemanticVersionComparator.compare(left.first, right.first)
        } ?: return UpdateCheckResult.UpToDate(currentVersion)

        if (!SemanticVersionComparator.isNewer(latest.first, currentVersion)) {
            return UpdateCheckResult.UpToDate(currentVersion)
        }

        val release = latest.second
        val apkAsset = selectApkAsset(release.assets)
        val updateInfo = AppUpdateInfo(
            version = latest.first,
            releaseName = release.name.ifBlank { "v${latest.first}" },
            changelog = release.body.trim(),
            releaseUrl = release.htmlUrl,
            apkAssetName = apkAsset?.name,
            apkDownloadUrl = apkAsset?.browserDownloadUrl,
            apkSizeBytes = apkAsset?.size ?: 0L,
            publishedAt = release.publishedAt,
            isPrerelease = release.prerelease,
        )
        return UpdateCheckResult.UpdateAvailable(updateInfo)
    }

    fun downloadUpdateApk(
        update: AppUpdateInfo,
        updatesDirectory: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File {
        val downloadUrl = update.apkDownloadUrl?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Release ${update.version} does not include an APK asset.")
        updatesDirectory.mkdirs()
        val fileName = update.apkAssetName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
            ?: "PicoQuest-${update.version}.apk"
        val destination = File(updatesDirectory, fileName)
        downloader.downloadFile(downloadUrl, destination) { downloaded, total ->
            val effectiveTotal = if (total > 0L) total else update.apkSizeBytes
            onProgress(downloaded, effectiveTotal)
        }
        return destination
    }

    private fun selectApkAsset(assets: List<GithubReleaseAsset>): GithubReleaseAsset? {
        val apks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        }
        return apks.firstOrNull {
            it.name.contains("release", ignoreCase = true) && !it.name.contains("unsigned", ignoreCase = true)
        } ?: apks.firstOrNull {
            it.name.contains("picoquest", ignoreCase = true)
        } ?: apks.firstOrNull()
    }
}
