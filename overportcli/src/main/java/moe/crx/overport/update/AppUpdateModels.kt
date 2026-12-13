package moe.crx.overport.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class UpdateChannel(val id: String) {
    STABLE("stable"),
    LATEST("latest"),
}

@Serializable
data class GithubReleaseAsset(
    @SerialName("name")
    val name: String = "",
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = "",
    @SerialName("size")
    val size: Long = 0L,
    @SerialName("content_type")
    val contentType: String = "",
)

@Serializable
data class GithubReleaseInfo(
    @SerialName("tag_name")
    val tagName: String = "",
    @SerialName("name")
    val name: String = "",
    @SerialName("body")
    val body: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    @SerialName("published_at")
    val publishedAt: String = "",
    @SerialName("prerelease")
    val prerelease: Boolean = false,
    @SerialName("draft")
    val draft: Boolean = false,
    @SerialName("assets")
    val assets: List<GithubReleaseAsset> = emptyList(),
)

@Serializable
data class AppUpdateInfo(
    val version: String,
    val tagName: String = "",
    val releaseId: String = "",
    val channel: UpdateChannel = UpdateChannel.STABLE,
    val releaseName: String,
    val changelog: String,
    val releaseUrl: String,
    val apkAssetName: String?,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val publishedAt: String,
    val isPrerelease: Boolean,
)

sealed class UpdateCheckResult {
    data class UpToDate(
        val currentVersion: String,
        val channel: UpdateChannel = UpdateChannel.STABLE,
    ) : UpdateCheckResult()

    data class UpdateAvailable(val update: AppUpdateInfo) : UpdateCheckResult()
}

@Serializable
data class UpdatePreferences(
    val autoCheckOnStartup: Boolean = true,
    val channel: UpdateChannel = UpdateChannel.STABLE,
    val skippedVersion: String = "",
    val installedLatestReleaseId: String = "",
    val pendingLatestReleaseId: String = "",
    val pendingLatestBaselineUpdateTime: Long = 0L,
)
