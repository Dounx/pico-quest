package moe.crx.overport.meta

import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.StandardCharsets

interface MetaHttpTransport {
    fun postJson(url: String, jsonBody: String, headers: Map<String, String> = emptyMap()): MetaHttpResponse
    fun postForm(url: String, formBody: String, headers: Map<String, String> = emptyMap()): MetaHttpResponse
}

data class MetaHttpResponse(
    val statusCode: Int,
    val body: String,
)

class DefaultMetaHttpTransport(
    private val connectTimeoutMs: Int = 15000,
    private val readTimeoutMs: Int = 30000,
) : MetaHttpTransport {
    override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
        return post(url, jsonBody, "application/json; charset=utf-8", headers)
    }

    override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
        return post(url, formBody, "application/x-www-form-urlencoded; charset=utf-8", headers)
    }

    private fun post(
        url: String,
        body: String,
        contentType: String,
        headers: Map<String, String>,
    ): MetaHttpResponse {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", contentType)
            connection.setRequestProperty("User-Agent", "OculusGraphQLApiLib/1.0")
            headers.forEach { (key, value) ->
                connection.setRequestProperty(key, value)
            }

            OutputStreamWriter(connection.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(body)
            }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else (connection.errorStream ?: connection.inputStream)
            val responseBody = stream?.use { it.readBytes().toString(StandardCharsets.UTF_8) } ?: ""
            MetaHttpResponse(status, responseBody)
        } finally {
            connection.disconnect()
        }
    }
}
