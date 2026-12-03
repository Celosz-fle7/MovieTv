package com.nobuzero.stream.data.moviebox

import android.util.Base64
import com.nobuzero.stream.core.api.ProviderHttpException
import com.nobuzero.stream.data.StreamingProvider
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.HomeContent
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.MediaDetail
import com.nobuzero.stream.domain.PagedResult
import com.nobuzero.stream.domain.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 1:1 protocol mirror for MovieBox (`com.community.oneroom`).
 * Implements:
 * - Handshake `/wefeed-mobile-bff/app/config` -> `x-user` session token
 * - `x-tr-signature` HMAC-MD5 Base64 request signing
 * - Home showcase (`/wefeed-mobile-bff/tab-operating?tabId=2&page=1`)
 * - Infinite catalog (`POST /wefeed-mobile-bff/subject-api/list`)
 * - Detail (`/wefeed-mobile-bff/subject-api/get`)
 * - Stream resolution (`/wefeed-mobile-bff/subject-api/play-info`)
 */
class MovieBoxProvider(
    private val primaryHost: String = "https://api4sg.aoneroom.com",
    private val fallbackHost: String = "https://api6.aoneroom.com"
) : StreamingProvider {

    override val providerId: String = "moviebox"

    @Volatile
    private var sessionToken: String? = null

    override suspend fun getHome(): HomeContent = withContext(Dispatchers.IO) {
        ensureSession()
        val body = requestJson("GET", "/wefeed-mobile-bff/tab-operating?tabId=2&page=1")
        val data = body.optJSONObject("data") ?: JSONObject()
        val items = data.optJSONArray("operatingList") ?: JSONArray()

        val allMedia = mutableListOf<Media>()
        for (i in 0 until items.length()) {
            val section = items.optJSONObject(i) ?: continue
            val subjects = section.optJSONArray("subjects") ?: continue
            for (j in 0 until subjects.length()) {
                subjects.optJSONObject(j)?.let { allMedia.add(mapSubjectToMedia(it)) }
            }
        }
        val featured = allMedia.firstOrNull()
        val trending = allMedia.take(15)
        val popular = allMedia.drop(15).take(15).ifEmpty { trending }
        HomeContent(
            featured = featured,
            trending = trending,
            popular = popular
        )
    }

    override suspend fun getCatalog(category: CatalogCategory, cursor: String?): PagedResult<Media> =
        withContext(Dispatchers.IO) {
            ensureSession()
            val page = cursor?.toIntOrNull() ?: 1
            val subjectType = when (category) {
                CatalogCategory.SERIES -> 2
                CatalogCategory.MOVIES -> 1
                else -> 0
            }
            val payload = JSONObject().apply {
                put("page", page)
                put("perPage", 24)
                put("subjectType", subjectType)
                put("sort", "Hottest")
            }.toString()

            val body = requestJson("POST", "/wefeed-mobile-bff/subject-api/list", payload)
            val data = body.optJSONObject("data") ?: JSONObject()
            val list = data.optJSONArray("items") ?: JSONArray()
            val pager = data.optJSONObject("pager")
            val hasMore = pager?.optBoolean("hasMore", false) ?: false

            val mapped = buildList {
                for (i in 0 until list.length()) {
                    list.optJSONObject(i)?.let { add(mapSubjectToMedia(it)) }
                }
            }
            PagedResult(
                items = mapped,
                nextCursor = if (hasMore) (page + 1).toString() else null
            )
        }

    override suspend fun search(query: String, cursor: String?): PagedResult<Media> =
        withContext(Dispatchers.IO) {
            ensureSession()
            val page = cursor?.toIntOrNull() ?: 1
            val payload = JSONObject().apply {
                put("keyword", query)
                put("page", page)
                put("perPage", 24)
            }.toString()

            val body = requestJson("POST", "/wefeed-mobile-bff/subject-api/search", payload)
            val data = body.optJSONObject("data") ?: JSONObject()
            val list = data.optJSONArray("items") ?: JSONArray()
            val pager = data.optJSONObject("pager")
            val hasMore = pager?.optBoolean("hasMore", false) ?: false

            val mapped = buildList {
                for (i in 0 until list.length()) {
                    list.optJSONObject(i)?.let { add(mapSubjectToMedia(it)) }
                }
            }
            PagedResult(
                items = mapped,
                nextCursor = if (hasMore) (page + 1).toString() else null
            )
        }

    override suspend fun getDetail(mediaId: String): MediaDetail = withContext(Dispatchers.IO) {
        ensureSession()
        val body = requestJson("GET", "/wefeed-mobile-bff/subject-api/get?subjectId=$mediaId")
        val subject = body.optJSONObject("data")?.optJSONObject("subject") ?: JSONObject()
        val media = mapSubjectToMedia(subject)
        MediaDetail(
            media = media,
            synopsis = subject.optString("description", "").ifBlank { null },
            genres = subject.optString("genre", "").split(",").mapNotNull { it.trim().ifBlank { null } }
        )
    }

    override suspend fun resolveStream(mediaId: String, episodeId: String?): StreamSource =
        withContext(Dispatchers.IO) {
            ensureSession()
            val (se, ep) = parseSeasonEpisode(episodeId)
            val body = requestJson(
                "GET",
                "/wefeed-mobile-bff/subject-api/play-info?subjectId=$mediaId&se=$se&ep=$ep"
            )
            val data = body.optJSONObject("data") ?: JSONObject()
            val streams = data.optJSONArray("streams") ?: JSONArray()
            val best = streams.optJSONObject(0) ?: JSONObject()
            val url = best.optString("url", "")
            StreamSource(
                url = url,
                quality = best.optString("resolutions", "Auto"),
                format = if (url.contains(".mpd")) "DASH" else "MP4"
            )
        }

    private fun ensureSession() {
        if (!sessionToken.isNullOrBlank()) return
        val conn = openSignedConnection("GET", primaryHost, "/wefeed-mobile-bff/app/config", null)
        try {
            if (conn.responseCode in 200..299) {
                sessionToken = conn.getHeaderField("x-user")?.takeIf { it.isNotBlank() }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun requestJson(method: String, path: String, jsonBody: String? = null): JSONObject {
        val hosts = listOf(primaryHost, fallbackHost)
        var lastError: Throwable? = null
        for (host in hosts) {
            val conn = openSignedConnection(method, host, path, jsonBody)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw ProviderHttpException(code, "MovieBox HTTP $code on $path")
                }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                return JSONObject(text)
            } catch (t: Throwable) {
                lastError = t
            } finally {
                conn.disconnect()
            }
        }
        throw lastError ?: IllegalStateException("MovieBox request failed: $path")
    }

    private fun openSignedConnection(
        method: String,
        host: String,
        path: String,
        jsonBody: String?
    ): HttpURLConnection {
        val timestamp = (System.currentTimeMillis() / 1000L).toString()
        val accept = "application/json"
        val contentType = if (jsonBody != null) "application/json" else ""
        val bodyBytes = jsonBody?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
        val contentLength = if (jsonBody != null) bodyBytes.size.toString() else ""
        val bodyMd5 = if (jsonBody != null) md5Hex(bodyBytes) else ""

        val stringToSign = "$method\n$accept\n$contentType\n$contentLength\n$timestamp\n$bodyMd5\n$path"
        val signature = hmacMd5Base64(stringToSign)

        return (URL("$host$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", accept)
            setRequestProperty("x-tr-signature", signature)
            setRequestProperty("x-tr-timestamp", timestamp)
            sessionToken?.let { setRequestProperty("x-user", it) }
            if (jsonBody != null) {
                setRequestProperty("Content-Type", contentType)
                doOutput = true
                outputStream.use { it.write(bodyBytes) }
            }
        }
    }

    private fun mapSubjectToMedia(obj: JSONObject): Media {
        val id = obj.optString("subjectId", obj.optString("id", ""))
        val title = obj.optString("title", "Untitled")
        val cover = obj.optJSONObject("cover")?.optString("url")
            ?: obj.optString("coverUrl").ifBlank { null }
        val subjectType = obj.optInt("subjectType", 1)
        return Media(
            id = id,
            title = title,
            posterUrl = cover,
            backdropUrl = cover,
            year = obj.optString("releaseDate", "").take(4).toIntOrNull(),
            rating = obj.optDouble("imdbRatingValue", 0.0).takeIf { it > 0.0 }?.toFloat(),
            type = if (subjectType == 2) "series" else "movie"
        )
    }

    private fun parseSeasonEpisode(episodeId: String?): Pair<Int, Int> {
        if (episodeId.isNullOrBlank()) return 0 to 0
        val parts = episodeId.split(":")
        return if (parts.size == 2) {
            (parts[0].toIntOrNull() ?: 0) to (parts[1].toIntOrNull() ?: 0)
        } else {
            1 to (episodeId.toIntOrNull() ?: 1)
        }
    }

    private fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun hmacMd5Base64(data: String): String {
        val secretBytes = Base64.decode(SECRET_B64, Base64.DEFAULT)
        val mac = Mac.getInstance("HmacMD5").apply {
            init(SecretKeySpec(secretBytes, "HmacMD5"))
        }
        return Base64.encodeToString(mac.doFinal(data.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    companion object {
        private const val SECRET_B64 = "76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O"
    }
}
