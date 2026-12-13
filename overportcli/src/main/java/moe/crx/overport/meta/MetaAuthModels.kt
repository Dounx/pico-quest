package moe.crx.overport.meta

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MetaLoginSessionStart(
    val nativeSsoToken: String,
    val nativeSsoEtoken: String,
    val loginUrl: String,
)

@Serializable
data class MetaUserProfile(
    val userId: String,
    val displayName: String,
    val avatarUrl: String = "",
)

@Serializable
data class MetaAccountSession(
    val accessToken: String,
    val userId: String,
    val displayName: String,
    val avatarUrl: String = "",
    val savedAtEpochMs: Long = System.currentTimeMillis(),
)

@Serializable
internal data class WebviewTokensQueryRequest(
    @SerialName("access_token")
    val accessToken: String,
)

@Serializable
internal data class WebviewTokensQueryResponse(
    @SerialName("native_sso_token")
    val nativeSsoToken: String = "",
    @SerialName("native_sso_etoken")
    val nativeSsoEtoken: String = "",
)

@Serializable
internal data class WebviewBlobsDecryptRequest(
    @SerialName("access_token")
    val accessToken: String,
    @SerialName("blob")
    val blob: String,
    @SerialName("request_token")
    val requestToken: String,
)

@Serializable
internal data class WebviewBlobsDecryptResponse(
    @SerialName("access_token")
    val accessToken: String = "",
    @SerialName("frl_account_id")
    val frlAccountId: Long = 0,
)

@Serializable
internal data class MetaGraphQlJsonRequest(
    @SerialName("access_token")
    val accessToken: String,
    @SerialName("doc_id")
    val docId: String,
    @SerialName("variables")
    val variables: String,
)

@Serializable
internal data class XfrProfileEnvelope(
    @SerialName("data")
    val data: XfrProfileData? = null,
)

@Serializable
internal data class XfrProfileData(
    @SerialName("xfr_create_profile_token")
    val xfrCreateProfileToken: XfrProfileTokens? = null,
)

@Serializable
internal data class XfrProfileTokens(
    @SerialName("profile_tokens")
    val profileTokens: List<XfrProfileToken> = emptyList(),
)

@Serializable
internal data class XfrProfileToken(
    @SerialName("access_token")
    val accessToken: String = "",
)

@Serializable
internal data class CurrentUserEnvelope(
    @SerialName("data")
    val data: CurrentUserViewer? = null,
)

@Serializable
internal data class CurrentUserViewer(
    @SerialName("viewer")
    val viewer: CurrentUserWrapper? = null,
)

@Serializable
internal data class CurrentUserWrapper(
    @SerialName("user")
    val user: CurrentUserNode? = null,
)

@Serializable
internal data class CurrentUserNode(
    @SerialName("id")
    val id: String = "",
    @SerialName("alias")
    val alias: String = "",
    @SerialName("display_name")
    val displayName: String = "",
    @SerialName("profile_photo")
    val profilePhoto: MetaImageRef? = null,
)

@Serializable
data class MetaImageRef(
    @SerialName("uri")
    val uri: String = "",
)
