package moe.crx.overport.meta

import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class MetaAuthException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class MetaAuthClient(
    private val transport: MetaHttpTransport = DefaultMetaHttpTransport(),
) {
    companion object {
        const val OCULUS_CLIENT_TOKEN = "FRL|512466987071624|01d4a1f7fd0682aea7ee8ae987704d63"
        const val NATIVE_APP_ID = "512466987071624"
        const val OCULUS_HORIZON_APP_ID = "1582076955407037"
        const val WEBVIEW_TOKENS_QUERY_URL = "https://meta.graph.meta.com/webview_tokens_query"
        const val WEBVIEW_BLOBS_DECRYPT_URL = "https://meta.graph.meta.com/webview_blobs_decrypt"
        const val META_GRAPHQL_URL = "https://meta.graph.meta.com/graphql"
        const val OCULUS_GRAPHQL_URL = "https://graph.oculus.com/graphql"
        const val DOC_ID_XFR_PROFILE_TOKEN = "5787825127910775"
        const val DOC_ID_CURRENT_USER = "4149322231793299"

        private val json = Json { ignoreUnknownKeys = true }
    }

    fun startNativeSsoLogin(): MetaLoginSessionStart {
        val payload = json.encodeToString(WebviewTokensQueryRequest(OCULUS_CLIENT_TOKEN))
        val response = transport.postJson(WEBVIEW_TOKENS_QUERY_URL, payload)
        if (response.statusCode !in 200..299) {
            throw MetaAuthException("Failed to initialize Meta SSO login (HTTP ${response.statusCode}).")
        }

        val parsed = runCatching {
            json.decodeFromString<WebviewTokensQueryResponse>(response.body)
        }.getOrElse {
            throw MetaAuthException("Failed to parse Meta SSO initialization response.", it)
        }

        if (parsed.nativeSsoToken.isBlank() || parsed.nativeSsoEtoken.isBlank()) {
            throw MetaAuthException("Meta SSO response did not contain login tokens.")
        }

        val encodedEtoken = URLEncoder.encode(parsed.nativeSsoEtoken, StandardCharsets.UTF_8.name())
        val loginUrl = "https://auth.meta.com/native_sso/confirm?native_app_id=$NATIVE_APP_ID&native_sso_etoken=$encodedEtoken&utm_source=skyline_splash"
        return MetaLoginSessionStart(
            nativeSsoToken = parsed.nativeSsoToken,
            nativeSsoEtoken = parsed.nativeSsoEtoken,
            loginUrl = loginUrl,
        )
    }

    fun completeNativeSsoCallback(callbackUri: String, requestToken: String): MetaAccountSession {
        val blob = MetaTokenValidator.extractBlobFromCallbackUri(callbackUri)
            ?: throw MetaAuthException("Meta SSO callback URI does not contain a valid blob parameter.")

        val decryptPayload = json.encodeToString(
            WebviewBlobsDecryptRequest(
                accessToken = OCULUS_CLIENT_TOKEN,
                blob = blob,
                requestToken = requestToken,
            )
        )
        val decryptResponse = transport.postJson(WEBVIEW_BLOBS_DECRYPT_URL, decryptPayload)
        if (decryptResponse.statusCode !in 200..299) {
            throw MetaAuthException("Failed to decrypt Meta SSO login blob (HTTP ${decryptResponse.statusCode}).")
        }

        val decrypted = runCatching {
            json.decodeFromString<WebviewBlobsDecryptResponse>(decryptResponse.body)
        }.getOrElse {
            throw MetaAuthException("Failed to parse decrypted Meta SSO response.", it)
        }

        if (decrypted.accessToken.isBlank()) {
            throw MetaAuthException("Decrypted Meta SSO response contained no access token.")
        }

        val finalToken = exchangeForProfileToken(decrypted.accessToken)
        return loginWithToken(finalToken, fallbackUserId = decrypted.frlAccountId.takeIf { it > 0 }?.toString())
    }

    fun exchangeForProfileToken(firstStageToken: String): String {
        val requestPayload = json.encodeToString(
            MetaGraphQlJsonRequest(
                accessToken = firstStageToken,
                docId = DOC_ID_XFR_PROFILE_TOKEN,
                variables = "{\"app_id\":\"$OCULUS_HORIZON_APP_ID\"}",
            )
        )
        val response = transport.postJson(META_GRAPHQL_URL, requestPayload)
        if (response.statusCode !in 200..299) {
            throw MetaAuthException("Failed to exchange Meta profile token (HTTP ${response.statusCode}).")
        }

        val parsed = runCatching {
            json.decodeFromString<XfrProfileEnvelope>(response.body)
        }.getOrElse {
            throw MetaAuthException("Failed to parse Meta profile token response.", it)
        }

        val profileToken = parsed.data?.xfrCreateProfileToken?.profileTokens?.firstOrNull()?.accessToken
        if (profileToken.isNullOrBlank()) {
            throw MetaAuthException("Meta profile token response did not include an access token.")
        }
        return profileToken
    }

    fun loginWithToken(rawToken: String, fallbackUserId: String? = null): MetaAccountSession {
        val token = rawToken.trim()
        val validationError = MetaTokenValidator.validateUserToken(token)
        if (validationError != null) {
            throw MetaAuthException(validationError)
        }

        val profile = runCatching { fetchCurrentUser(token) }.getOrNull()
        val userId = profile?.userId?.takeIf { it.isNotBlank() } ?: fallbackUserId ?: "meta_user"
        val displayName = profile?.displayName?.takeIf { it.isNotBlank() } ?: "Meta Account"
        val avatarUrl = profile?.avatarUrl ?: ""

        return MetaAccountSession(
            accessToken = token,
            userId = userId,
            displayName = displayName,
            avatarUrl = avatarUrl,
            savedAtEpochMs = System.currentTimeMillis(),
        )
    }

    fun fetchCurrentUser(accessToken: String): MetaUserProfile {
        val encodedToken = URLEncoder.encode(accessToken, StandardCharsets.UTF_8.name())
        val formBody = "access_token=$encodedToken&variables=%7B%7D&doc_id=$DOC_ID_CURRENT_USER"
        val response = transport.postForm(OCULUS_GRAPHQL_URL, formBody)
        if (response.statusCode !in 200..299) {
            throw MetaAuthException("Failed to query Meta user profile (HTTP ${response.statusCode}).")
        }

        val parsed = runCatching {
            json.decodeFromString<CurrentUserEnvelope>(response.body)
        }.getOrElse {
            throw MetaAuthException("Failed to parse Meta user profile response.", it)
        }

        val user = parsed.data?.viewer?.user
            ?: throw MetaAuthException("Invalid or expired Meta access token.")

        val name = user.displayName.ifBlank { user.alias }.ifBlank { "Meta User" }
        return MetaUserProfile(
            userId = user.id,
            displayName = name,
            avatarUrl = user.profilePhoto?.uri ?: "",
        )
    }
}
