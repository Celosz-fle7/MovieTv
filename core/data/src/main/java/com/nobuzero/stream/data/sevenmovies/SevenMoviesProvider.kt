package com.nobuzero.stream.data.sevenmovies

import com.nobuzero.stream.core.api.ProviderHttpException
import com.nobuzero.stream.data.StreamingProvider
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.Episode
import com.nobuzero.stream.domain.HomeContent
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.MediaDetail
import com.nobuzero.stream.domain.PagedResult
import com.nobuzero.stream.domain.Season
import com.nobuzero.stream.domain.StreamSource
import com.nobuzero.stream.domain.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 1:1 protocol mirror for 7MOVIE (`com.bandel.app` -> `7movies.ws` + `embed.vidrift.net`).
 *
 * Implements:
 * - Catalog & pagination via `/api/tmdb?path=<endpoint>&page={p}`
 * - Playback JWT token via `POST https://7movies.ws/api/playback-token`
 * - Player boot & `cinrift_playback_session` cookie via `https://embed.vidrift.net/api/boot/...`
 * - Fast-path HLS (`meta.evionUrl` / `bigbangUrl` / `vexonUrl`) + fallback `/api/source/...`
 * - Multi-language WebVTT subtitles (`shell.subtitles[]`, Indonesian prioritized)
 */
class SevenMoviesProvider(
    private val webHost: String = "https://7movies.ws",
    private val playerHost: String = "https://embed.vidrift.net"
) : StreamingProvider {

    override val providerId: String = "7movies"

    override suspend fun getHome(): HomeContent = withContext(Dispatchers.IO) {
        val nowPlayingResp = fetchTmdbList("/movie/now_playing", page = 1, forcedType = "movie")
        val popularResp = fetchTmdbList("/movie/popular", page = 1, forcedType = "movie")
        val tvResp = fetchTmdbList("/tv/popular", page = 1, forcedType = "series")

        val featured = nowPlayingResp.items.firstOrNull() ?: tvResp.items.firstOrNull()
        val trending = nowPlayingResp.items.ifEmpty { popularResp.items }
        val popular = (tvResp.items.take(10) + popularResp.items.take(10))
            .distinctBy { it.id }
            .ifEmpty { trending }

        HomeContent(
            featured = featured,
            trending = trending,
            popular = popular
        )
    }

    override suspend fun getTrending(): List<Media> = withContext(Dispatchers.IO) {
        fetchTmdbList("/movie/now_playing", page = 1, forcedType = "movie").items
    }

    override suspend fun getPopular(): List<Media> = withContext(Dispatchers.IO) {
        fetchTmdbList("/tv/popular", page = 1, forcedType = "series").items
    }

    override suspend fun getCatalog(category: CatalogCategory, cursor: String?): PagedResult<Media> =
        withContext(Dispatchers.IO) {
            if (cursor != null && cursor.startsWith("genre:")) {
                val parts = cursor.removePrefix("genre:").split(":")
                val genreId = parts[0]
                val page = parts.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val isTv = category == CatalogCategory.SERIES
                val endpoint = if (isTv) "/discover/tv&with_genres=$genreId" else "/discover/movie&with_genres=$genreId"
                val forcedType = if (isTv) "series" else "movie"
                val res = fetchTmdbList(endpoint, page, forcedType)
                return@withContext res.copy(
                    nextCursor = if (res.hasMore) "genre:$genreId:${page + 1}" else null
                )
            }
            val page = cursor?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            when (category) {
                CatalogCategory.DISCOVER -> fetchTmdbList("/movie/now_playing", page, forcedType = "movie")
                CatalogCategory.MOVIES -> fetchTmdbList("/discover/movie", page, forcedType = "movie")
                CatalogCategory.SERIES -> fetchTmdbList("/discover/tv", page, forcedType = "series")
            }
        }

    override suspend fun search(query: String, cursor: String?): PagedResult<Media> =
        withContext(Dispatchers.IO) {
            val q = query.trim().lowercase()
            if (q.isBlank()) return@withContext PagedResult(emptyList(), nextCursor = null, hasMore = false)
            val page = cursor?.toIntOrNull()?.coerceAtLeast(1) ?: 1

            // 7movies.ws /api/tmdb whitelist returns 400 on /search/*, so query across allowed catalog pages.
            val pool = buildList {
                addAll(fetchTmdbList("/trending/movie/week", page, "movie").items)
                addAll(fetchTmdbList("/trending/tv/week", page, "series").items)
                addAll(fetchTmdbList("/movie/popular", page, "movie").items)
                addAll(fetchTmdbList("/tv/popular", page, "series").items)
            }.distinctBy { it.id }

            val matched = pool.filter {
                it.title.lowercase().contains(q) || it.overview.lowercase().contains(q)
            }
            PagedResult(
                items = matched,
                nextCursor = if (page < 3 && matched.isEmpty()) (page + 1).toString() else null,
                hasMore = page < 3 && matched.isEmpty()
            )
        }

    override suspend fun getDetail(mediaId: String): MediaDetail = withContext(Dispatchers.IO) {
        val (type, tmdbId) = parseMediaId(mediaId)
        val tmdbPath = if (type == "series") "/tv/$tmdbId" else "/movie/$tmdbId"
        val detailJson = getJson("$webHost/api/tmdb?path=$tmdbPath", referer = "$webHost/")

        val media = mapTmdbItemToMedia(detailJson, forcedType = type)
        val genresArr = detailJson.optJSONArray("genres") ?: JSONArray()
        val genres = buildList {
            for (i in 0 until genresArr.length()) {
                val name = genresArr.optJSONObject(i)?.optString("name").orEmpty()
                if (name.isNotBlank()) add(name)
            }
        }

        val seasons = if (type == "series") {
            fetchTvSeasons(tmdbId, detailJson.optJSONArray("seasons"))
        } else {
            emptyList()
        }

        MediaDetail(
            media = media,
            genres = genres,
            seasons = seasons,
            related = emptyList()
        )
    }

    override suspend fun resolveStream(mediaId: String, episodeId: String?): StreamSource =
        withContext(Dispatchers.IO) {
            val (type, tmdbId) = parseMediaId(mediaId)
            val isTv = type == "series"
            val (season, episode) = parseSeasonEpisode(episodeId, isTv)

            val tokenPayload = JSONObject().apply {
                put("tmdbId", tmdbId.toIntOrNull() ?: tmdbId)
                put("type", if (isTv) "tv" else "movie")
                if (isTv) {
                    put("season", season)
                    put("episode", episode)
                }
            }
            val watchReferer = if (isTv) {
                "$webHost/tv/$tmdbId/watch?season=$season&episode=$episode"
            } else {
                "$webHost/movie/$tmdbId/watch"
            }
            val tokenResp = postJson(
                url = "$webHost/api/playback-token",
                body = tokenPayload.toString(),
                origin = webHost,
                referer = watchReferer
            )
            val token = tokenResp.optString("token")
            if (token.isBlank()) {
                throw ProviderHttpException(403, "7movies playback token missing")
            }
            val expiresAt = tokenResp.optLong("expiresAt", 0L).takeIf { it > 0L }

            val bootUrl = if (isTv) {
                "$playerHost/api/boot/tv/$tmdbId/$season/$episode" +
                    "?type=tv&id=$tmdbId&season=$season&episode=$episode" +
                    "&source=0&provider=&waitForGrant=1&attempt=0&shell=1&token=$token"
            } else {
                "$playerHost/api/boot/movie/$tmdbId" +
                    "?type=movie&id=$tmdbId&source=0&provider=&waitForGrant=1&attempt=0&shell=1&token=$token"
            }

            val (bootJson, sessionCookie) = getJsonWithCookie(
                url = bootUrl,
                origin = playerHost,
                referer = "$playerHost/embed2/play"
            )

            val meta = bootJson.optJSONObject("meta") ?: JSONObject()
            val subtitles = parseSubtitles(bootJson.optJSONObject("shell")?.optJSONArray("subtitles"))

            val candidates = mutableListOf<String>()
            listOf("evionUrl", "bigbangUrl", "vexonUrl", "selfhostUrl").forEach { key ->
                val v = meta.optString(key, "").trim()
                if (v.startsWith("http")) candidates.add(v)
            }

            if (candidates.isEmpty()) {
                for (prov in listOf("", "orion", "evion")) {
                    val sourceUrl = if (isTv) {
                        "$playerHost/api/source/tv/$tmdbId/$season/$episode?token=$token&provider=$prov&parent=embed.vidrift.net"
                    } else {
                        "$playerHost/api/source/movie/$tmdbId?token=$token&provider=$prov&parent=embed.vidrift.net"
                    }
                    val sourceJson = runCatching {
                        getJsonWithCookie(
                            url = sourceUrl,
                            origin = playerHost,
                            referer = "$playerHost/embed2/play",
                            cookieHeader = sessionCookie
                        ).first
                    }.getOrNull() ?: continue
                    val streams = sourceJson.optJSONArray("streams") ?: continue
                    for (i in 0 until streams.length()) {
                        val s = streams.optJSONObject(i) ?: continue
                        val rawUrl = s.optString("url", "").ifBlank { s.optString("proxyUrl", "") }
                        if (rawUrl.isNotBlank()) {
                            candidates.add(absolutizePlayerUrl(rawUrl))
                        }
                    }
                    if (candidates.isNotEmpty()) break
                }
            }

            val primaryUrl = candidates.firstOrNull().orEmpty()
            if (primaryUrl.isBlank()) {
                throw ProviderHttpException(404, "No playable stream found for $mediaId")
            }

            val streamHeaders = buildMap {
                put("User-Agent", USER_AGENT)
                put("Referer", "$playerHost/")
                put("Origin", playerHost)
                sessionCookie?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
            }
            val resolvedMime = when {
                primaryUrl.contains(".mp4", ignoreCase = true) -> "video/mp4"
                primaryUrl.contains(".m3u8", ignoreCase = true) ||
                    primaryUrl.contains("/proxy/hls", ignoreCase = true) ||
                    primaryUrl.contains("/orion/", ignoreCase = true) -> "application/x-mpegURL"
                else -> null
            }
            StreamSource(
                url = primaryUrl,
                mimeType = resolvedMime,
                headers = streamHeaders,
                backupUrls = candidates.drop(1),
                subtitles = subtitles,
                expiresAtEpochMs = expiresAt
            )
        }

    private fun fetchTmdbList(tmdbPath: String, page: Int, forcedType: String): PagedResult<Media> {
        val url = "$webHost/api/tmdb?path=$tmdbPath&page=$page"
        val json = getJson(url, referer = "$webHost/")
        val results = json.optJSONArray("results") ?: JSONArray()
        val totalPages = json.optInt("total_pages", page)
        val items = buildList {
            for (i in 0 until results.length()) {
                results.optJSONObject(i)?.let { add(mapTmdbItemToMedia(it, forcedType)) }
            }
        }
        val hasMore = page < totalPages && items.isNotEmpty()
        return PagedResult(
            items = items,
            nextCursor = if (hasMore) (page + 1).toString() else null,
            hasMore = hasMore
        )
    }

    private fun fetchTvSeasons(tmdbId: String, tmdbSeasons: JSONArray?): List<Season> {
        val seasonNumbers = mutableListOf<Int>()
        if (tmdbSeasons != null) {
            for (i in 0 until tmdbSeasons.length()) {
                val num = tmdbSeasons.optJSONObject(i)?.optInt("season_number", 0) ?: 0
                if (num > 0) seasonNumbers.add(num)
            }
        }
        if (seasonNumbers.isEmpty()) seasonNumbers.add(1)

        return seasonNumbers.map { seasonNum ->
            val episodes = runCatching {
                val epJson = getJson("$playerHost/api/episodes/$tmdbId/$seasonNum?v=2", referer = "$playerHost/")
                val arr = epJson.optJSONArray("episodes") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val e = arr.optJSONObject(i) ?: continue
                        val epNum = e.optInt("episode", i + 1)
                        val runtimeMin = e.optLong("runtime", 0L)
                        add(
                            Episode(
                                id = "$seasonNum:$epNum",
                                seasonNumber = seasonNum,
                                episodeNumber = epNum,
                                title = e.optString("name", "Episode $epNum"),
                                overview = e.optString("overview", ""),
                                durationSeconds = runtimeMin.takeIf { it > 0L }?.times(60L),
                                thumbnailUrl = e.optString("still", "").ifBlank { null }
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())

            Season(
                seasonNumber = seasonNum,
                title = "Season $seasonNum",
                episodes = episodes
            )
        }
    }

    private fun parseSubtitles(arr: JSONArray?): List<SubtitleTrack> {
        if (arr == null) return emptyList()
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val code = obj.optString("code", "")
                val label = obj.optString("label", code)
                val lang = obj.optString("lang", "").ifBlank {
                    if (label.contains("indonesian", ignoreCase = true)) "id" else code
                }
                val rawUrl = obj.optString("url", "")
                if (rawUrl.isNotBlank()) {
                    add(
                        SubtitleTrack(
                            id = code.ifBlank { "sub_$i" },
                            label = label,
                            languageCode = lang,
                            url = absolutizePlayerUrl(rawUrl),
                            mimeType = "text/vtt"
                        )
                    )
                }
            }
        }
        return parsed.sortedByDescending { it.label.contains("indonesian", ignoreCase = true) }
    }

    private fun mapTmdbItemToMedia(obj: JSONObject, forcedType: String): Media {
        val rawId = obj.optInt("id", 0).takeIf { it > 0 }?.toString() ?: obj.optString("id", "")
        val mediaType = when {
            forcedType == "series" -> "series"
            obj.has("first_air_date") || obj.has("name") && !obj.has("title") -> "series"
            else -> "movie"
        }
        val prefixedId = if (mediaType == "series") "tv:$rawId" else "movie:$rawId"
        val title = obj.optString("title").ifBlank { obj.optString("name", "Untitled") }
        val posterPath = obj.optString("poster_path", "").takeIf { it.isNotBlank() && it != "null" }
        val backdropPath = obj.optString("backdrop_path", "").takeIf { it.isNotBlank() && it != "null" }
        val dateStr = obj.optString("release_date").ifBlank { obj.optString("first_air_date", "") }

        return Media(
            id = prefixedId,
            title = title,
            posterUrl = posterPath?.let { "$TMDB_IMAGE_BASE/w500$it" },
            backdropUrl = (backdropPath ?: posterPath)?.let { "$TMDB_IMAGE_BASE/w1280$it" },
            overview = obj.optString("overview", ""),
            rating = obj.optDouble("vote_average", 0.0).takeIf { it > 0.0 },
            year = dateStr.take(4).toIntOrNull(),
            type = mediaType
        )
    }

    private fun parseMediaId(mediaId: String): Pair<String, String> {
        val trimmed = mediaId.trim()
        return when {
            trimmed.startsWith("tv:") -> "series" to trimmed.removePrefix("tv:")
            trimmed.startsWith("series:") -> "series" to trimmed.removePrefix("series:")
            trimmed.startsWith("movie:") -> "movie" to trimmed.removePrefix("movie:")
            else -> "movie" to trimmed
        }
    }

    private fun parseSeasonEpisode(episodeId: String?, isTv: Boolean): Pair<Int, Int> {
        if (!isTv) return 0 to 0
        if (episodeId.isNullOrBlank()) return 1 to 1
        val parts = episodeId.split(":")
        return if (parts.size == 2) {
            (parts[0].toIntOrNull() ?: 1) to (parts[1].toIntOrNull() ?: 1)
        } else {
            1 to (episodeId.toIntOrNull() ?: 1)
        }
    }

    private fun absolutizePlayerUrl(url: String): String =
        if (url.startsWith("http")) url else "$playerHost/${url.trimStart('/')}"

    private fun getJson(url: String, referer: String): JSONObject =
        getJsonWithCookie(url, origin = null, referer = referer).first

    private fun getJsonWithCookie(
        url: String,
        origin: String?,
        referer: String,
        cookieHeader: String? = null
    ): Pair<JSONObject, String?> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", referer)
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Language", ACCEPT_LANGUAGE)
            origin?.let { setRequestProperty("Origin", it) }
            setRequestProperty("Sec-Fetch-Site", "same-origin")
            setRequestProperty("Sec-Fetch-Mode", "cors")
            setRequestProperty("Sec-Fetch-Dest", "empty")
            cookieHeader?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Cookie", it) }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw ProviderHttpException(code, "7movies HTTP $code on $url")
            }
            val cookies = conn.headerFields["Set-Cookie"]
                ?.mapNotNull { it.substringBefore(";").trim().takeIf { c -> c.isNotBlank() } }
                ?.joinToString("; ")
                ?.takeIf { it.isNotBlank() }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(text) to cookies
        } finally {
            conn.disconnect()
        }
    }

    private fun postJson(
        url: String,
        body: String,
        origin: String,
        referer: String
    ): JSONObject {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Origin", origin)
            setRequestProperty("Referer", referer)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Language", ACCEPT_LANGUAGE)
            setRequestProperty("Sec-Fetch-Site", "same-origin")
            setRequestProperty("Sec-Fetch-Mode", "cors")
            setRequestProperty("Sec-Fetch-Dest", "empty")
            outputStream.use { it.write(bytes) }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw ProviderHttpException(code, "7movies POST HTTP $code on $url")
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p"
        private const val ACCEPT_LANGUAGE = "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 16; Infinix X6870 Build/BP2A.250605.031.A3; wv) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/158.0.8127.92 Mobile Safari/537.36"
    }
}
