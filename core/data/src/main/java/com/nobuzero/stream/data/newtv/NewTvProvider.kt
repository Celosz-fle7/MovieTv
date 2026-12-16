package com.nobuzero.stream.data.newtv

import com.nobuzero.stream.core.api.ProviderHttpException
import com.nobuzero.stream.data.StreamingProvider
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.Episode
import com.nobuzero.stream.domain.GenreShelf
import com.nobuzero.stream.domain.HomeContent
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.MediaDetail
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

data class NewTvPageData(
    val ottId: String,
    val tab: NewTvTabType,
    val heroItems: List<Media>,
    val shelves: List<GenreShelf>
)

/**
 * Runtime protocol adapter for NewTV / NetMirror (`app.netmirror.newtv`).
 * Implements bootstrap discovery (`/checknewtv.php`), header-based session auth (`usertoken`, `ott`, `page`),
 * multi-OTT catalog (`nf`, `pv`, `hs`), episode pagination, and HLS `.m3u8` resolution with `Referer`.
 */
class NewTvProvider(
    userToken: String = DEFAULT_USER_TOKEN,
    private val fallbackBaseUrl: String = DEFAULT_BASE_URL,
    private val hardcodedOtp: String = DEFAULT_OTP
) : StreamingProvider {

    override val providerId: String = "newtv"

    private val tokenLock = Any()
    @Volatile private var activeUserToken: String = userToken
    @Volatile private var cachedBaseUrl: String? = null
    @Volatile private var baseUrlExpiresAtMs: Long = 0L

    private val detailCache = ConcurrentHashMap<String, MediaDetail>()
    private val pageCache = ConcurrentHashMap<String, Pair<Long, NewTvPageData>>()

    override suspend fun getHome(): HomeContent = withContext(Dispatchers.IO) {
        val page = loadProviderPage(ottId = "nf", tab = NewTvTabType.ALL)
        val allItems = page.shelves.flatMap { it.items }.distinctBy { it.id }
        val trending = page.shelves.firstOrNull()?.items.orEmpty().ifEmpty { allItems.take(15) }
        val popular = page.shelves.drop(1).firstOrNull()?.items.orEmpty().ifEmpty { allItems.drop(10).take(15) }
        HomeContent(
            featured = page.heroItems.firstOrNull() ?: allItems.firstOrNull(),
            trending = trending,
            popular = popular,
            shelves = page.shelves
        )
    }

    suspend fun getHeroCarousel(): List<Media> = withContext(Dispatchers.IO) {
        val page = loadProviderPage(ottId = "nf", tab = NewTvTabType.ALL)
        page.heroItems.ifEmpty { page.shelves.firstOrNull()?.items?.take(5).orEmpty() }
    }

    suspend fun loadProviderPage(
        ottId: String,
        tab: NewTvTabType,
        forceRefresh: Boolean = false
    ): NewTvPageData = withContext(Dispatchers.IO) {
        val safeOtt = NewTvCatalogSpec.findProvider(ottId).id
        val cacheKey = "$safeOtt:${tab.apiPage}"
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            pageCache[cacheKey]?.let { (expiresAt, cached) ->
                if (now < expiresAt) return@withContext cached
            }
        }

        val apiBase = resolveBaseUrl()
        val serverPage = if (safeOtt == "hs") "all" else tab.apiPage

        // Fetch twice in parallel because main.php dynamically rotates shelves per request.
        val responses = coroutineScope {
            listOf(0, 1).map {
                async {
                    runCatching {
                        httpGetJson(
                            url = "$apiBase/newtv/main.php",
                            ott = safeOtt,
                            extraHeaders = mapOf(
                                "page" to serverPage,
                                "recentplay" to "",
                                "watchlist" to ""
                            )
                        )
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }

        if (responses.isEmpty()) {
            throw ProviderHttpException(503, "Gagal memuat katalog $safeOtt dari server NewTV.")
        }

        val firstJson = responses.first()
        val status = firstJson.optString("status")
        if (status.equals("otp", ignoreCase = true)) {
            throw ProviderHttpException(401, "Sesi token NewTV membutuhkan verifikasi ulang (status=otp).")
        }

        val imgPoster = firstJson.optString("imgcdn").ifBlank { DEFAULT_POSTER_TEMPLATE }
        val imgVertical = firstJson.optString("imgcdn_v").ifBlank { imgPoster }
        val imgBackdrop = firstJson.optString("detailsimgcdn").ifBlank { DEFAULT_BACKDROP_TEMPLATE }

        val heroes = parseSliderItems(firstJson.optJSONArray("slider"), safeOtt, imgBackdrop)
        val mergedRawShelves = mutableListOf<GenreShelf>()
        val seenTitles = HashSet<String>()

        for (resp in responses) {
            val postArr = resp.optJSONArray("post") ?: continue
            for (i in 0 until postArr.length()) {
                val obj = postArr.optJSONObject(i) ?: continue
                val cate = obj.optString("cate").trim()
                if (cate.isBlank() || cate.equals("Continue Watching for You", ignoreCase = true)) continue
                if (!seenTitles.add(cate.lowercase())) continue

                val rowStyle = obj.optString("row", "h").ifBlank { "h" }
                val template = if (rowStyle.equals("v", ignoreCase = true)) imgVertical else imgPoster
                val idsRaw = obj.optString("ids")
                val items = idsRaw.split(',')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .map { rawId ->
                        val cachedTitle = detailCache[encodeId(safeOtt, rawId)]?.media?.title.orEmpty()
                        Media(
                            id = encodeId(safeOtt, rawId),
                            title = cachedTitle,
                            posterUrl = formatPosterUrl(template, rawId),
                            backdropUrl = formatPosterUrl(imgBackdrop, rawId),
                            overview = "",
                            rating = null,
                            year = null,
                            type = inferTypeFromTab(tab, cate)
                        )
                    }
                if (items.isNotEmpty()) {
                    mergedRawShelves += GenreShelf(
                        id = "${safeOtt}_${cate.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                        title = cate,
                        rowStyle = rowStyle,
                        items = items,
                        isTop10 = cate.contains("top 10", ignoreCase = true)
                    )
                }
            }
        }

        val curated = NewTvCatalogSpec.curateGlobalShelves(mergedRawShelves, safeOtt, tab)
        val pageData = NewTvPageData(
            ottId = safeOtt,
            tab = tab,
            heroItems = heroes,
            shelves = curated
        )
        pageCache[cacheKey] = (System.currentTimeMillis() + PAGE_CACHE_TTL_MS) to pageData
        pageData
    }

    /**
     * Expands a single genre shelf for the "See All" Genre Window by aggregating matching
     * global shelves across rotated `main.php` batches (preserving initial shelf order first).
     */
    suspend fun expandGenreShelf(
        ottId: String,
        shelf: GenreShelf
    ): List<Media> = withContext(Dispatchers.IO) {
        val safeOtt = NewTvCatalogSpec.findProvider(ottId).id
        val rootKeyword = NewTvCatalogSpec.extractGenreKeyword(shelf.title)
        val merged = linkedMapOf<String, Media>()
        shelf.items.forEach { merged[it.id] = it }

        if (rootKeyword == null) {
            return@withContext merged.values.toList()
        }

        val apiBase = resolveBaseUrl()
        val pagesToScan = if (safeOtt == "hs") listOf("all", "all") else listOf("all", "show", "movie")
        val responses = coroutineScope {
            pagesToScan.map { pg ->
                async {
                    runCatching {
                        httpGetJson(
                            url = "$apiBase/newtv/main.php",
                            ott = safeOtt,
                            extraHeaders = mapOf("page" to pg, "recentplay" to "", "watchlist" to "")
                        )
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }

        for (resp in responses) {
            val imgPoster = resp.optString("imgcdn").ifBlank { DEFAULT_POSTER_TEMPLATE }
            val imgVertical = resp.optString("imgcdn_v").ifBlank { imgPoster }
            val imgBackdrop = resp.optString("detailsimgcdn").ifBlank { DEFAULT_BACKDROP_TEMPLATE }
            val postArr = resp.optJSONArray("post") ?: continue
            for (i in 0 until postArr.length()) {
                val obj = postArr.optJSONObject(i) ?: continue
                val cate = obj.optString("cate").trim()
                if (cate.isBlank() || NewTvCatalogSpec.isIndiaRegionalShelf(cate)) continue
                if (!NewTvCatalogSpec.matchesGenreKeyword(cate, rootKeyword)) continue

                val rowStyle = obj.optString("row", "h")
                val template = if (rowStyle.equals("v", ignoreCase = true)) imgVertical else imgPoster
                obj.optString("ids").split(',')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .forEach { rawId ->
                        val fullId = encodeId(safeOtt, rawId)
                        if (!merged.containsKey(fullId)) {
                            merged[fullId] = Media(
                                id = fullId,
                                title = detailCache[fullId]?.media?.title.orEmpty(),
                                posterUrl = formatPosterUrl(template, rawId),
                                backdropUrl = formatPosterUrl(imgBackdrop, rawId),
                                overview = "",
                                rating = null,
                                year = null,
                                type = inferTypeFromTab(NewTvTabType.ALL, cate)
                            )
                        }
                    }
            }
        }
        merged.values.toList()
    }

    override suspend fun getCatalog(category: CatalogCategory, cursor: String?): PagedResult<Media> =
        withContext(Dispatchers.IO) {
            val defaultTab = when (category) {
                CatalogCategory.MOVIES -> NewTvTabType.MOVIES
                CatalogCategory.SERIES -> NewTvTabType.SERIES
                CatalogCategory.DISCOVER -> NewTvTabType.ALL
            }
            val filter = NewTvFilterQuery.parse(cursor, defaultTab)
            val pageData = loadProviderPage(filter.ottId, filter.tab)
            val shelves = if (category == CatalogCategory.DISCOVER) {
                NewTvCatalogSpec.buildTop10DiscoverShelves(pageData.shelves)
            } else {
                pageData.shelves
            }
            val selectedShelves = filter.selectedGenre?.let { genre ->
                shelves.filter { it.title.equals(genre, ignoreCase = true) }
            }?.ifEmpty { shelves } ?: shelves

            PagedResult(
                items = selectedShelves.flatMap { it.items }.distinctBy { it.id },
                nextCursor = null,
                hasMore = false
            )
        }

    override suspend fun search(query: String, cursor: String?): PagedResult<Media> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.isBlank()) return@withContext PagedResult(emptyList())
            val apiBase = resolveBaseUrl()
            val encoded = URLEncoder.encode(clean, "UTF-8")

            val resultsByOtt = coroutineScope {
                NewTvCatalogSpec.providers.map { prov ->
                    async {
                        runCatching {
                            val json = httpGetJson("$apiBase/newtv/search.php?s=$encoded", ott = prov.id)
                            val posterTpl = json.optString("imgcdn").ifBlank { DEFAULT_POSTER_TEMPLATE }
                            val backdropTpl = json.optString("detailsimgcdn").ifBlank { DEFAULT_BACKDROP_TEMPLATE }
                            val arr = json.optJSONArray("searchResult") ?: JSONArray()
                            buildList {
                                for (i in 0 until arr.length()) {
                                    val item = arr.optJSONObject(i) ?: continue
                                    val rawId = item.optString("id").trim()
                                    val title = item.optString("t").trim()
                                    if (rawId.isBlank() || title.isBlank()) continue
                                    add(
                                        Media(
                                            id = encodeId(prov.id, rawId),
                                            title = "$title · ${prov.shortBadge}",
                                            posterUrl = formatPosterUrl(posterTpl, rawId),
                                            backdropUrl = formatPosterUrl(backdropTpl, rawId),
                                            overview = "",
                                            rating = null,
                                            year = null,
                                            type = "movie"
                                        )
                                    )
                                }
                            }
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }

            PagedResult(items = resultsByOtt.distinctBy { it.id }, nextCursor = null, hasMore = false)
        }

    override suspend fun getDetail(mediaId: String): MediaDetail = withContext(Dispatchers.IO) {
        detailCache[mediaId]?.let { return@withContext it }

        val (ott, rawId) = decodeId(mediaId)
        val apiBase = resolveBaseUrl()
        val json = httpGetJson("$apiBase/newtv/post.php?id=${URLEncoder.encode(rawId, "UTF-8")}", ott = ott)
        if (json.optString("status").equals("otp", ignoreCase = true)) {
            throw ProviderHttpException(401, "Token NewTV tidak valid saat memuat detail.")
        }

        val mainPosterTpl = json.optString("main_poster").ifBlank { DEFAULT_BACKDROP_TEMPLATE }
        val morePosterTpl = json.optString("morelike_poster").ifBlank { DEFAULT_POSTER_TEMPLATE }
        val epPosterTpl = json.optString("ep_poster").ifBlank { DEFAULT_EP_TEMPLATE }
        val isSeries = json.optString("type").equals("t", ignoreCase = true)

        val title = json.optString("title").ifBlank { rawId }
        val year = json.optString("year").toIntOrNull()
        val overview = json.optString("desc")
        val ua = json.optString("ua").takeIf { it.isNotBlank() }
        val runtimeSec = parseRuntimeSeconds(json.optString("runtime"))

        val genres = parseMoreDetailsGenre(json.optJSONArray("moredetails"))
        val media = Media(
            id = encodeId(ott, rawId),
            title = title,
            posterUrl = formatPosterUrl(morePosterTpl, rawId),
            backdropUrl = formatPosterUrl(mainPosterTpl, rawId),
            overview = overview,
            rating = null,
            year = year,
            type = if (isSeries) "series" else "movie",
            durationSeconds = runtimeSec,
            maturityRating = ua
        )

        val seasons = if (isSeries) {
            parseAllSeasons(apiBase, ott, json, epPosterTpl)
        } else emptyList()

        val suggestArr = json.optJSONArray("suggest") ?: JSONArray()
        val related = buildList {
            for (i in 0 until suggestArr.length()) {
                val sid = suggestArr.optJSONObject(i)?.optString("id")?.trim().orEmpty()
                if (sid.isBlank()) continue
                add(
                    Media(
                        id = encodeId(ott, sid),
                        title = "",
                        posterUrl = formatPosterUrl(morePosterTpl, sid),
                        backdropUrl = formatPosterUrl(mainPosterTpl, sid),
                        overview = "",
                        rating = null,
                        year = null,
                        type = if (isSeries) "series" else "movie"
                    )
                )
            }
        }

        val detail = MediaDetail(media = media, genres = genres, seasons = seasons, related = related)
        detailCache[media.id] = detail
        detail
    }

    override suspend fun resolveStream(mediaId: String, episodeId: String?): StreamSource =
        withContext(Dispatchers.IO) {
            val (ott, rawMediaId) = decodeId(mediaId)
            val targetRawId = if (!episodeId.isNullOrBlank()) {
                decodeId(episodeId).second
            } else {
                val detail = runCatching { getDetail(mediaId) }.getOrNull()
                detail?.seasons?.firstOrNull()?.episodes?.firstOrNull()?.id?.let { decodeId(it).second }
                    ?: rawMediaId
            }

            val apiBase = resolveBaseUrl()
            val playerJson = httpGetJson(
                "$apiBase/newtv/player.php?id=${URLEncoder.encode(targetRawId, "UTF-8")}",
                ott = ott
            )
            if (playerJson.optString("status").equals("otp", ignoreCase = true)) {
                throw ProviderHttpException(401, "Sesi NewTV membutuhkan verifikasi OTP untuk memutar video.")
            }

            val videoLink = playerJson.optString("video_link").trim()
            if (videoLink.isBlank() || !videoLink.startsWith("http")) {
                throw ProviderHttpException(404, "Stream video tidak ditemukan untuk konten ini.")
            }

            val referer = playerJson.optString("referer").ifBlank { DEFAULT_MEDIA_REFERER }
            val streamHeaders = mapOf(
                "User-Agent" to USER_AGENT,
                "Referer" to referer
            )
            val subtitleTracks = runCatching {
                extractSubtitlesFromMaster(videoLink, streamHeaders)
            }.getOrDefault(emptyList())

            StreamSource(
                url = videoLink,
                mimeType = "application/x-mpegURL",
                headers = streamHeaders,
                subtitles = subtitleTracks
            )
        }

    private suspend fun parseAllSeasons(
        apiBase: String,
        ott: String,
        postJson: JSONObject,
        epPosterTpl: String
    ): List<Season> = coroutineScope {
        val seasonArr = postJson.optJSONArray("season")
        if (seasonArr == null || seasonArr.length() == 0) {
            val inlineEps = parseEpisodeArray(ott, postJson.optJSONArray("episodes"), 1, epPosterTpl)
            return@coroutineScope if (inlineEps.isNotEmpty()) listOf(Season(1, "Season 1", inlineEps)) else emptyList()
        }

        val seasonDefs = (0 until seasonArr.length()).mapNotNull { idx ->
            val obj = seasonArr.optJSONObject(idx) ?: return@mapNotNull null
            val sid = obj.optString("id").trim()
            if (sid.isBlank()) return@mapNotNull null
            val label = obj.optString("s").ifBlank { "Season ${idx + 1}" }
            val selected = obj.optBoolean("selected", false)
            Triple(idx + 1, sid, label to selected)
        }

        val inlineEpisodes = parseEpisodeArray(
            ott,
            postJson.optJSONArray("episodes"),
            seasonDefs.firstOrNull { it.third.second }?.first ?: 1,
            epPosterTpl
        )
        val inlineHasNext = postJson.optInt("nextPageShow", 0) == 1

        seasonDefs.take(8).map { (seasonNum, seasonId, labelPair) ->
            val (label, isSelected) = labelPair
            async {
                val episodes = if (isSelected && inlineEpisodes.isNotEmpty()) {
                    if (inlineHasNext) {
                        val page2 = fetchSeasonEpisodesPage(apiBase, ott, seasonId, 2, seasonNum, epPosterTpl)
                        (inlineEpisodes + page2).distinctBy { it.id }
                    } else inlineEpisodes
                } else {
                    val p1 = fetchSeasonEpisodesPage(apiBase, ott, seasonId, 1, seasonNum, epPosterTpl)
                    val extra = if (p1.size >= 10) {
                        fetchSeasonEpisodesPage(apiBase, ott, seasonId, 2, seasonNum, epPosterTpl)
                    } else emptyList()
                    (p1 + extra).distinctBy { it.id }
                }
                Season(seasonNumber = seasonNum, title = label, episodes = episodes)
            }
        }.awaitAll().filter { it.episodes.isNotEmpty() }
    }

    private fun fetchSeasonEpisodesPage(
        apiBase: String,
        ott: String,
        seasonId: String,
        page: Int,
        seasonNum: Int,
        epPosterTpl: String
    ): List<Episode> = runCatching {
        val url = "$apiBase/newtv/episodes.php?id=${URLEncoder.encode(seasonId, "UTF-8")}&page=$page"
        val json = httpGetJson(url, ott = ott)
        parseEpisodeArray(ott, json.optJSONArray("episodes"), seasonNum, epPosterTpl)
    }.getOrDefault(emptyList())

    private fun parseEpisodeArray(
        ott: String,
        arr: JSONArray?,
        seasonNum: Int,
        epPosterTpl: String
    ): List<Episode> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val eid = obj.optString("id").trim()
                if (eid.isBlank()) continue
                val title = obj.optString("t").ifBlank { "Episode ${i + 1}" }
                val epNum = obj.optString("ep").toIntOrNull() ?: (i + 1)
                val desc = obj.optString("ep_desc")
                val infoArr = obj.optJSONArray("info")
                var durSec: Long? = null
                if (infoArr != null) {
                    for (j in 0 until infoArr.length()) {
                        durSec = durSec ?: parseRuntimeSeconds(infoArr.optString(j))
                    }
                }
                add(
                    Episode(
                        id = encodeId(ott, eid),
                        seasonNumber = seasonNum,
                        episodeNumber = epNum,
                        title = title,
                        overview = desc,
                        durationSeconds = durSec,
                        thumbnailUrl = formatPosterUrl(epPosterTpl, eid)
                    )
                )
            }
        }
    }

    private fun parseSliderItems(arr: JSONArray?, ott: String, backdropTpl: String): List<Media> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rawId = obj.optString("id").trim()
                if (rawId.isBlank()) continue
                val img = obj.optString("img").takeIf { it.startsWith("http") } ?: formatPosterUrl(backdropTpl, rawId)
                add(
                    Media(
                        id = encodeId(ott, rawId),
                        title = obj.optString("title").ifBlank { "${NewTvCatalogSpec.findProvider(ott).name} Featured" },
                        posterUrl = img,
                        backdropUrl = img,
                        overview = obj.optString("desc"),
                        rating = null,
                        year = null,
                        type = "movie",
                        maturityRating = obj.optString("ua").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }

    private fun extractSubtitlesFromMaster(masterUrl: String, headers: Map<String, String>): List<SubtitleTrack> {
        val m3u8 = httpGetRaw(masterUrl, headers)
        val out = mutableListOf<SubtitleTrack>()
        for (line in m3u8.lineSequence()) {
            if (!line.startsWith("#EXT-X-MEDIA:") || !line.contains("TYPE=SUBTITLES")) continue
            val uri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1) ?: continue
            val lang = Regex("""LANGUAGE="([^"]+)"""").find(line)?.groupValues?.getOrNull(1) ?: "en"
            val name = Regex("""NAME="([^"]+)"""").find(line)?.groupValues?.getOrNull(1) ?: lang.uppercase()
            val resolvedUri = if (uri.endsWith(".m3u8")) {
                runCatching { resolveVttFromSubPlaylist(uri, headers) }.getOrNull() ?: uri
            } else uri
            out += SubtitleTrack(
                id = "sub_${out.size}_$lang",
                label = name,
                languageCode = lang,
                url = resolvedUri,
                mimeType = if (resolvedUri.contains(".srt")) "application/x-subrip" else "text/vtt"
            )
        }
        return out
    }

    private fun resolveVttFromSubPlaylist(playlistUrl: String, headers: Map<String, String>): String? {
        val subM3u8 = httpGetRaw(playlistUrl, headers)
        val seg = subM3u8.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("#") }
            ?: return null
        return if (seg.startsWith("http")) seg else playlistUrl.substringBeforeLast('/') + "/" + seg
    }

    private fun resolveBaseUrl(): String {
        val now = System.currentTimeMillis()
        cachedBaseUrl?.let { if (now < baseUrlExpiresAtMs) return it }

        for (dom in BOOTSTRAP_DOMAINS) {
            val discovered = runCatching {
                val raw = httpGetRaw(
                    url = "$dom/checknewtv.php",
                    headers = mapOf("User-Agent" to USER_AGENT, "X-Requested-With" to X_REQUESTED_WITH)
                )
                val tokenHash = JSONObject(raw).optString("token_hash")
                decodeBase64Ascii(tokenHash)?.trim()?.trimEnd('/')
                    ?.takeIf { it.startsWith("https://") }
            }.getOrNull()
            if (discovered != null) {
                cachedBaseUrl = discovered
                baseUrlExpiresAtMs = now + BASE_URL_TTL_MS
                return discovered
            }
        }
        return cachedBaseUrl ?: fallbackBaseUrl
    }

    private fun httpGetJson(
        url: String,
        ott: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): JSONObject {
        val apiBase = extractApiBase(url)
        var token = activeUserToken
        if (token.isBlank()) {
            token = refreshUserToken(apiBase)
        }

        val firstJson = executeJsonRequest(url, ott, token, extraHeaders)
        if (!firstJson.optString("status").equals("otp", ignoreCase = true)) {
            return firstJson
        }

        val refreshed = refreshUserToken(apiBase, failedToken = token)
        return executeJsonRequest(url, ott, refreshed, extraHeaders)
    }

    private fun executeJsonRequest(
        url: String,
        ott: String,
        token: String,
        extraHeaders: Map<String, String>
    ): JSONObject {
        val hdrs = linkedMapOf(
            "User-Agent" to USER_AGENT,
            "X-Requested-With" to X_REQUESTED_WITH,
            "Pragma" to "no-cache",
            "Cache-Control" to "no-cache, no-store, must-revalidate",
            "Expires" to "0",
            "Accept" to "application/json, text/plain, */*",
            "ott" to ott,
            "usertoken" to token
        )
        hdrs.putAll(extraHeaders)
        return JSONObject(httpGetRaw(url, hdrs))
    }

    private fun refreshUserToken(apiBase: String, failedToken: String? = null): String {
        synchronized(tokenLock) {
            val current = activeUserToken
            if (current.isNotBlank() && (failedToken == null || current != failedToken)) {
                return current
            }
            val raw = httpGetRaw(
                url = "$apiBase/newtv/otp.php",
                headers = mapOf(
                    "User-Agent" to USER_AGENT,
                    "X-Requested-With" to X_REQUESTED_WITH,
                    "Pragma" to "no-cache",
                    "Cache-Control" to "no-cache, no-store, must-revalidate",
                    "Expires" to "0",
                    "Accept" to "application/json, text/plain, */*",
                    "otp" to hardcodedOtp
                )
            )
            val json = JSONObject(raw)
            val fresh = json.optString("usertoken").trim()
            if (fresh.isBlank() || fresh.equals("none", ignoreCase = true)) {
                throw ProviderHttpException(401, "Gagal memperoleh sesi baru dari otp.php (otp=$hardcodedOtp).")
            }
            activeUserToken = fresh
            return fresh
        }
    }

    private fun extractApiBase(fullUrl: String): String {
        val idx = fullUrl.indexOf("/newtv/")
        return if (idx > 0) fullUrl.substring(0, idx) else resolveBaseUrl()
    }

    private fun httpGetRaw(url: String, headers: Map<String, String>): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw ProviderHttpException(code, "HTTP $code from $url")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun parseMoreDetailsGenre(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (item.optString("k").equals("Genre", ignoreCase = true)) {
                return item.optString("v").split(',').map { it.trim() }.filter { it.isNotBlank() }
            }
        }
        return emptyList()
    }

    private fun parseRuntimeSeconds(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val h = Regex("""(\d+)\s*h""").find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        val m = Regex("""(\d+)\s*m""").find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        val total = h * 3600L + m * 60L
        return total.takeIf { it > 0L }
    }

    private fun inferTypeFromTab(tab: NewTvTabType, categoryTitle: String): String = when (tab) {
        NewTvTabType.SERIES -> "series"
        NewTvTabType.MOVIES -> "movie"
        NewTvTabType.ALL -> {
            val low = categoryTitle.lowercase()
            if (low.contains("series") || low.contains("tv") || low.contains("k-drama") || low.contains("anime") || low.contains("korean")) {
                "series"
            } else "movie"
        }
    }

    private fun formatPosterUrl(template: String, rawId: String): String =
        if (template.contains(ID_PLACEHOLDER)) template.replace(ID_PLACEHOLDER, rawId)
        else "https://imgcdn.kim/poster/341/$rawId.jpg"

    private fun encodeId(ott: String, rawId: String): String =
        if (rawId.contains(':')) rawId else "$ott:$rawId"

    private fun decodeId(id: String): Pair<String, String> {
        val idx = id.indexOf(':')
        return if (idx > 0) {
            id.substring(0, idx) to id.substring(idx + 1)
        } else {
            "nf" to id
        }
    }

    private fun decodeBase64Ascii(input: String): String? {
        if (input.isBlank()) return null
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val clean = input.filter { it in table || it == '=' }
        val out = ArrayList<Byte>(clean.length * 3 / 4)
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            if (ch == '=') break
            val idx = table.indexOf(ch)
            if (idx < 0) continue
            buffer = (buffer shl 6) or idx
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.add(((buffer shr bits) and 0xFF).toByte())
            }
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://tv.imgcdn.kim"
        const val DEFAULT_MEDIA_REFERER = "https://net89.cc"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:136.0) Gecko/20100101 Firefox/136.0 /OS.GatuNewTV v1.0"
        const val X_REQUESTED_WITH = "NetmirrorNewTV v1.0"
        const val DEFAULT_OTP = "111111"
        private const val DEFAULT_USER_TOKEN = ""
        private const val ID_PLACEHOLDER = "------------------"
        private const val DEFAULT_POSTER_TEMPLATE = "https://imgcdn.kim/poster/341/$ID_PLACEHOLDER.jpg"
        private const val DEFAULT_BACKDROP_TEMPLATE = "https://imgcdn.kim/poster/h/$ID_PLACEHOLDER.jpg"
        private const val DEFAULT_EP_TEMPLATE = "https://imgcdn.kim/epimg/150/$ID_PLACEHOLDER.jpg"
        private const val BASE_URL_TTL_MS = 15 * 60_000L
        private const val PAGE_CACHE_TTL_MS = 5 * 60_000L

        private val BOOTSTRAP_DOMAINS = listOf(
            "https://mobiledetects.com",
            "https://mobiledetect.app",
            "https://mobidetects.cc",
            "https://mobidetects.xyz"
        )
    }
}
