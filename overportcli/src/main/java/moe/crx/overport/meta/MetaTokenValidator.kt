package moe.crx.overport.meta

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

object MetaTokenValidator {
    private val STORE_TOKEN_PATTERN = Regex("OC[0-9]{15}")

    fun validateUserToken(rawToken: String): String? {
        val token = rawToken.trim()
        if (token.isEmpty()) {
            return "Access token cannot be empty."
        }
        if (token.contains("%")) {
            return "Token appears URL-encoded. Copy the raw token value instead."
        }
        if (!token.startsWith("FRL") && !token.startsWith("OC")) {
            return "Token must start with FRL or OC."
        }
        if (token.contains("|")) {
            return "Application tokens containing '|' are not user tokens."
        }
        if (STORE_TOKEN_PATTERN.matches(token)) {
            return "Invalid store token format."
        }
        return null
    }

    fun isValidUserToken(rawToken: String): Boolean {
        return validateUserToken(rawToken) == null
    }

    fun extractBlobFromCallbackUri(uri: String): String? {
        val cleaned = uri.substringBefore("#Intent;")
        val queryStart = cleaned.indexOf('?')
        if (queryStart < 0 || queryStart == cleaned.length - 1) {
            return null
        }
        val query = cleaned.substring(queryStart + 1)
        query.split('&').forEach { pair ->
            val eqIndex = pair.indexOf('=')
            if (eqIndex > 0) {
                val key = pair.substring(0, eqIndex)
                val value = pair.substring(eqIndex + 1)
                if (key == "blob" && value.isNotBlank()) {
                    return runCatching {
                        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
                    }.getOrDefault(value)
                }
            }
        }
        return null
    }

    fun isMetaAuthCallbackUri(uri: String): Boolean {
        val lower = uri.lowercase()
        val hasScheme = lower.startsWith("oculus://") || lower.startsWith("intent://") || lower.startsWith("meta://")
        return hasScheme && extractBlobFromCallbackUri(uri) != null
    }
}
