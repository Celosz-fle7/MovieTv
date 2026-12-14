package com.nobuzero.stream.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class ResolvedDirectStream(
    val url: String,
    val mimeType: String?,
    val headers: Map<String, String>,
    val backupUrls: List<String> = emptyList()
)

/**
 * Direct HTTP resolver for the 2Embed/VidSrc chain seen in the FlixVision
 * (`com.netflix.sv1`) memory dump. The embed page exposes a signed session,
 * `/pl/api.php?a=sources` lists mirrors, `?a=race` returns candidate media
 * URLs, and the first valid HLS playlist is returned without a WebView.
 */
class VidsrcBuzzStreamResolver(
    private val baseUrl: String = "https://vidsrc.buzz",
    private val cacheTtlMs: Long = 4 * 60_000L
) {
    private val cache = ConcurrentHashMap<String, Pair<Long, ResolvedDirectStream>>()

    suspend fun resolve(mediaId: String, episodeId: String?): ResolvedDirectStream? =
        withContext(Dispatchers.IO) {
            val (kind, tmdbId) = parseMediaId(mediaId)
            val (season, episode) = parseEpisode(episodeId)
            val key = "$kind:$tmdbId:$season:$episode"
            val now = System.currentTimeMillis()
            cache[key]?.let { (expiresAt, cached) ->
                if (now < expiresAt) return@withContext cached
                cache.remove(key)
            }

            val resolved = runCatching { resolveUncached(kind, tmdbId, season, episode) }
                .getOrNull()
                ?: return@withContext null
            cache[key] = (System.currentTimeMillis() + cacheTtlMs) to resolved
            resolved
        }

    private fun resolveUncached(
        kind: String,
        tmdbId: String,
        season: Int,
        episode: Int
    ): ResolvedDirectStream? {
        val embedPath = if (kind == "movie") {
            "/embed/movie/$tmdbId"
        } else {
            "/embed/tv/$tmdbId/$season/$episode"
        }
        val html = httpGet("$baseUrl$embedPath", readLimit = 160_000) ?: return null
        val sessionJson = Q_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return null
        val session = runCatching { JSONObject(sessionJson) }.getOrNull() ?: return null

        val mediaType = session.optString("type", kind).ifBlank { kind }
        val imdbId = session.optString("id")
        val token = session.optString("t")
        if (imdbId.isBlank() || token.isBlank()) return null

        val sourceSeason = session.optInt("s", season).coerceAtLeast(0)
        val sourceEpisode = session.optInt("e", episode).coerceAtLeast(0)
        val query = buildString {
            append("type=").append(encode(mediaType))
            append("&id=").append(encode(imdbId))
            append("&s=").append(sourceSeason)
            append("&e=").append(sourceEpisode)
            append("&t=").append(encode(token))
        }

        val sourcesBody = httpGet("$baseUrl/pl/api.php?a=sources&$query") ?: return null
        val servers = runCatching { JSONObject(sourcesBody).optJSONArray("servers") }.getOrNull()
            ?: return null
        val refs = buildList {
            for (i in 0 until servers.length()) {
                val ref = servers.optJSONObject(i)?.optString("ref").orEmpty()
                if (ref.isNotBlank()) add(ref)
                if (size >= MAX_RACE_MIRRORS) break
            }
        }
        if (refs.isEmpty()) return null

        val playable = mutableListOf<String>()
        val playLimit = refs.size.coerceAtMost(MAX_PLAY_ATTEMPTS)
        for (i in 0 until playLimit) {
            val playUrl = "$baseUrl/pl/api.php?a=play&ref=${encode(refs[i])}&t=${encode(token)}"
            val playBody = httpGet(playUrl) ?: continue
            val rawUrl = runCatching { JSONObject(playBody).optString("url") }.getOrNull().orEmpty()
            val absolute = absoluteUrl(rawUrl) ?: continue
            if (isPlayable(absolute)) {
                playable.add(absolute)
                break
            }
        }

        if (playable.isEmpty()) {
            val raceUrl = "$baseUrl/pl/api.php?a=race&refs=${encode(refs.joinToString(","))}"
            val raceBody = httpGet(raceUrl) ?: return null
            val candidates = runCatching { JSONObject(raceBody).optJSONArray("cands") }.getOrNull()
                ?: return null
            for (i in 0 until candidates.length()) {
                val candidate = candidates.optJSONObject(i) ?: continue
                val absolute = absoluteUrl(candidate.optString("url")) ?: continue
                if (isPlayable(absolute) && absolute !in playable) playable.add(absolute)
                if (playable.size >= MAX_BACKUP_URLS + 1) break
            }
        }

        val primary = playable.firstOrNull() ?: return null
        return ResolvedDirectStream(
            url = primary,
            mimeType = mediaMimeType(primary),
            headers = streamHeaders(),
            backupUrls = playable.drop(1)
        )
    }

    private fun absoluteUrl(rawUrl: String): String? {
        val value = rawUrl.trim()
        if (value.isBlank() || value == "null") return null
        if (value.startsWith("http://") || value.startsWith("https://")) return value
        return baseUrl + if (value.startsWith("/")) value else "/$value"
    }

    private fun isPlayable(url: String): Boolean {
        if (!url.startsWith("http")) return false
        if (url.substringBefore('?').lowercase().endsWith(".mp4")) return true
        val prefix = httpGet(url, readLimit = 4_096) ?: return false
        return prefix.contains("#EXTM3U")
    }

    private fun mediaMimeType(url: String): String? {
        val clean = url.substringBefore('?').lowercase()
        return when {
            clean.endsWith(".m3u8") || clean.contains("/_stream") -> "application/x-mpegURL"
            clean.endsWith(".mp4") -> "video/mp4"
            else -> "application/x-mpegURL"
        }
    }

    private fun streamHeaders(): Map<String, String> = mapOf(
        "User-Agent" to USER_AGENT,
        "Referer" to "$baseUrl/",
        "Origin" to baseUrl,
        "Accept" to "*/*"
    )

    private fun httpGet(url: String, readLimit: Int = 1_000_000): String? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", EMBED_REFERER)
            setRequestProperty("Origin", baseUrl)
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) return null
            connection.inputStream.bufferedReader().use { reader ->
                val out = StringBuilder()
                val buffer = CharArray(4_096)
                var total = 0
                while (total < readLimit) {
                    val count = reader.read(buffer, 0, minOf(buffer.size, readLimit - total))
                    if (count < 0) break
                    out.append(buffer, 0, count)
                    total += count
                }
                out.toString()
            }
        } catch (_: Throwable) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun parseMediaId(mediaId: String): Pair<String, String> = when {
        mediaId.startsWith("movie:") -> "movie" to mediaId.removePrefix("movie:")
        mediaId.startsWith("tv:") -> "tv" to mediaId.removePrefix("tv:")
        else -> "tv" to mediaId
    }

    private fun parseEpisode(episodeId: String?): Pair<Int, Int> {
        if (episodeId.isNullOrBlank()) return 1 to 1
        val parts = episodeId.lowercase().split("x", ":", "-")
        val season = parts.getOrNull(0)?.filter { it.isDigit() }?.toIntOrNull() ?: 1
        val episode = parts.getOrNull(1)?.filter { it.isDigit() }?.toIntOrNull() ?: 1
        return season.coerceAtLeast(1) to episode.coerceAtLeast(1)
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        private const val MAX_RACE_MIRRORS = 6
        private const val MAX_PLAY_ATTEMPTS = 4
        private const val MAX_BACKUP_URLS = 2
        private const val EMBED_REFERER = "https://www.2embed.cc/"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        private val Q_REGEX = Regex("var Q\\s*=\\s*(\\{.*?\\});", RegexOption.DOT_MATCHES_ALL)
    }
}
