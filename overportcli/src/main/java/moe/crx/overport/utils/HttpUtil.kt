package moe.crx.overport.utils

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

object HttpUtil {
    fun download(url: String, timeout: Int = 10_000): ByteArray {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = timeout.coerceIn(5_000, 15_000)
            connection.readTimeout = timeout
            connection.instanceFollowRedirects = true
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                val errorText = connection.errorStream?.use {
                    it.readBytes().toString(Charsets.UTF_8).take(256)
                }?.ifBlank { null }
                throw IOException("HTTP $statusCode while downloading $url${errorText?.let { ": $it" } ?: ""}")
            }
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
}