package com.nobuzero.stream.nativebridge

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class HttpRequestSpec(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val timeoutMs: Int = 20_000
)

class NativeHttpStatusException(
    val statusCode: Int,
    val responseBody: String
) : IOException("HTTP $statusCode")

/**
 * Native-first HTTP bridge supporting GET/POST/PUT/DELETE, custom headers, request body,
 * and strict release-safe HTTPS enforcement with JVM fallback.
 */
class NativeHttpClient(
    private val allowEmulatorHttp: Boolean = false
) {
    private val nativeAvailable: Boolean = runCatching { System.loadLibrary("nobuzero_engine") }.isSuccess

    private external fun nativeRequest(
        method: String,
        url: String,
        headersJson: String,
        body: String,
        timeoutMs: Int,
        allowEmulatorHttp: Boolean
    ): String

    private external fun nativeGet(url: String, bearerToken: String): String

    fun get(url: String, token: String? = null, extraHeaders: Map<String, String> = emptyMap()): String {
        val headers = buildMap {
            putAll(extraHeaders)
            if (!token.isNullOrBlank()) put("Authorization", "Bearer $token")
        }
        return execute(HttpRequestSpec(method = "GET", url = url, headers = headers))
    }

    fun post(url: String, body: String, token: String? = null, extraHeaders: Map<String, String> = emptyMap()): String {
        val headers = buildMap {
            put("Content-Type", "application/json")
            putAll(extraHeaders)
            if (!token.isNullOrBlank()) put("Authorization", "Bearer $token")
        }
        return execute(HttpRequestSpec(method = "POST", url = url, headers = headers, body = body))
    }

    fun execute(spec: HttpRequestSpec): String {
        require(spec.url.startsWith("https://") || (allowEmulatorHttp && spec.url.startsWith("http://10.0.2.2"))) {
            "Only HTTPS URLs are allowed"
        }
        if (nativeAvailable) {
            return try {
                val headersJson = JSONObject(spec.headers).toString()
                nativeRequest(
                    spec.method.uppercase(),
                    spec.url,
                    headersJson,
                    spec.body.orEmpty(),
                    spec.timeoutMs,
                    allowEmulatorHttp
                )
            } catch (_: UnsatisfiedLinkError) {
                httpJvm(spec)
            } catch (io: IOException) {
                throw parseNativeStatusError(io)
            }
        }
        return httpJvm(spec)
    }

    private fun parseNativeStatusError(io: IOException): IOException {
        val msg = io.message ?: return io
        if (msg.startsWith("HTTP_STATUS:")) {
            val parts = msg.split(":", limit = 3)
            val code = parts.getOrNull(1)?.toIntOrNull()
            if (code != null) return NativeHttpStatusException(code, parts.getOrNull(2).orEmpty())
        }
        return io
    }

    private fun httpJvm(spec: HttpRequestSpec): String {
        val connection = (URL(spec.url).openConnection() as HttpURLConnection).apply {
            requestMethod = spec.method.uppercase()
            connectTimeout = spec.timeoutMs.coerceAtMost(15_000)
            readTimeout = spec.timeoutMs
            setRequestProperty("User-Agent", "NOBUZERO-STREAM/1.0")
            spec.headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (!spec.body.isNullOrEmpty()) {
                doOutput = true
                outputStream.use { it.write(spec.body.toByteArray(Charsets.UTF_8)) }
            }
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw NativeHttpStatusException(status, body)
            return body
        } finally {
            connection.disconnect()
        }
    }
}
