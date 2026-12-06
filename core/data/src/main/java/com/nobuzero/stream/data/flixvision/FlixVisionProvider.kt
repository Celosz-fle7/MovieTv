package com.nobuzero.stream.data.flixvision

import com.nobuzero.stream.core.api.ProviderHttpException
import com.nobuzero.stream.data.StreamingProvider
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.Episode
import com.nobuzero.stream.domain.HomeContent
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.MediaDetail
import com.nobuzero.stream.domain.MirrorHealth
import com.nobuzero.stream.domain.PagedResult
import com.nobuzero.stream.domain.Season
import com.nobuzero.stream.domain.StreamSource
import com.nobuzero.stream.domain.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * 1:1 protocol adapter for Netflix Premium / FlixVision (`com.netflix.sv1` v9.6.0).
 *
 * - Catalog & metadata via TMDB v3 (`/3/discover/tv`, `/3/discover/movie`, `/3/trending`, `/3/search/multi`)
 * - 18 sub-provider networks + Type + Genre + Year + Sort By filters
 * - Indonesian subtitles via Stremio OpenSubtitles v3 (`opensubtitles-v3.strem.io` -> `subs5.strem.io`)
 * - Parallel embed/stream health race with latency ranking & cooldown cache
 */
class FlixVisionProvider(
    private val tmdbApiKey: String = "2f3cb5763db1117fcba3948632f8aad9",
    private val tmdbBaseUrl: String = "https://api.themoviedb.org/3",
    private val imageBaseW500: String = "https://image.tmdb.org/t/p/w500",
    private val imageBaseW780: String = "https://image.tmdb.org/t/p/w780",
    private val defaultLanguage: String = "id-ID",
    private val defaultRegion: String = "ID"
) : StreamingProvider {

    override val providerId: String = "flixvision"

    private val cooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val detailMetaCache = ConcurrentHashMap<String, Pair<String?, String?>>()

    override suspend fun getHome(): HomeContent = withContext(Dispatchers.IO) {
        coroutineScope {
            val trendingDeferred = async {
                runCatching {
                    fetchTmdbList(
                        "/trending/all/week",
                        mapOf("language" to defaultLanguage, "region" to defaultRegion),
                        forcedType = null
                    )
                }.getOrDefault(PagedResult(emptyList()))
            }
            val netflixIdDeferred = async {
                runCatching {
                    fetchTmdbList(
                        "/discover/tv",
                        mapOf(
                            "with_watch_providers" to "8",
                            "watch_region" to defaultRegion,
                            "region" to defaultRegion,
                            "sort_by" to "popularity.desc",
                            "language" to defaultLanguage,
                            "page" to "1"
                        ),
                        forcedType = "series"
                    )
                }.getOrDefault(PagedResult(emptyList()))
            }
            val indoPopularDeferred = async {
                runCatching {
                    fetchTmdbList(
                        "/discover/movie",
                        mapOf(
                            "with_original_language" to "id",
                            "region" to defaultRegion,
                            "sort_by" to "popularity.desc",
                            "language" to defaultLanguage,
                            "page" to "1"
                        ),
                        forcedType = "movie"
                    )
                }.getOrDefault(PagedResult(emptyList()))
            }

            val trending = trendingDeferred.await().items
            val netflixId = netflixIdDeferred.await().items
            val indoMovies = indoPopularDeferred.await().items

            val featured = netflixId.firstOrNull() ?: indoMovies.firstOrNull() ?: trending.firstOrNull()
            val popular = (indoMovies.take(8) + netflixId.take(12)).distinctBy { it.id }.ifEmpty { trending }

            HomeContent(
                featured = featured,
                trending = trending.ifEmpty { popular },
                popular = popular
            )
        }
    }

    override suspend fun getTrending(): List<Media> = withContext(Dispatchers.IO) {
        fetchTmdbList(
            "/trending/all/week",
            mapOf("language" to defaultLanguage, "region" to defaultRegion, "page" to "1"),
            forcedType = null
        ).items
    }

    override suspend fun getPopular(): List<Media> = withContext(Dispatchers.IO) {
        fetchTmdbList(
            "/discover/tv",
            mapOf(
                "with_watch_providers" to "8",
                "watch_region" to defaultRegion,
                "region" to defaultRegion,
                "sort_by" to "popularity.desc",
                "language" to defaultLanguage,
                "page" to "1"
            ),
            forcedType = "series"
        ).items
    }

    override suspend fun getCatalog(category: CatalogCategory, cursor: String?): PagedResult<Media> =
        withContext(Dispatchers.IO) {
            val defaultType = if (category == CatalogCategory.MOVIES) MediaFilterType.MOVIES else MediaFilterType.SERIES
            val filter = CatalogFilterQuery.parse(cursor, defaultType)
            val subProvider = FlixVisionCatalogSpec.findSubProvider(filter.networkId)
            val path = if (filter.mediaType == MediaFilterType.MOVIES) "/discover/movie" else "/discover/tv"
            val forcedType = if (filter.mediaType == MediaFilterType.MOVIES) "movie" else "series"

            val params = linkedMapOf<String, String>()
            val networkParams = if (filter.mediaType == MediaFilterType.MOVIES) {
                subProvider.movieParams
            } else {
                subProvider.tvParams
            }
            params.putAll(networkParams)

            filter.genreId?.takeIf { it.isNotBlank() }?.let { params["with_genres"] = it }
            filter.year?.let { y ->
                val yearKey = if (filter.mediaType == MediaFilterType.MOVIES) "primary_release_year" else "first_air_date_year"
                params[yearKey] = y.toString()
            }
            params["sort_by"] = filter.sortBy.toTmdbSortParam(filter.mediaType)
            params["language"] = defaultLanguage
            params["region"] = defaultRegion
            params["page"] = filter.page.toString()

            val result = fetchTmdbList(path, params, forcedType = forcedType)
            val nextCursor = if (result.hasMore) filter.copy(page = filter.page + 1).toCursor() else null
            result.copy(nextCursor = nextCursor)
        }

    override suspend fun search(query: String, cursor: String?): PagedResult<Media> = withContext(Dispatchers.IO) {
        val page = cursor?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val params = mapOf(
            "query" to query.trim(),
            "language" to defaultLanguage,
            "region" to defaultRegion,
            "page" to page.toString()
        )
        val res = fetchTmdbList("/search/multi", params, forcedType = null)
        val next = if (res.hasMore) (page + 1).toString() else null
        res.copy(nextCursor = next)
    }

    override suspend fun getDetail(mediaId: String): MediaDetail = withContext(Dispatchers.IO) {
        val (kind, rawId) = parseMediaId(mediaId)
        val detailJson = fetchTmdbDetailJson(kind, rawId)
        val imdbId = detailJson.optJSONObject("external_ids")?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
        val origLang = detailJson.optString("original_language").takeIf { it.isNotBlank() }
        detailMetaCache["$kind:$rawId"] = imdbId to origLang
        val media = parseTmdbMediaItem(detailJson, forcedType = if (kind == "movie") "movie" else "series")

        val genres = mutableListOf<String>()
        val genresArr = detailJson.optJSONArray("genres") ?: JSONArray()
        for (i in 0 until genresArr.length()) {
            genresArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let(genres::add)
        }

        val seasons = if (kind == "tv") {
            fetchSeasons(rawId, detailJson.optJSONArray("seasons"))
        } else {
            emptyList()
        }

        val relatedArr = detailJson.optJSONObject("recommendations")?.optJSONArray("results") ?: JSONArray()
        val related = parseTmdbResultsArray(relatedArr, forcedType = if (kind == "movie") "movie" else "series")

        MediaDetail(
            media = media,
            genres = genres,
            seasons = seasons,
            related = related
        )
    }

    override suspend fun resolveStream(mediaId: String, episodeId: String?): StreamSource = withContext(Dispatchers.IO) {
        val (kind, tmdbId) = parseMediaId(mediaId)
        val (seasonNum, episodeNum) = parseEpisodeCoords(episodeId)

        coroutineScope {
            val metaDeferred = async {
                detailMetaCache["$kind:$tmdbId"] ?: runCatching {
                    val detailJson = fetchTmdbDetailJson(kind, tmdbId)
                    val imdb = detailJson.optJSONObject("external_ids")?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
                    val orig = detailJson.optString("original_language").takeIf { it.isNotBlank() }
                    (imdb to orig).also { detailMetaCache["$kind:$tmdbId"] = it }
                }.getOrDefault(null to null)
            }
            val raceDeferred = async {
                probeProvidersParallel(kind, tmdbId, seasonNum, episodeNum)
            }

            val (imdbId, origLang) = metaDeferred.await()
            val subsDeferred = async {
                if (imdbId != null) fetchStremioSubtitles(kind, imdbId, seasonNum, episodeNum, origLang) else emptyList()
            }

            val candidates = raceDeferred.await()
            val subtitles = subsDeferred.await()

            val healthy = candidates.filter { it.directOrEmbedUrl != null }
            val ordered = healthy.ifEmpty { candidates }
            val primary = ordered.firstOrNull()?.directOrEmbedUrl
                ?: buildFallbackEmbedUrl(kind, tmdbId, seasonNum, episodeNum)

            val backups = ordered.drop(1).mapNotNull { it.directOrEmbedUrl }.distinct()
            val mirrorHealth = candidates.mapIndexed { idx, res ->
                MirrorHealth(
                    index = idx,
                    label = res.label,
                    latencyMs = res.latencyMs,
                    status = res.statusLabel
                )
            }

            val mimeType = when {
                primary.contains(".m3u8", ignoreCase = true) -> "application/x-mpegURL"
                primary.contains(".mp4", ignoreCase = true) -> "video/mp4"
                else -> null
            }

            StreamSource(
                url = primary,
                mimeType = mimeType,
                headers = mapOf(
                    "User-Agent" to WEB_USER_AGENT,
                    "Referer" to "https://player.autoembed.me/"
                ),
                backupUrls = backups,
                subtitles = subtitles,
                mirrorHealth = mirrorHealth
            )
        }
    }

    private data class ProbeCandidate(
        val id: String,
        val label: String,
        val url: String
    )

    private data class ProbeOutcome(
        val id: String,
        val label: String,
        val latencyMs: Int?,
        val statusLabel: String,
        val directOrEmbedUrl: String?
    )

    private suspend fun probeProvidersParallel(
        kind: String,
        tmdbId: String,
        season: Int,
        episode: Int
    ): List<ProbeOutcome> = coroutineScope {
        val now = System.currentTimeMillis()
        val candidates = buildEmbedCandidates(kind, tmdbId, season, episode)
        val active = candidates.filter { (cooldownUntilMs[it.id] ?: 0L) <= now }
            .ifEmpty { candidates }

        val outcomes = active.map { c ->
            async {
                val start = System.currentTimeMillis()
                try {
                    val (code, body) = httpGetRaw(
                        url = c.url,
                        headers = mapOf("User-Agent" to WEB_USER_AGENT),
                        timeoutMs = 2_000
                    )
                    val latency = (System.currentTimeMillis() - start).toInt().coerceAtLeast(1)
                    if (code in 200..299) {
                        val extractedStream = extractDirectMediaUrl(body)
                        ProbeOutcome(
                            id = c.id,
                            label = if (extractedStream != null) "${c.label} (Direct)" else c.label,
                            latencyMs = latency,
                            statusLabel = "OK ${latency}ms",
                            directOrEmbedUrl = extractedStream ?: c.url
                        )
                    } else {
                        if (code == 404 || code == 429 || code == 451) {
                            cooldownUntilMs[c.id] = System.currentTimeMillis() + 5 * 60_000L
                        }
                        ProbeOutcome(c.id, c.label, latency, "HTTP $code", null)
                    }
                } catch (_: Throwable) {
                    val latency = (System.currentTimeMillis() - start).toInt()
                    cooldownUntilMs[c.id] = System.currentTimeMillis() + 60_000L
                    ProbeOutcome(c.id, c.label, latency, "Timeout", null)
                }
            }
        }.awaitAll()

        outcomes.sortedWith(
            compareBy<ProbeOutcome> { it.directOrEmbedUrl == null }
                .thenBy { it.latencyMs ?: Int.MAX_VALUE }
        )
    }

    private fun buildEmbedCandidates(kind: String, tmdbId: String, season: Int, episode: Int): List<ProbeCandidate> {
        return if (kind == "tv") {
            listOf(
                ProbeCandidate("autoembed", "AutoEmbed", "https://player.autoembed.me/embed/tv/$tmdbId/$season/$episode"),
                ProbeCandidate("vidsrc_me", "VidSrc.me", "https://vidsrc.me/embed/tv?tmdb=$tmdbId&season=$season&episode=$episode"),
                ProbeCandidate("vidsrc_to", "VidSrc.to", "https://vidsrc.to/embed/tv/$tmdbId/$season/$episode"),
                ProbeCandidate("smashy", "SmashyStream", "https://embed.smashystream.com/playere.php?tmdb=$tmdbId&season=$season&episode=$episode")
            )
        } else {
            listOf(
                ProbeCandidate("autoembed", "AutoEmbed", "https://player.autoembed.me/embed/movie/$tmdbId"),
                ProbeCandidate("vidsrc_me", "VidSrc.me", "https://vidsrc.me/embed/movie?tmdb=$tmdbId"),
                ProbeCandidate("vidsrc_to", "VidSrc.to", "https://vidsrc.to/embed/movie/$tmdbId"),
                ProbeCandidate("smashy", "SmashyStream", "https://embed.smashystream.com/playere.php?tmdb=$tmdbId")
            )
        }
    }

    private fun buildFallbackEmbedUrl(kind: String, tmdbId: String, season: Int, episode: Int): String =
        if (kind == "tv") "https://player.autoembed.me/embed/tv/$tmdbId/$season/$episode"
        else "https://player.autoembed.me/embed/movie/$tmdbId"

    private fun extractDirectMediaUrl(body: String): String? {
        val m3u8 = DIRECT_M3U8_REGEX.find(body)?.value
        if (!m3u8.isNullOrBlank()) return m3u8
        val mp4 = DIRECT_MP4_REGEX.find(body)?.value
        if (!mp4.isNullOrBlank()) return mp4
        return null
    }

    private fun fetchStremioSubtitles(
        kind: String,
        imdbId: String,
        season: Int,
        episode: Int,
        originalLanguage: String?
    ): List<SubtitleTrack> = runCatching {
        val url = if (kind == "tv") {
            "https://opensubtitles-v3.strem.io/subtitles/series/$imdbId:$season:$episode.json"
        } else {
            "https://opensubtitles-v3.strem.io/subtitles/movie/$imdbId.json"
        }
        val (code, body) = httpGetRaw(url, mapOf("User-Agent" to WEB_USER_AGENT), timeoutMs = 4_000)
        if (code != 200) return emptyList()
        val arr = JSONObject(body).optJSONArray("subtitles") ?: return emptyList()
        val origNorm = originalLanguage?.trim()?.lowercase()?.take(2)
        val origAliases = iso2ToStremioCodes(origNorm)

        val result = mutableListOf<Pair<Int, SubtitleTrack>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawLang = obj.optString("lang").lowercase().trim()
            val subUrl = obj.optString("url")
            if (subUrl.isBlank()) continue

            val (priority, normLang, labelPrefix) = when {
                rawLang in listOf("ind", "id", "in") -> Triple(0, "id", "Indonesia")
                origNorm != null && (rawLang == origNorm || rawLang in origAliases) ->
                    Triple(1, origNorm, "Original (${origNorm.uppercase()})")
                rawLang in listOf("eng", "en") -> Triple(2, "en", "English")
                else -> continue
            }
            val fileName = obj.optString("subtitleFileName").take(26)
            val label = if (fileName.isNotBlank()) "$labelPrefix ($fileName)" else labelPrefix
            result += priority to SubtitleTrack(
                id = obj.optString("id", "sub_$i"),
                label = label,
                languageCode = normLang,
                url = subUrl,
                mimeType = "application/x-subrip"
            )
        }
        result.sortedBy { it.first }.map { it.second }.take(12)
    }.getOrDefault(emptyList())

    private fun iso2ToStremioCodes(iso2: String?): Set<String> = when (iso2) {
        "en" -> setOf("eng", "en")
        "ko" -> setOf("kor", "ko")
        "ja" -> setOf("jpn", "ja")
        "zh" -> setOf("chi", "zho", "zh")
        "es" -> setOf("spa", "es")
        "fr" -> setOf("fre", "fra", "fr")
        "de" -> setOf("ger", "deu", "de")
        "th" -> setOf("tha", "th")
        "id" -> setOf("ind", "id", "in")
        else -> emptySet()
    }

    private fun fetchTmdbList(
        path: String,
        queryParams: Map<String, String>,
        forcedType: String?
    ): PagedResult<Media> {
        val qs = buildString {
            append("api_key=").append(encode(tmdbApiKey))
            queryParams.forEach { (k, v) ->
                if (v.isNotBlank()) {
                    append('&').append(encode(k)).append('=').append(encode(v))
                }
            }
        }
        val url = "$tmdbBaseUrl$path?$qs"
        val (code, body) = httpGetRaw(url, mapOf("User-Agent" to OKHTTP_USER_AGENT), timeoutMs = 12_000)
        if (code !in 200..299) {
            throw ProviderHttpException(code, "TMDB HTTP $code on $path")
        }
        val json = JSONObject(body)
        val page = json.optInt("page", 1)
        val totalPages = json.optInt("total_pages", 1)
        val items = parseTmdbResultsArray(json.optJSONArray("results") ?: JSONArray(), forcedType)
        return PagedResult(
            items = items,
            nextCursor = if (page < totalPages) (page + 1).toString() else null,
            hasMore = page < totalPages
        )
    }

    private fun fetchTmdbDetailJson(kind: String, tmdbId: String): JSONObject {
        val url = "$tmdbBaseUrl/$kind/$tmdbId?api_key=$tmdbApiKey&language=$defaultLanguage&region=$defaultRegion&append_to_response=external_ids,recommendations"
        val (code, body) = httpGetRaw(url, mapOf("User-Agent" to OKHTTP_USER_AGENT), timeoutMs = 12_000)
        if (code !in 200..299) {
            throw ProviderHttpException(code, "TMDB detail HTTP $code on /$kind/$tmdbId")
        }
        return JSONObject(body)
    }

    private suspend fun fetchSeasons(tvId: String, seasonsArr: JSONArray?): List<Season> = coroutineScope {
        if (seasonsArr == null) return@coroutineScope emptyList()
        val seasonNums = mutableListOf<Int>()
        for (i in 0 until seasonsArr.length()) {
            val s = seasonsArr.optJSONObject(i) ?: continue
            val num = s.optInt("season_number", -1)
            if (num >= 1) seasonNums.add(num)
        }
        seasonNums.take(10).map { sNum ->
            async {
                runCatching {
                    val url = "$tmdbBaseUrl/tv/$tvId/season/$sNum?api_key=$tmdbApiKey&language=$defaultLanguage"
                    val (code, body) = httpGetRaw(url, mapOf("User-Agent" to OKHTTP_USER_AGENT), timeoutMs = 10_000)
                    if (code !in 200..299) return@runCatching null
                    val obj = JSONObject(body)
                    val epArr = obj.optJSONArray("episodes") ?: JSONArray()
                    val eps = mutableListOf<Episode>()
                    for (j in 0 until epArr.length()) {
                        val ep = epArr.optJSONObject(j) ?: continue
                        val epNum = ep.optInt("episode_number", j + 1)
                        val runtimeMin = ep.optInt("runtime", 0)
                        val stillPath = ep.optString("still_path").takeIf { it.isNotBlank() && it != "null" }
                        eps += Episode(
                            id = "${sNum}x${epNum}",
                            seasonNumber = sNum,
                            episodeNumber = epNum,
                            title = ep.optString("name").ifBlank { "Episode $epNum" },
                            overview = ep.optString("overview", ""),
                            durationSeconds = if (runtimeMin > 0) runtimeMin * 60L else null,
                            thumbnailUrl = stillPath?.let { "$imageBaseW500$it" }
                        )
                    }
                    Season(
                        seasonNumber = sNum,
                        title = obj.optString("name").ifBlank { "Season $sNum" },
                        episodes = eps
                    )
                }.getOrNull()
            }
        }.awaitAll().filterNotNull().sortedBy { it.seasonNumber }
    }

    private fun parseTmdbResultsArray(arr: JSONArray, forcedType: String?): List<Media> {
        val list = mutableListOf<Media>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val mediaType = obj.optString("media_type")
            if (mediaType == "person") continue
            val effectiveType = forcedType ?: when (mediaType) {
                "movie" -> "movie"
                "tv" -> "series"
                else -> if (obj.has("title")) "movie" else "series"
            }
            list += parseTmdbMediaItem(obj, effectiveType)
        }
        return list
    }

    private fun parseTmdbMediaItem(obj: JSONObject, forcedType: String): Media {
        val numericId = obj.optInt("id", 0).toString()
        val prefix = if (forcedType == "movie") "movie" else "tv"
        val title = obj.optString("title").ifBlank { obj.optString("name") }.ifBlank { "Untitled" }
        val posterPath = obj.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
        val backdropPath = obj.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
        val dateStr = obj.optString("release_date").ifBlank { obj.optString("first_air_date") }
        val year = dateStr.take(4).toIntOrNull()
        val vote = obj.optDouble("vote_average", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
        val runtimeMin = obj.optInt("runtime", 0)
        return Media(
            id = "$prefix:$numericId",
            title = title,
            posterUrl = posterPath?.let { "$imageBaseW500$it" },
            backdropUrl = backdropPath?.let { "$imageBaseW780$it" },
            overview = obj.optString("overview", ""),
            rating = vote,
            year = year,
            type = forcedType,
            durationSeconds = if (runtimeMin > 0) runtimeMin * 60L else null,
            maturityRating = if (obj.optBoolean("adult", false)) "18+" else "13+"
        )
    }

    private fun parseMediaId(mediaId: String): Pair<String, String> {
        return when {
            mediaId.startsWith("movie:") -> "movie" to mediaId.removePrefix("movie:")
            mediaId.startsWith("tv:") -> "tv" to mediaId.removePrefix("tv:")
            else -> "tv" to mediaId
        }
    }

    private fun parseEpisodeCoords(episodeId: String?): Pair<Int, Int> {
        if (episodeId.isNullOrBlank()) return 1 to 1
        val parts = episodeId.lowercase().split("x", ":", "-")
        val s = parts.getOrNull(0)?.filter { it.isDigit() }?.toIntOrNull() ?: 1
        val e = parts.getOrNull(1)?.filter { it.isDigit() }?.toIntOrNull() ?: 1
        return s.coerceAtLeast(1) to e.coerceAtLeast(1)
    }

    private fun httpGetRaw(url: String, headers: Map<String, String>, timeoutMs: Int): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            code to body
        } finally {
            conn.disconnect()
        }
    }

    private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8")

    companion object {
        private const val OKHTTP_USER_AGENT = "okhttp/4.12.0"
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        private val DIRECT_M3U8_REGEX = Regex("""https?://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""")
        private val DIRECT_MP4_REGEX = Regex("""https?://[^\s"'<>\\]+\.mp4(?:\?[^\s"'<>\\]*)?""")
    }
}
