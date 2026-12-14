package moe.crx.overport.meta

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class QuestAssetFile(
    val id: String = "",
    val fileName: String = "",
    val uri: String = "",
    val sizeBytes: Long = 0L,
    val isRequired: Boolean = false,
)

@Serializable
data class QuestLibraryApp(
    val appId: String,
    val displayName: String,
    val packageName: String = "",
    val platform: String = "",
    val coverSquareUrl: String = "",
    val coverLandscapeUrl: String = "",
    val latestBinaryId: String = "",
    val versionName: String = "",
    val versionCode: Long = 0L,
    val binarySizeBytes: Long = 0L,
    val binaryDownloadUri: String = "",
    val obbBinaryId: String? = null,
    val obbFileName: String? = null,
    val obbSizeBytes: Long = 0L,
    val obbDownloadUri: String? = null,
    val assetFiles: List<QuestAssetFile> = emptyList(),
)

data class DownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val currentFileName: String,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
}

data class DownloadedQuestPackage(
    val apkFile: File,
    val obbFile: File?,
    val assetFiles: List<File>,
    val packageName: String,
    val versionCode: Long,
)

@Serializable
internal data class EntitlementsEnvelope(
    @SerialName("data")
    val data: EntitlementsViewer? = null,
)

@Serializable
internal data class EntitlementsViewer(
    @SerialName("viewer")
    val viewer: EntitlementsUserWrapper? = null,
)

@Serializable
internal data class EntitlementsUserWrapper(
    @SerialName("user")
    val user: EntitlementsUser? = null,
)

@Serializable
internal data class EntitlementsUser(
    @SerialName("active_entitlements")
    val activeEntitlements: EntitlementNodes? = null,
)

@Serializable
internal data class EntitlementNodes(
    @SerialName("nodes")
    val nodes: List<EntitlementEntry> = emptyList(),
)

@Serializable
internal data class EntitlementEntry(
    @SerialName("id")
    val id: String = "",
    @SerialName("active_state")
    val activeState: String = "",
    @SerialName("item")
    val item: EntitlementApplication? = null,
)

@Serializable
internal data class EntitlementApplication(
    @SerialName("id")
    val id: String = "",
    @SerialName("display_name")
    val displayName: String = "",
    @SerialName("appName")
    val appName: String = "",
    @SerialName("platform")
    val platform: String = "",
    @SerialName("supported_hmd_platforms")
    val supportedHmdPlatforms: List<String> = emptyList(),
    @SerialName("cover_square_image")
    val coverSquareImage: MetaImageRef? = null,
    @SerialName("cover_landscape_image")
    val coverLandscapeImage: MetaImageRef? = null,
    @SerialName("latest_supported_binary")
    val latestSupportedBinary: GraphQlBinary? = null,
    @SerialName("viewer_release_channel")
    val viewerReleaseChannel: GraphQlReleaseChannel? = null,
    @SerialName("live_release_channel")
    val liveReleaseChannel: GraphQlReleaseChannel? = null,
    @SerialName("release_channels")
    val releaseChannels: ReleaseChannelNodes? = null,
    @SerialName("supportedBinaries")
    val supportedBinaries: BinaryEdgeContainer? = null,
)

@Serializable
internal data class ReleaseChannelNodes(
    @SerialName("nodes")
    val nodes: List<GraphQlReleaseChannel> = emptyList(),
)

@Serializable
internal data class GraphQlReleaseChannel(
    @SerialName("id")
    val id: String = "",
    @SerialName("channel_name")
    val channelName: String = "",
    @SerialName("latest_supported_binary")
    val latestSupportedBinary: GraphQlBinary? = null,
    @SerialName("binaries")
    val binaries: BinaryEdgeContainer? = null,
    @SerialName("application")
    val application: ReleaseChannelApplication? = null,
)

@Serializable
internal data class ReleaseChannelApplication(
    @SerialName("id")
    val id: String = "",
    @SerialName("primary_binaries")
    val primaryBinaries: BinaryEdgeContainer? = null,
)

@Serializable
internal data class BinaryEdgeContainer(
    @SerialName("nodes")
    val nodes: List<GraphQlBinary> = emptyList(),
    @SerialName("edges")
    val edges: List<BinaryEdge> = emptyList(),
) {
    fun allBinaries(): List<GraphQlBinary> = nodes + edges.mapNotNull { it.node }
}

@Serializable
internal data class BinaryEdge(
    @SerialName("node")
    val node: GraphQlBinary? = null,
)

@Serializable
internal data class GraphQlBinary(
    @SerialName("__typename")
    val typeName: String = "",
    @SerialName("id")
    val id: String = "",
    @SerialName("version")
    val version: String = "",
    @SerialName("version_code")
    val versionCode: Long = 0L,
    @SerialName("versionCode")
    val versionCodeCamel: Long = 0L,
    @SerialName("package_name")
    val packageName: String = "",
    @SerialName("platform")
    val platform: String = "",
    @SerialName("size")
    val size: String = "0",
    @SerialName("total_installed_space")
    val totalInstalledSpace: String = "0",
    @SerialName("uri")
    val uri: String = "",
    @SerialName("obb_binary")
    val obbBinary: GraphQlAssetFile? = null,
    @SerialName("asset_files")
    val assetFiles: AssetFileContainer? = null,
) {
    fun effectiveVersionCode(): Long = if (versionCode > 0L) versionCode else versionCodeCamel
    fun effectiveSizeBytes(): Long =
        size.toLongOrNull()?.takeIf { it > 0L }
            ?: totalInstalledSpace.toLongOrNull()?.takeIf { it > 0L }
            ?: 0L
}

@Serializable
internal data class AssetFileContainer(
    @SerialName("nodes")
    val nodes: List<GraphQlAssetFile> = emptyList(),
    @SerialName("edges")
    val edges: List<AssetFileEdge> = emptyList(),
)

@Serializable
internal data class AssetFileEdge(
    @SerialName("node")
    val node: GraphQlAssetFile? = null,
)

@Serializable
internal data class GraphQlAssetFile(
    @SerialName("id")
    val id: String = "",
    @SerialName("file_name")
    val fileName: String = "",
    @SerialName("uri")
    val uri: String = "",
    @SerialName("size")
    val size: String = "0",
    @SerialName("is_required")
    val isRequired: Boolean = false,
)

@Serializable
internal data class NodeEnvelope<T>(
    @SerialName("data")
    val data: NodeWrapper<T>? = null,
)

@Serializable
internal data class NodeWrapper<T>(
    @SerialName("node")
    val node: T? = null,
)

@Serializable
internal data class ItemEnvelope<T>(
    @SerialName("data")
    val data: ItemWrapper<T>? = null,
)

@Serializable
internal data class ItemWrapper<T>(
    @SerialName("item")
    val item: T? = null,
)

@Serializable
internal data class GraphQlErrorEnvelope(
    @SerialName("error")
    val error: GraphQlErrorDetail? = null,
    @SerialName("errors")
    val errors: List<GraphQlErrorDetail> = emptyList(),
)

@Serializable
internal data class GraphQlErrorDetail(
    @SerialName("message")
    val message: String = "",
)

@Serializable
internal data class AppBinaryInfoEnvelope(
    @SerialName("data")
    val data: AppBinaryInfoData? = null,
)

@Serializable
internal data class AppBinaryInfoData(
    @SerialName("app_binary_info")
    val appBinaryInfo: AppBinaryInfoList? = null,
)

@Serializable
internal data class AppBinaryInfoList(
    @SerialName("info")
    val info: List<AppBinaryInfoEntry> = emptyList(),
)

@Serializable
internal data class AppBinaryInfoEntry(
    @SerialName("binary")
    val binary: GraphQlBinary? = null,
)

@Serializable
internal data class AppStoreMetadataNode(
    @SerialName("id")
    val id: String? = null,
    @SerialName("cover_square_image")
    val coverSquareImage: MetaImageRef? = null,
    @SerialName("cover_landscape_image")
    val coverLandscapeImage: MetaImageRef? = null,
    @SerialName("icon_image")
    val iconImage: MetaImageRef? = null,
    @SerialName("firstRevision")
    val firstRevision: AppRevisionNodes? = null,
    @SerialName("lastRevision")
    val lastRevision: AppRevisionNodes? = null,
)

@Serializable
internal data class AppRevisionNodes(
    @SerialName("nodes")
    val nodes: List<AppRevisionEntry?>? = null,
)

@Serializable
internal data class AppRevisionEntry(
    @SerialName("pdp_metadata")
    val pdpMetadata: AppPdpMetadata? = null,
)

@Serializable
internal data class AppPdpMetadata(
    @SerialName("translations")
    val translations: AppTranslationNodes? = null,
)

@Serializable
internal data class AppTranslationNodes(
    @SerialName("nodes")
    val nodes: List<AppTranslationEntry?>? = null,
)

@Serializable
internal data class AppTranslationEntry(
    @SerialName("locale")
    val locale: String? = null,
    @SerialName("images")
    val images: AppPdpImageNodes? = null,
)

@Serializable
internal data class AppPdpImageNodes(
    @SerialName("nodes")
    val nodes: List<AppPdpImage?>? = null,
)

@Serializable
internal data class AppPdpImage(
    @SerialName("image_type")
    val imageType: String? = null,
    @SerialName("uri")
    val uri: String? = null,
)
