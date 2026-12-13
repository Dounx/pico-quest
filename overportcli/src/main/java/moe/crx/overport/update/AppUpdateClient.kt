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
        private val ROLLING_TAGS = setOf("latest", "nightly", "main", "master", "canary")
        private val SEMVER_REGEX = Regex("""^\d+(\.\d+)*(-[0-9A-Za-z.-]+)?$""")
        private val EMBEDDED_VERSION_REGEX = Regex("""(\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?)""")
        private val json = Json { ignoreUnknownKeys = true }
    }

    fun checkForUpdate(
        currentVersion: String = VersionManager.VERSION,
        channel: UpdateChannel = UpdateChannel.STABLE,
        installedLatestReleaseId: String = "",
    ): UpdateCheckResult {
        val raw = fetcher.get(releasesApiUrl)
        val releases = json.decodeFromString<List<GithubReleaseInfo>>(raw)
            .filter { !it.draft }

        return when (channel) {
            UpdateChannel.STABLE -> checkStableChannel(releases, currentVersion)
            UpdateChannel.LATEST -> checkLatestChannel(releases, currentVersion, installedLatestReleaseId)
        }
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
        updatesDirectory.listFiles()?.forEach { existing ->
            if (existing.isFile &&
                existing.name != fileName &&
                (existing.name.endsWith(".apk", ignoreCase = true) ||
                    existing.name.endsWith(".part", ignoreCase = true))
            ) {
                existing.delete()
            }
        }
        downloader.downloadFile(downloadUrl, destination) { downloaded, total ->
            val effectiveTotal = if (total > 0L) total else update.apkSizeBytes
            onProgress(downloaded, effectiveTotal)
        }
        return destination
    }

    private fun checkStableChannel(
        releases: List<GithubReleaseInfo>,
        currentVersion: String,
    ): UpdateCheckResult {
        val stableCandidates = releases
            .filter { !it.prerelease && !isRollingTag(it.tagName) }
            .mapNotNull { release ->
                val version = SemanticVersionComparator.normalize(release.tagName.ifBlank { release.name })
                if (isSemanticVersion(version)) version to release else null
            }

        val latest = stableCandidates.maxWithOrNull { left, right ->
            SemanticVersionComparator.compare(left.first, right.first)
        } ?: return UpdateCheckResult.UpToDate(currentVersion, UpdateChannel.STABLE)

        if (!SemanticVersionComparator.isNewer(latest.first, currentVersion)) {
            return UpdateCheckResult.UpToDate(currentVersion, UpdateChannel.STABLE)
        }

        return UpdateCheckResult.UpdateAvailable(
            toUpdateInfo(
                release = latest.second,
                displayVersion = latest.first,
                channel = UpdateChannel.STABLE,
            )
        )
    }

    private fun checkLatestChannel(
        releases: List<GithubReleaseInfo>,
        currentVersion: String,
        installedLatestReleaseId: String,
    ): UpdateCheckResult {
        if (releases.isEmpty()) {
            return UpdateCheckResult.UpToDate(currentVersion, UpdateChannel.LATEST)
        }

        val selected = releases.maxWithOrNull { left, right ->
            compareLatestCandidates(left, right)
        } ?: return UpdateCheckResult.UpToDate(currentVersion, UpdateChannel.LATEST)

        val releaseId = buildReleaseId(selected)
        val displayVersion = resolveLatestDisplayVersion(selected)
        val rollingOrPrerelease = selected.prerelease || isRollingTag(selected.tagName)

        val isUpdateAvailable = if (rollingOrPrerelease) {
            releaseId != installedLatestReleaseId &&
                (!isSemanticVersion(displayVersion) ||
                    SemanticVersionComparator.compare(displayVersion, currentVersion) >= 0 ||
                    isRollingTag(selected.tagName))
        } else {
            isSemanticVersion(displayVersion) &&
                SemanticVersionComparator.isNewer(displayVersion, currentVersion)
        }

        if (!isUpdateAvailable) {
            return UpdateCheckResult.UpToDate(currentVersion, UpdateChannel.LATEST)
        }

        return UpdateCheckResult.UpdateAvailable(
            toUpdateInfo(
                release = selected,
                displayVersion = displayVersion,
                channel = UpdateChannel.LATEST,
            )
        )
    }

    private fun compareLatestCandidates(left: GithubReleaseInfo, right: GithubReleaseInfo): Int {
        val leftPublished = left.publishedAt.trim()
        val rightPublished = right.publishedAt.trim()
        if (leftPublished.isNotBlank() && rightPublished.isNotBlank() && leftPublished != rightPublished) {
            return leftPublished.compareTo(rightPublished)
        }

        val leftVer = resolveLatestDisplayVersion(left)
        val rightVer = resolveLatestDisplayVersion(right)
        if (isSemanticVersion(leftVer) && isSemanticVersion(rightVer)) {
            val semverDiff = SemanticVersionComparator.compare(leftVer, rightVer)
            if (semverDiff != 0) {
                return semverDiff
            }
        }

        val leftRolling = if (isRollingTag(left.tagName)) 1 else 0
        val rightRolling = if (isRollingTag(right.tagName)) 1 else 0
        return leftRolling.compareTo(rightRolling)
    }

    private fun toUpdateInfo(
        release: GithubReleaseInfo,
        displayVersion: String,
        channel: UpdateChannel,
    ): AppUpdateInfo {
        val apkAsset = selectApkAsset(release.assets)
        val releaseId = buildReleaseId(release)
        return AppUpdateInfo(
            version = displayVersion,
            tagName = release.tagName,
            releaseId = releaseId,
            channel = channel,
            releaseName = release.name.ifBlank { release.tagName.ifBlank { displayVersion } },
            changelog = release.body.trim(),
            releaseUrl = release.htmlUrl,
            apkAssetName = apkAsset?.name,
            apkDownloadUrl = apkAsset?.browserDownloadUrl,
            apkSizeBytes = apkAsset?.size ?: 0L,
            publishedAt = release.publishedAt,
            isPrerelease = release.prerelease || isRollingTag(release.tagName),
        )
    }

    private fun buildReleaseId(release: GithubReleaseInfo): String {
        val tag = release.tagName.ifBlank { release.name }.trim()
        val stamp = release.publishedAt.ifBlank { release.name }.trim()
        return if (stamp.isNotBlank() && stamp != tag) "$tag@$stamp" else tag
    }

    private fun resolveLatestDisplayVersion(release: GithubReleaseInfo): String {
        val normalizedTag = SemanticVersionComparator.normalize(release.tagName)
        if (isSemanticVersion(normalizedTag)) {
            return normalizedTag
        }
        val embedded = EMBEDDED_VERSION_REGEX.find(release.name)?.groupValues?.getOrNull(1)
        if (!embedded.isNullOrBlank()) {
            return embedded
        }
        return release.tagName.trim().ifBlank { release.name.trim().ifBlank { "latest" } }
    }

    private fun isRollingTag(tagName: String): Boolean {
        return tagName.trim().lowercase() in ROLLING_TAGS
    }

    private fun isSemanticVersion(version: String): Boolean {
        return version.isNotBlank() && SEMVER_REGEX.matches(version)
    }

    private fun selectApkAsset(assets: List<GithubReleaseAsset>): GithubReleaseAsset? {
        val apks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        }
        return apks.firstOrNull {
            !it.name.contains("unsigned", ignoreCase = true) &&
                (it.name.contains("pico-space-pro", ignoreCase = true) ||
                    it.name.contains("release", ignoreCase = true))
        } ?: apks.firstOrNull {
            !it.name.contains("unsigned", ignoreCase = true) &&
                it.name.contains("picoquest", ignoreCase = true)
        } ?: apks.firstOrNull {
            !it.name.contains("unsigned", ignoreCase = true)
        } ?: apks.firstOrNull()
    }
}
