package moe.crx.overport.meta

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.io.FileOutputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

open class MetaStoreException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class MetaBinaryHttpException(
    val statusCode: Int,
    message: String,
    cause: Throwable? = null,
) : MetaStoreException(message, cause)

interface MetaBinaryDownloader {
    fun downloadFile(
        url: String,
        destination: File,
        onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    )
}

class DefaultMetaBinaryDownloader(
    private val connectTimeoutMs: Int = 20000,
    private val readTimeoutMs: Int = 60000,
) : MetaBinaryDownloader {
    override fun downloadFile(
        url: String,
        destination: File,
        onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        destination.parentFile?.mkdirs()
        var currentUrl = url
        var redirects = 0
        var connection: HttpURLConnection

        while (true) {
            connection = URI(currentUrl).toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.setRequestProperty("User-Agent", "OculusGraphQLApiLib/1.0")
            val code = connection.responseCode
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                val nextLocation = connection.getHeaderField("Location")
                connection.disconnect()
                if (nextLocation.isNullOrBlank() || redirects >= 10) {
                    throw MetaStoreException("Too many redirects while downloading binary.")
                }
                currentUrl = runCatching {
                    URI(currentUrl).resolve(nextLocation).toString()
                }.getOrElse { nextLocation }
                redirects++
            } else {
                break
            }
        }

        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw MetaBinaryHttpException(status, "Binary download failed with HTTP $status.")
            }
            val totalBytes = connection.contentLengthLong.coerceAtLeast(0L)
            val tempFile = File(destination.parentFile, "${destination.name}.part")
            var downloaded = 0L
            try {
                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            if (Thread.currentThread().isInterrupted) {
                                throw InterruptedIOException("Binary download cancelled.")
                            }
                            val read = input.read(buffer)
                            if (read < 0) {
                                break
                            }
                            output.write(buffer, 0, read)
                            downloaded += read
                            onBytesRead(downloaded, totalBytes)
                        }
                    }
                }
                if (destination.exists()) {
                    destination.delete()
                }
                if (!tempFile.renameTo(destination)) {
                    tempFile.copyTo(destination, overwrite = true)
                    tempFile.delete()
                }
            } catch (t: Throwable) {
                tempFile.delete()
                throw t
            }
        } finally {
            connection.disconnect()
        }
    }
}

class MetaStoreClient(
    private val transport: MetaHttpTransport = DefaultMetaHttpTransport(),
    private val downloader: MetaBinaryDownloader = DefaultMetaBinaryDownloader(),
    private val retryDelayMs: Long = 250L,
) {
    companion object {
        const val OCULUS_GRAPHQL_URL = "https://graph.oculus.com/graphql"
        const val BINARY_DOWNLOAD_BASE_URL = "https://securecdn.oculus.com/binaries/download/"
        const val OCULUS_STORE_TOKEN = "OC|752908224809889|"
        const val DOC_ID_ACTIVE_ENTITLEMENTS = "4850747515044496"
        const val DOC_ID_RELEASE_CHANNELS = "3828663700542720"
        const val DOC_ID_RELEASE_CHANNEL_RELEASES = "3973666182694273"
        const val DOC_ID_APP_DETAILS_STORE = "7278635282149220"
        const val DOC_ID_VERSION_HISTORY = "1586217024733717"
        const val DOC_ID_BINARY_DETAILS = "4734929166632773"
        const val DOC_ID_MORE_BINARY_DETAILS = "24072064135771905"
        const val DOC_ID_APP_STORE_METADATA = "8571881679548867"

        private val COVER_IMAGE_TYPE_PRIORITY = listOf(
            "APP_IMG_COVER_SQUARE",
            "APP_IMG_ICON",
            "APP_IMG_LAYERED_ICON",
            "APP_IMG_COVER_LANDSCAPE",
            "APP_IMG_SMALL_LANDSCAPE",
            "APP_IMG_COVER_PORTRAIT",
            "APP_IMG_HERO",
        )

        private const val ASSET_FILES_QUERY =
            "query (\$params: AppBinaryInfoArgs!) { app_binary_info(args: \$params) { info { binary { ... on OculusBinary { id package_name version_code asset_files { edges { node { ... on AssetFile { id file_name uri size is_required } } } } } } } } }"

        private val QUEST_HMD_PLATFORMS = setOf(
            "MONTEREY",
            "HOLLYWOOD",
            "SEACLIFF",
            "EUREKA",
            "PANTHER",
            "ANDROID_6DOF",
        )

        private val STORE_FALLBACK_HMD_TYPES = listOf(
            null,
            "EUREKA",
            "HOLLYWOOD",
            "MONTEREY",
        )

        private const val MAX_FALLBACK_BINARY_CANDIDATES = 4

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }
    }

    fun fetchOwnedQuestApps(accessToken: String): List<QuestLibraryApp> {
        val response = postGraphQl(accessToken, DOC_ID_ACTIVE_ENTITLEMENTS, "{}")
        val envelope = runCatching {
            json.decodeFromString<EntitlementsEnvelope>(response)
        }.getOrElse {
            throw MetaStoreException("Failed to parse Meta owned applications response.", it)
        }

        val entries = envelope.data?.viewer?.user?.activeEntitlements?.nodes ?: emptyList()
        return entries
            .mapNotNull { entry -> mapEntitlementToApp(entry) }
            .distinctBy { it.appId }
            .sortedBy { it.displayName.lowercase() }
    }

    fun resolveAppBinary(accessToken: String, app: QuestLibraryApp): QuestLibraryApp {
        var resolved = app
        var releaseChannelId: String? = null
        var resolutionFailure: MetaStoreException? = null

        if (resolved.latestBinaryId.isBlank()) {
            val channelApp = fetchReleaseChannelApp(accessToken, resolved.appId) { failure ->
                if (resolutionFailure == null) {
                    resolutionFailure = failure
                }
            }
            if (channelApp != null) {
                releaseChannelId = selectBestReleaseChannel(channelApp)?.id?.takeIf { it.isNotBlank() }
                val selectedBinary = selectBestBinary(channelApp)
                if (selectedBinary != null) {
                    resolved = mergeBinaryInfo(resolved, selectedBinary)
                }
            }

            if (resolved.latestBinaryId.isBlank()) {
                val storeApp = fetchStoreAppDetails(accessToken, resolved.appId) { failure ->
                    if (resolutionFailure == null) {
                        resolutionFailure = failure
                    }
                }
                if (storeApp != null) {
                    if (releaseChannelId.isNullOrBlank()) {
                        releaseChannelId = selectBestReleaseChannel(storeApp)?.id?.takeIf { it.isNotBlank() }
                    }
                    val selectedBinary = selectBestBinary(storeApp)
                    if (selectedBinary != null) {
                        resolved = mergeBinaryInfo(resolved, selectedBinary)
                    }
                }
            }

            if (resolved.latestBinaryId.isBlank()) {
                val historyApp = fetchVersionHistoryApp(accessToken, resolved.appId) { failure ->
                    if (resolutionFailure == null) {
                        resolutionFailure = failure
                    }
                }
                val selectedBinary = selectBestBinary(historyApp)
                if (selectedBinary != null) {
                    resolved = mergeBinaryInfo(resolved, selectedBinary)
                }
            }

            if (resolved.latestBinaryId.isBlank() && resolutionFailure != null) {
                throw resolutionFailure!!
            }
        }

        return enrichBinaryMetadata(accessToken, resolved, releaseChannelId)
    }

    private fun enrichBinaryMetadata(
        accessToken: String,
        app: QuestLibraryApp,
        releaseChannelId: String? = null,
    ): QuestLibraryApp {
        var resolved = app
        if (resolved.latestBinaryId.isNotBlank()) {
            val detailBinary = fetchBinaryDetails(accessToken, resolved.latestBinaryId)
            if (detailBinary != null) {
                resolved = mergeBinaryInfo(resolved, detailBinary)
            } else if (resolved.obbBinaryId.isNullOrBlank()) {
                val effectiveChannelId = releaseChannelId?.takeIf { it.isNotBlank() }
                    ?: resolveReleaseChannelId(accessToken, resolved.appId)
                if (!effectiveChannelId.isNullOrBlank()) {
                    val channelBinary = fetchBinaryFromReleaseChannel(
                        accessToken = accessToken,
                        releaseChannelId = effectiveChannelId,
                        binaryId = resolved.latestBinaryId,
                    )
                    if (channelBinary != null) {
                        resolved = mergeBinaryInfo(resolved, channelBinary)
                    }
                }
            }
        }

        if (resolved.versionCode > 0L) {
            val assets = runCatching {
                fetchAssetFiles(accessToken, resolved.appId, resolved.versionCode)
            }.getOrDefault(emptyList())
            if (assets.isNotEmpty()) {
                resolved = resolved.copy(assetFiles = mergeAssetFiles(resolved.assetFiles, assets))
            }
        }

        return resolved
    }

    private fun mergeAssetFiles(
        existing: List<QuestAssetFile>,
        incoming: List<QuestAssetFile>,
    ): List<QuestAssetFile> {
        val merged = LinkedHashMap<String, QuestAssetFile>()
        (existing + incoming).forEach { asset ->
            val key = asset.id.ifBlank { asset.fileName }
            if (key.isBlank()) {
                return@forEach
            }
            val current = merged[key]
            merged[key] = if (current == null) {
                asset
            } else {
                current.copy(
                    id = current.id.ifBlank { asset.id },
                    fileName = current.fileName.ifBlank { asset.fileName },
                    uri = current.uri.ifBlank { asset.uri },
                    sizeBytes = current.sizeBytes.takeIf { it > 0L } ?: asset.sizeBytes,
                    isRequired = current.isRequired || asset.isRequired,
                )
            }
        }
        return merged.values.toList()
    }

    private fun fetchReleaseChannelApp(
        accessToken: String,
        appId: String,
        onFailure: (MetaStoreException) -> Unit = {},
    ): EntitlementApplication? {
        val variables = json.encodeToString(mapOf("applicationID" to appId))
        var fallbackApp: EntitlementApplication? = null
        for (token in tokenFallbackOrder(accessToken)) {
            val response = runGraphQlFallback(onFailure) {
                postGraphQl(token, DOC_ID_RELEASE_CHANNELS, variables)
            } ?: continue
            val parsed = runCatching {
                json.decodeFromString<NodeEnvelope<EntitlementApplication>>(response).data?.node
            }.getOrNull() ?: continue
            if (selectBestBinary(parsed) != null) {
                return parsed
            }
            if (fallbackApp == null) {
                fallbackApp = parsed
            }
        }
        return fallbackApp
    }

    private fun fetchStoreAppDetails(
        accessToken: String,
        appId: String,
        hmdType: String? = null,
        onFailure: (MetaStoreException) -> Unit = {},
    ): EntitlementApplication? {
        val variables = buildJsonObject {
            put("itemId", appId)
            if (hmdType.isNullOrBlank()) {
                put("hmdType", JsonNull)
            } else {
                put("hmdType", hmdType)
            }
            put("requestPDPAssetsAsPNG", false)
        }.toString()
        var fallbackApp: EntitlementApplication? = null
        for (token in tokenFallbackOrder(accessToken)) {
            val response = runGraphQlFallback(onFailure) {
                postGraphQl(token, DOC_ID_APP_DETAILS_STORE, variables)
            } ?: continue
            val parsed = runCatching {
                json.decodeFromString<ItemEnvelope<EntitlementApplication>>(response).data?.item
            }.getOrNull() ?: continue
            if (selectBestBinary(parsed) != null) {
                return parsed
            }
            if (fallbackApp == null) {
                fallbackApp = parsed
            }
        }
        return fallbackApp
    }

    private fun fetchVersionHistoryApp(
        accessToken: String,
        appId: String,
        onFailure: (MetaStoreException) -> Unit = {},
    ): EntitlementApplication? {
        val variables = json.encodeToString(mapOf("id" to appId))
        for (token in tokenFallbackOrder(accessToken)) {
            val response = runGraphQlFallback(onFailure) {
                postGraphQl(token, DOC_ID_VERSION_HISTORY, variables)
            } ?: continue
            val parsed = runCatching {
                json.decodeFromString<NodeEnvelope<EntitlementApplication>>(response).data?.node
            }.getOrNull() ?: continue
            if (selectBestBinary(parsed) != null) {
                return parsed
            }
        }
        return null
    }

    private fun tokenFallbackOrder(accessToken: String): List<String> = buildList {
        if (accessToken.isNotBlank()) {
            add(accessToken)
        }
        if (accessToken != OCULUS_STORE_TOKEN) {
            add(OCULUS_STORE_TOKEN)
        }
    }

    private fun fetchBinaryDetails(accessToken: String, binaryId: String): GraphQlBinary? {
        val variables = json.encodeToString(mapOf("binaryID" to binaryId))
        for (docId in listOf(DOC_ID_BINARY_DETAILS, DOC_ID_MORE_BINARY_DETAILS)) {
            val response = runGraphQlFallback {
                postGraphQl(accessToken, docId, variables)
            } ?: continue
            val parsed = runCatching {
                json.decodeFromString<NodeEnvelope<GraphQlBinary>>(response).data?.node
            }.getOrNull()
            if (parsed != null) {
                return parsed
            }
        }
        return null
    }

    private fun resolveReleaseChannelId(accessToken: String, appId: String): String? {
        if (appId.isBlank()) {
            return null
        }
        val channelApp = fetchReleaseChannelApp(accessToken, appId)
        val fromChannels = selectBestReleaseChannel(channelApp)?.id?.takeIf { it.isNotBlank() }
        if (fromChannels != null) {
            return fromChannels
        }
        val storeApp = fetchStoreAppDetails(accessToken, appId)
        return selectBestReleaseChannel(storeApp)?.id?.takeIf { it.isNotBlank() }
    }

    private fun fetchBinaryFromReleaseChannel(
        accessToken: String,
        releaseChannelId: String,
        binaryId: String,
    ): GraphQlBinary? {
        val variables = json.encodeToString(mapOf("releaseChannelID" to releaseChannelId))
        for (token in tokenFallbackOrder(accessToken)) {
            val response = runGraphQlFallback {
                postGraphQl(token, DOC_ID_RELEASE_CHANNEL_RELEASES, variables)
            } ?: continue
            val channel = runCatching {
                json.decodeFromString<NodeEnvelope<GraphQlReleaseChannel>>(response).data?.node
            }.getOrNull() ?: continue
            val matched = findMatchingBinary(channel, binaryId)
            if (matched != null) {
                return matched
            }
        }
        return null
    }

    private fun findMatchingBinary(channel: GraphQlReleaseChannel, binaryId: String): GraphQlBinary? {
        if (channel.latestSupportedBinary?.id == binaryId) {
            return channel.latestSupportedBinary
        }
        val fromChannelBinaries = channel.binaries?.allBinaries()?.firstOrNull { it.id == binaryId }
        if (fromChannelBinaries != null) {
            return fromChannelBinaries
        }
        return channel.application?.primaryBinaries?.allBinaries()?.firstOrNull { it.id == binaryId }
    }

    private inline fun <T> runGraphQlFallback(
        onFailure: (MetaStoreException) -> Unit = {},
        block: () -> T,
    ): T? {
        return try {
            block()
        } catch (e: MetaStoreException) {
            onFailure(e)
            null
        }
    }

    fun fetchAssetFiles(accessToken: String, appId: String, versionCode: Long): List<QuestAssetFile> {
        val variables = """{"params":{"app_params":[{"app_id":"$appId","version_code":"$versionCode"}]}}"""
        val encodedToken = URLEncoder.encode(accessToken, StandardCharsets.UTF_8.name())
        val encodedVars = URLEncoder.encode(variables, StandardCharsets.UTF_8.name())
        val encodedDoc = URLEncoder.encode(ASSET_FILES_QUERY, StandardCharsets.UTF_8.name())
        val formBody = "access_token=$encodedToken&variables=$encodedVars&doc=$encodedDoc"
        val response = transport.postForm(OCULUS_GRAPHQL_URL, formBody)
        if (response.statusCode !in 200..299) {
            return emptyList()
        }
        val envelope = runCatching {
            json.decodeFromString<AppBinaryInfoEnvelope>(response.body)
        }.getOrNull() ?: return emptyList()

        val binary = envelope.data?.appBinaryInfo?.info?.firstOrNull()?.binary ?: return emptyList()
        return extractAssetFiles(binary)
    }

    fun fetchAppCoverUrls(accessToken: String, appId: String): List<String> {
        if (accessToken.isBlank() || appId.isBlank()) {
            return emptyList()
        }
        val variables = json.encodeToString(mapOf("applicationID" to appId))
        val encodedToken = URLEncoder.encode(accessToken, StandardCharsets.UTF_8.name())
        val encodedVars = URLEncoder.encode(variables, StandardCharsets.UTF_8.name())
        val formBody = "access_token=$encodedToken&variables=$encodedVars&doc_id=$DOC_ID_APP_STORE_METADATA"
        val response = runCatching {
            transport.postForm(OCULUS_GRAPHQL_URL, formBody)
        }.getOrNull() ?: return emptyList()
        if (response.statusCode !in 200..299) {
            return emptyList()
        }
        val node = runCatching {
            json.decodeFromString<NodeEnvelope<AppStoreMetadataNode>>(response.body).data?.node
        }.getOrNull() ?: return emptyList()

        return extractCoverUrls(node)
    }

    private fun extractCoverUrls(node: AppStoreMetadataNode): List<String> {
        val urls = LinkedHashSet<String>()
        node.coverSquareImage?.uri?.takeIf { it.isNotBlank() }?.let { urls.add(it) }
        node.iconImage?.uri?.takeIf { it.isNotBlank() }?.let { urls.add(it) }
        node.coverLandscapeImage?.uri?.takeIf { it.isNotBlank() }?.let { urls.add(it) }

        val revisionImagesByType = LinkedHashMap<String, String>()
        listOf(node.firstRevision, node.lastRevision).forEach { revisions ->
            revisions?.nodes.orEmpty().filterNotNull().forEach { revision ->
                revision.pdpMetadata?.translations?.nodes.orEmpty().filterNotNull().forEach { translation ->
                    translation.images?.nodes.orEmpty().filterNotNull().forEach { image ->
                        val type = image.imageType
                        val uri = image.uri
                        if (!type.isNullOrBlank() && !uri.isNullOrBlank()) {
                            revisionImagesByType.putIfAbsent(type, uri)
                        }
                    }
                }
            }
        }
        COVER_IMAGE_TYPE_PRIORITY.forEach { imageType ->
            revisionImagesByType[imageType]?.let { urls.add(it) }
        }
        return urls.toList()
    }

    fun buildBinaryDownloadUrl(binaryId: String, accessToken: String): String {
        val encodedId = URLEncoder.encode(binaryId, StandardCharsets.UTF_8.name())
        val encodedToken = URLEncoder.encode(accessToken, StandardCharsets.UTF_8.name())
        return "$BINARY_DOWNLOAD_BASE_URL?id=$encodedId&access_token=$encodedToken"
    }

    fun resolveDownloadUrl(rawUri: String?, binaryId: String?, accessToken: String): String {
        val trimmedUri = rawUri?.trim().orEmpty()
        if (trimmedUri.isBlank()) {
            return binaryId?.takeIf { it.isNotBlank() }?.let { buildBinaryDownloadUrl(it, accessToken) }.orEmpty()
        }
        val parsed = runCatching { URI(trimmedUri) }.getOrNull()
        val host = parsed?.host?.lowercase().orEmpty()
        val path = parsed?.path?.lowercase().orEmpty()
        val isOculusBinaryEndpoint = (host == "oculus.com" || host.endsWith(".oculus.com")) &&
            path.contains("/binaries/download")
        if (!isOculusBinaryEndpoint) {
            return trimmedUri
        }

        val rawQuery = parsed?.rawQuery.orEmpty()
        val queryParams = rawQuery.split('&').filter { it.isNotBlank() }
        val hasAccessToken = queryParams.any { param ->
            val key = param.substringBefore('=')
            val value = param.substringAfter('=', "")
            key == "access_token" && value.isNotBlank()
        }
        if (hasAccessToken) {
            return trimmedUri
        }
        val hasBinaryId = queryParams.any { param ->
            val key = param.substringBefore('=')
            val value = param.substringAfter('=', "")
            key == "id" && value.isNotBlank()
        }
        if (!hasBinaryId && !binaryId.isNullOrBlank()) {
            return buildBinaryDownloadUrl(binaryId, accessToken)
        }
        if (accessToken.isBlank()) {
            return trimmedUri
        }
        val encodedToken = URLEncoder.encode(accessToken, StandardCharsets.UTF_8.name())
        val baseWithoutFragment = trimmedUri.substringBefore('#')
        val fragment = if ('#' in trimmedUri) "#" + trimmedUri.substringAfter('#') else ""
        val baseWithoutQuery = baseWithoutFragment.substringBefore('?')
        val cleanedParams = queryParams.filterNot { param ->
            param.substringBefore('=') == "access_token"
        } + "access_token=$encodedToken"
        return "$baseWithoutQuery?${cleanedParams.joinToString("&")}$fragment"
    }

    private fun buildCandidateUrls(
        preferredUri: String?,
        binaryId: String?,
        accessToken: String,
        preferCanonicalFirst: Boolean,
    ): List<String> {
        val canonical = binaryId?.takeIf { it.isNotBlank() }?.let { buildBinaryDownloadUrl(it, accessToken) }
        val resolvedFromUri = preferredUri?.takeIf { it.isNotBlank() }?.let { resolveDownloadUrl(it, binaryId, accessToken) }
        return buildList {
            if (preferCanonicalFirst) {
                canonical?.takeIf { it.isNotBlank() }?.let { add(it) }
                resolvedFromUri?.takeIf { it.isNotBlank() && it !in this }?.let { add(it) }
            } else {
                resolvedFromUri?.takeIf { it.isNotBlank() }?.let { add(it) }
                canonical?.takeIf { it.isNotBlank() && it !in this }?.let { add(it) }
            }
        }
    }

    private fun isHttp404(error: Throwable): Boolean {
        if (error is MetaBinaryHttpException) {
            return error.statusCode == 404
        }
        val msg = error.message.orEmpty()
        return msg.contains("HTTP 404") || msg.contains("404 Not Found", ignoreCase = true)
    }

    private fun collectFallbackBinaryCandidates(
        accessToken: String,
        appId: String,
        excludeBinaryIds: Set<String>,
    ): List<GraphQlBinary> {
        if (appId.isBlank()) {
            return emptyList()
        }
        val byId = LinkedHashMap<String, GraphQlBinary>()
        fun record(binary: GraphQlBinary?) {
            if (binary == null || binary.id.isBlank() || binary.id in excludeBinaryIds) {
                return
            }
            if (!isAndroidOrUnknownBinary(binary)) {
                return
            }
            byId.putIfAbsent(binary.id, binary)
        }
        fun recordFromApp(item: EntitlementApplication?) {
            if (item == null) {
                return
            }
            record(item.viewerReleaseChannel?.latestSupportedBinary)
            record(item.latestSupportedBinary)
            record(item.liveReleaseChannel?.latestSupportedBinary)
            val channels = item.releaseChannels?.nodes ?: emptyList()
            channels.filter { it.channelName.equals("LIVE", ignoreCase = true) }
                .forEach { record(it.latestSupportedBinary) }
            channels.forEach { record(it.latestSupportedBinary) }
            item.supportedBinaries?.allBinaries()?.forEach { record(it) }
        }

        for (hmdType in STORE_FALLBACK_HMD_TYPES) {
            recordFromApp(fetchStoreAppDetails(accessToken, appId, hmdType = hmdType))
            if (byId.size >= MAX_FALLBACK_BINARY_CANDIDATES) {
                break
            }
        }
        if (byId.size < MAX_FALLBACK_BINARY_CANDIDATES) {
            recordFromApp(fetchReleaseChannelApp(accessToken, appId))
        }
        if (byId.size < MAX_FALLBACK_BINARY_CANDIDATES) {
            recordFromApp(fetchVersionHistoryApp(accessToken, appId))
        }
        return byId.values.take(MAX_FALLBACK_BINARY_CANDIDATES)
    }

    private fun downloadWithUrlFallbacks(
        urls: List<String>,
        target: File,
        displayName: String,
        binaryId: String?,
        onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        var lastError: Throwable? = null
        for (url in urls) {
            if (Thread.currentThread().isInterrupted) {
                throw InterruptedIOException("Binary download cancelled.")
            }
            try {
                downloader.downloadFile(url, target, onBytesRead)
                return
            } catch (error: Throwable) {
                lastError = error
                if (!isHttp404(error)) {
                    throw error
                }
            }
        }
        val cause = lastError
        val idDetail = binaryId?.takeIf { it.isNotBlank() }?.let { " (id=$it)" }.orEmpty()
        throw MetaBinaryHttpException(
            statusCode = 404,
            message = "Binary download failed with HTTP 404 for $displayName$idDetail. Meta rejected this binary — verify ownership or re-sign in to Meta.",
            cause = cause,
        )
    }

    fun downloadQuestPackage(
        accessToken: String,
        app: QuestLibraryApp,
        targetDirectory: File,
        onProgress: (DownloadProgress) -> Unit = {},
    ): DownloadedQuestPackage {
        val initialResolved = resolveAppBinary(accessToken, app)
        if (initialResolved.latestBinaryId.isBlank()) {
            throw MetaStoreException("No downloadable Android binary found for ${initialResolved.displayName}.")
        }

        targetDirectory.mkdirs()

        fun buildFileNames(resolvedApp: QuestLibraryApp): Triple<String, String, File> {
            val packageSlug = resolvedApp.packageName.ifBlank { "quest_${resolvedApp.appId}" }
            val apkName = "${packageSlug}-${resolvedApp.versionCode.coerceAtLeast(1L)}.apk"
            val apkFile = File(targetDirectory, apkName)
            return Triple(packageSlug, apkName, apkFile)
        }

        fun extractRequiredAssets(resolvedApp: QuestLibraryApp, obbId: String?, obbName: String?): List<QuestAssetFile> {
            return resolvedApp.assetFiles.filter { asset ->
                if (!asset.isRequired || (asset.uri.isBlank() && asset.id.isBlank())) {
                    return@filter false
                }
                if (!obbId.isNullOrBlank() && asset.id == obbId) {
                    return@filter false
                }
                if (!obbName.isNullOrBlank() && asset.fileName.equals(obbName, ignoreCase = true)) {
                    return@filter false
                }
                true
            }
        }

        data class PlannedDownload(
            val urls: List<String>,
            val target: File,
            val displayName: String,
            val binaryId: String?,
            val expectedBytes: Long,
        )

        var activeResolved = initialResolved
        var (packageSlug, apkName, apkFile) = buildFileNames(activeResolved)

        val initialObbId = activeResolved.obbBinaryId?.takeIf { it.isNotBlank() }
        val initialObbName = initialObbId?.let {
            activeResolved.obbFileName?.takeIf { name -> name.isNotBlank() }
                ?: "main.${activeResolved.versionCode.coerceAtLeast(1L)}.$packageSlug.obb"
        }
        val initialExtraBytes = (if (initialObbId != null) activeResolved.obbSizeBytes.coerceAtLeast(0L) else 0L) +
            extractRequiredAssets(activeResolved, initialObbId, initialObbName).sumOf { it.sizeBytes.coerceAtLeast(0L) }

        var lastApkDownloaded = 0L
        val primaryApkUrls = buildCandidateUrls(
            preferredUri = activeResolved.binaryDownloadUri,
            binaryId = activeResolved.latestBinaryId,
            accessToken = accessToken,
            preferCanonicalFirst = true,
        )

        try {
            downloadWithUrlFallbacks(
                urls = primaryApkUrls,
                target = apkFile,
                displayName = apkName,
                binaryId = activeResolved.latestBinaryId,
            ) { downloaded, reportedTotal ->
                lastApkDownloaded = downloaded
                val effectiveApkTotal = maxOf(
                    downloaded,
                    if (reportedTotal > 0L) reportedTotal else activeResolved.binarySizeBytes.coerceAtLeast(0L),
                )
                val aggregateTotal = maxOf(downloaded, effectiveApkTotal + initialExtraBytes)
                onProgress(DownloadProgress(downloaded, aggregateTotal, apkName))
            }
        } catch (primaryError: Throwable) {
            if (!isHttp404(primaryError)) {
                throw primaryError
            }
            val triedIds = mutableSetOf(activeResolved.latestBinaryId)
            val fallbackCandidates = collectFallbackBinaryCandidates(
                accessToken = accessToken,
                appId = activeResolved.appId,
                excludeBinaryIds = triedIds,
            )
            var fallbackSucceeded = false

            for (candidate in fallbackCandidates) {
                if (Thread.currentThread().isInterrupted) {
                    throw InterruptedIOException("Binary download cancelled.")
                }
                triedIds.add(candidate.id)
                val candidateBase = activeResolved.copy(
                    latestBinaryId = candidate.id,
                    versionName = candidate.version,
                    versionCode = candidate.effectiveVersionCode().coerceAtLeast(0L),
                    packageName = candidate.packageName.ifBlank { activeResolved.packageName },
                    binarySizeBytes = candidate.effectiveSizeBytes().coerceAtLeast(0L),
                    binaryDownloadUri = candidate.uri,
                    obbBinaryId = null,
                    obbFileName = null,
                    obbSizeBytes = 0L,
                    obbDownloadUri = null,
                    assetFiles = emptyList(),
                )
                val (candSlug, candApkName, candApkFile) = buildFileNames(candidateBase)
                val candUrls = buildCandidateUrls(
                    preferredUri = candidateBase.binaryDownloadUri,
                    binaryId = candidateBase.latestBinaryId,
                    accessToken = accessToken,
                    preferCanonicalFirst = true,
                )
                try {
                    lastApkDownloaded = 0L
                    downloadWithUrlFallbacks(
                        urls = candUrls,
                        target = candApkFile,
                        displayName = candApkName,
                        binaryId = candidateBase.latestBinaryId,
                    ) { downloaded, reportedTotal ->
                        lastApkDownloaded = downloaded
                        val effectiveApkTotal = maxOf(
                            downloaded,
                            if (reportedTotal > 0L) reportedTotal else candidateBase.binarySizeBytes.coerceAtLeast(0L),
                        )
                        onProgress(DownloadProgress(downloaded, maxOf(downloaded, effectiveApkTotal), candApkName))
                    }
                    activeResolved = enrichBinaryMetadata(accessToken, candidateBase)
                    packageSlug = activeResolved.packageName.ifBlank { candSlug }
                    apkName = candApkName
                    apkFile = candApkFile
                    fallbackSucceeded = true
                    break
                } catch (candidateError: Throwable) {
                    if (!isHttp404(candidateError)) {
                        throw candidateError
                    }
                }
            }

            if (!fallbackSucceeded) {
                throw primaryError
            }
        }

        var completedBytes = apkFile.length().takeIf { it > 0L } ?: lastApkDownloaded

        val obbDirectory = File(targetDirectory, "obb/$packageSlug")
        val obbId = activeResolved.obbBinaryId?.takeIf { it.isNotBlank() }
        val obbName = obbId?.let {
            activeResolved.obbFileName?.takeIf { name -> name.isNotBlank() }
                ?: "main.${activeResolved.versionCode.coerceAtLeast(1L)}.$packageSlug.obb"
        }
        val requiredAssets = extractRequiredAssets(activeResolved, obbId, obbName)

        val downloadedAssetTargets = mutableListOf<File>()
        val extraDownloads = buildList {
            if (obbId != null && obbName != null) {
                add(
                    PlannedDownload(
                        urls = buildCandidateUrls(
                            preferredUri = activeResolved.obbDownloadUri,
                            binaryId = obbId,
                            accessToken = accessToken,
                            preferCanonicalFirst = true,
                        ),
                        target = File(obbDirectory, obbName),
                        displayName = obbName,
                        binaryId = obbId,
                        expectedBytes = activeResolved.obbSizeBytes.coerceAtLeast(0L),
                    )
                )
            }
            requiredAssets.forEach { asset ->
                val fileName = asset.fileName.ifBlank { "${asset.id}.asset" }
                val assetUrls = buildCandidateUrls(
                    preferredUri = asset.uri,
                    binaryId = asset.id,
                    accessToken = accessToken,
                    preferCanonicalFirst = false,
                )
                if (assetUrls.isNotEmpty()) {
                    val assetTarget = File(obbDirectory, fileName)
                    downloadedAssetTargets.add(assetTarget)
                    add(
                        PlannedDownload(
                            urls = assetUrls,
                            target = assetTarget,
                            displayName = fileName,
                            binaryId = asset.id.takeIf { it.isNotBlank() },
                            expectedBytes = asset.sizeBytes.coerceAtLeast(0L),
                        )
                    )
                }
            }
        }

        var remainingExpectedBytes = extraDownloads.sumOf { it.expectedBytes }

        extraDownloads.forEach { item ->
            remainingExpectedBytes = (remainingExpectedBytes - item.expectedBytes).coerceAtLeast(0L)
            var lastFileDownloaded = 0L
            downloadWithUrlFallbacks(
                urls = item.urls,
                target = item.target,
                displayName = item.displayName,
                binaryId = item.binaryId,
            ) { downloaded, reportedTotal ->
                lastFileDownloaded = downloaded
                val effectiveFileTotal = maxOf(
                    downloaded,
                    if (reportedTotal > 0L) reportedTotal else item.expectedBytes,
                )
                val aggregateDownloaded = completedBytes + downloaded
                val aggregateTotal = maxOf(
                    aggregateDownloaded,
                    completedBytes + effectiveFileTotal + remainingExpectedBytes,
                )
                onProgress(DownloadProgress(aggregateDownloaded, aggregateTotal, item.displayName))
            }
            val actualSize = item.target.length().takeIf { it > 0L } ?: lastFileDownloaded
            completedBytes += actualSize
        }

        val downloadedObb = if (obbId != null && obbName != null) File(obbDirectory, obbName) else null

        return DownloadedQuestPackage(
            apkFile = apkFile,
            obbFile = downloadedObb,
            assetFiles = downloadedAssetTargets,
            packageName = activeResolved.packageName,
            versionCode = activeResolved.versionCode,
        )
    }

    private fun postGraphQl(
        accessToken: String,
        docId: String,
        variables: String,
        maxAttempts: Int = 2,
    ): String {
        val encodedToken = URLEncoder.encode(accessToken, StandardCharsets.UTF_8.name())
        val encodedVars = URLEncoder.encode(variables, StandardCharsets.UTF_8.name())
        val formBody = "access_token=$encodedToken&variables=$encodedVars&doc_id=$docId"
        val attempts = maxAttempts.coerceAtLeast(1)

        var lastResponse: MetaHttpResponse? = null
        for (attempt in 1..attempts) {
            if (Thread.currentThread().isInterrupted) {
                throw InterruptedIOException("Meta GraphQL request cancelled.")
            }
            val response = transport.postForm(OCULUS_GRAPHQL_URL, formBody)
            if (response.statusCode in 200..299) {
                return response.body
            }
            lastResponse = response
            val isServerError = response.statusCode in 500..599
            if (!isServerError || attempt == attempts) {
                break
            }
            if (retryDelayMs > 0L) {
                try {
                    Thread.sleep(retryDelayMs)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException("Meta GraphQL request cancelled.").apply { initCause(e) }
                }
            }
        }

        val failed = lastResponse!!
        val detail = extractGraphQlErrorMessage(failed.body)
        val suffix = if (detail != null) ": $detail" else "."
        throw MetaStoreException("Meta GraphQL request failed (HTTP ${failed.statusCode}, doc_id=$docId)$suffix")
    }

    private fun extractGraphQlErrorMessage(body: String): String? {
        if (body.isBlank()) {
            return null
        }
        val parsed = runCatching {
            json.decodeFromString<GraphQlErrorEnvelope>(body)
        }.getOrNull() ?: return null
        val rawMessage = parsed.error?.message?.takeIf { it.isNotBlank() }
            ?: parsed.errors.firstNotNullOfOrNull { it.message.takeIf { msg -> msg.isNotBlank() } }
            ?: return null
        return rawMessage.replace(Regex("\\s+"), " ").trim().take(180)
    }

    private fun mapEntitlementToApp(entry: EntitlementEntry): QuestLibraryApp? {
        val item = entry.item ?: return null
        if (item.id.isBlank()) {
            return null
        }
        val binary = selectBestBinary(item)
        if (!isQuestAndroidApplication(item, binary)) {
            return null
        }

        val title = item.displayName.ifBlank { item.appName }.ifBlank { item.id }
        val baseApp = QuestLibraryApp(
            appId = item.id,
            displayName = title,
            platform = item.platform.ifBlank { binary?.platform ?: "ANDROID_6DOF" },
            coverSquareUrl = item.coverSquareImage?.uri ?: "",
            coverLandscapeUrl = item.coverLandscapeImage?.uri ?: "",
        )
        return if (binary != null) mergeBinaryInfo(baseApp, binary) else baseApp
    }

    private fun isQuestAndroidApplication(item: EntitlementApplication, binary: GraphQlBinary?): Boolean {
        val platformUpper = item.platform.uppercase()
        if (platformUpper.contains("ANDROID")) {
            return true
        }
        if (binary?.typeName?.equals("AndroidBinary", ignoreCase = true) == true) {
            return true
        }
        if (binary?.platform?.uppercase()?.contains("ANDROID") == true) {
            return true
        }
        if (item.supportedHmdPlatforms.any { it.uppercase() in QUEST_HMD_PLATFORMS }) {
            return true
        }
        return false
    }

    private fun selectBestReleaseChannel(item: EntitlementApplication?): GraphQlReleaseChannel? {
        if (item == null) {
            return null
        }
        val viewerDirect = item.viewerReleaseChannel?.takeIf { it.id.isNotBlank() }
        if (viewerDirect != null) {
            return viewerDirect
        }
        val liveDirect = item.liveReleaseChannel?.takeIf { it.id.isNotBlank() }
        if (liveDirect != null) {
            return liveDirect
        }
        val channels = item.releaseChannels?.nodes ?: emptyList()
        return channels.firstOrNull { it.channelName.equals("LIVE", ignoreCase = true) && it.id.isNotBlank() }
            ?: channels.firstOrNull { it.id.isNotBlank() }
    }

    private fun isAndroidOrUnknownBinary(binary: GraphQlBinary): Boolean {
        val typeUpper = binary.typeName.uppercase()
        if (typeUpper.isNotBlank() && typeUpper.contains("PC")) {
            return false
        }
        val platformUpper = binary.platform.uppercase()
        if (platformUpper.isNotBlank() && !platformUpper.contains("ANDROID")) {
            return false
        }
        return true
    }

    private fun selectBestBinary(item: EntitlementApplication?): GraphQlBinary? {
        if (item == null) {
            return null
        }
        val channels = item.releaseChannels?.nodes ?: emptyList()
        val liveChannel = channels.firstOrNull { it.channelName.equals("LIVE", ignoreCase = true) }
        val candidates = buildList {
            item.viewerReleaseChannel?.latestSupportedBinary?.let { add(it) }
            item.latestSupportedBinary?.let { add(it) }
            item.liveReleaseChannel?.latestSupportedBinary?.let { add(it) }
            liveChannel?.latestSupportedBinary?.let { add(it) }
            channels.mapNotNull { it.latestSupportedBinary }.forEach { add(it) }
            item.supportedBinaries?.allBinaries()?.forEach { add(it) }
        }.filter { it.id.isNotBlank() }

        return candidates.firstOrNull { isAndroidOrUnknownBinary(it) }
            ?: candidates.firstOrNull()
    }

    private fun mergeBinaryInfo(app: QuestLibraryApp, binary: GraphQlBinary): QuestLibraryApp {
        val obb = binary.obbBinary
        val assets = extractAssetFiles(binary)
        return app.copy(
            packageName = binary.packageName.ifBlank { app.packageName },
            latestBinaryId = binary.id.ifBlank { app.latestBinaryId },
            versionName = binary.version.ifBlank { app.versionName },
            versionCode = binary.effectiveVersionCode().takeIf { it > 0L } ?: app.versionCode,
            binarySizeBytes = binary.effectiveSizeBytes().takeIf { it > 0L } ?: app.binarySizeBytes,
            binaryDownloadUri = binary.uri.ifBlank { app.binaryDownloadUri },
            obbBinaryId = obb?.id?.takeIf { it.isNotBlank() } ?: app.obbBinaryId,
            obbFileName = obb?.fileName?.takeIf { it.isNotBlank() } ?: app.obbFileName,
            obbSizeBytes = obb?.size?.toLongOrNull()?.takeIf { it > 0L } ?: app.obbSizeBytes,
            obbDownloadUri = obb?.uri?.takeIf { it.isNotBlank() } ?: app.obbDownloadUri,
            assetFiles = if (assets.isNotEmpty()) mergeAssetFiles(app.assetFiles, assets) else app.assetFiles,
        )
    }

    private fun extractAssetFiles(binary: GraphQlBinary): List<QuestAssetFile> {
        val container = binary.assetFiles ?: return emptyList()
        val raw = container.nodes + container.edges.mapNotNull { it.node }
        return raw.mapNotNull { file ->
            if (file.fileName.isBlank() && file.id.isBlank()) {
                null
            } else {
                QuestAssetFile(
                    id = file.id,
                    fileName = file.fileName,
                    uri = file.uri,
                    sizeBytes = file.size.toLongOrNull() ?: 0L,
                    isRequired = file.isRequired,
                )
            }
        }
    }
}
