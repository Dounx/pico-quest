package moe.crx.overport.meta

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class MetaAuthClientTest {
    @Test
    fun validatesTokenFormatsCorrectly() {
        assertTrue(MetaTokenValidator.isValidUserToken("FRLAbc1234567890"))
        assertTrue(MetaTokenValidator.isValidUserToken("OCAbc1234567890"))
        assertFalse(MetaTokenValidator.isValidUserToken(""))
        assertFalse(MetaTokenValidator.isValidUserToken("FRL|12345|secret"))
        assertFalse(MetaTokenValidator.isValidUserToken("FRL%20encoded"))
        assertFalse(MetaTokenValidator.isValidUserToken("OC123456789012345"))
        assertFalse(MetaTokenValidator.isValidUserToken("INVALID_TOKEN"))
    }

    @Test
    fun extractsBlobFromOculusAndIntentCallbackUris() {
        val oculusUri = "oculus://native_sso/callback?token=abc123&blob=blobPayload999"
        assertTrue(MetaTokenValidator.isMetaAuthCallbackUri(oculusUri))
        assertEquals("blobPayload999", MetaTokenValidator.extractBlobFromCallbackUri(oculusUri))

        val intentUri = "intent://link/frl_login?token=req&blob=enc%2Bblob#Intent;scheme=oculus;end"
        assertTrue(MetaTokenValidator.isMetaAuthCallbackUri(intentUri))
        assertEquals("enc+blob", MetaTokenValidator.extractBlobFromCallbackUri(intentUri))

        assertFalse(MetaTokenValidator.isMetaAuthCallbackUri("https://auth.meta.com/login?blob=abc"))
    }

    @Test
    fun executesCompleteNativeSsoFlow() {
        val fakeTransport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return when (url) {
                    MetaAuthClient.WEBVIEW_TOKENS_QUERY_URL -> MetaHttpResponse(
                        200,
                        """{"native_sso_token":"reqToken1","native_sso_etoken":"eToken1"}"""
                    )
                    MetaAuthClient.WEBVIEW_BLOBS_DECRYPT_URL -> MetaHttpResponse(
                        200,
                        """{"access_token":"FRLFirstStageToken","frl_account_id":987654321}"""
                    )
                    MetaAuthClient.META_GRAPHQL_URL -> MetaHttpResponse(
                        200,
                        """{"data":{"xfr_create_profile_token":{"profile_tokens":[{"access_token":"FRLFinalProfileToken"}]}}}"""
                    )
                    else -> MetaHttpResponse(404, "{}")
                }
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(
                    200,
                    """{"data":{"viewer":{"user":{"id":"100200300","alias":"QuestPlayer","profile_photo":{"uri":"https://cdn.example/avatar.png"}}}}}"""
                )
            }
        }

        val client = MetaAuthClient(fakeTransport)
        val start = client.startNativeSsoLogin()
        assertEquals("reqToken1", start.nativeSsoToken)
        assertTrue(start.loginUrl.contains("native_sso_etoken=eToken1"))

        val session = client.completeNativeSsoCallback(
            "oculus://sso?token=ignored&blob=encryptedBlobValue",
            start.nativeSsoToken
        )
        assertEquals("FRLFinalProfileToken", session.accessToken)
        assertEquals("100200300", session.userId)
        assertEquals("QuestPlayer", session.displayName)
        assertEquals("https://cdn.example/avatar.png", session.avatarUrl)
    }

    @Test
    fun rejectsMalformedCallbackWithoutBlob() {
        val client = MetaAuthClient()
        assertThrows(MetaAuthException::class.java) {
            client.completeNativeSsoCallback("oculus://sso?token=only", "reqToken")
        }
    }

    @Test
    fun persistsAndClearsSession(@TempDir tempDir: File) {
        val store = MetaSessionStore(tempDir)
        assertNull(store.load())

        val session = MetaAccountSession(
            accessToken = "FRLStoredToken12345",
            userId = "42",
            displayName = "SpaceUser",
            avatarUrl = "https://cdn.example/u.png",
        )
        store.save(session)

        val loaded = store.load()
        assertNotNull(loaded)
        assertEquals(session.accessToken, loaded!!.accessToken)
        assertEquals(session.displayName, loaded.displayName)

        store.clear()
        assertNull(store.load())
    }
}
