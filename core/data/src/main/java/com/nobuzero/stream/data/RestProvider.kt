package com.nobuzero.stream.data

import com.nobuzero.stream.domain.*
import com.nobuzero.stream.nativebridge.NativeHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Normalized REST provider adapter implementing CatalogProvider (StreamingProvider).
 * Tolerates both JSON array and object wrapper envelopes (items/data/results) and supports
 * pagination cursors, series seasons/episodes, subtitles, mirror URLs, and DRM metadata.
 */
class RestProvider(
    private val config: ProviderConfig,
    private val http: NativeHttpClient,
    private val endpoints: EndpointConfig,
    private val authSession: AuthSessionProvider? = null
) : StreamingProvider {
    override val providerId: String get() = config.id

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        val url = config.baseUrl + path.trimStart('/')
        val token = authSession?.getAccessToken() ?: config.apiKey
        val extraHeaders = buildMap {
            putAll(config.headers)
            authSession?.getAdditionalHeaders()?.let(::putAll)
        }
        http.get(url = url, token = token, extraHeaders = extraHeaders)
    }

    override suspend fun getHome(): HomeContent {
        val root = JSONObject(get(endpoints.home))
        val payload = root.optJSONObject("data") ?: root
        val trending = parseMediaList(payload.opt("trending") ?: payload.opt("items"))
        val popular = parseMediaList(payload.opt("popular") ?: payload.opt("recommended"))
        val featured = payload.optJSONObject("featured")?.let(::parseMedia) ?: trending.firstOrNull()
        return HomeContent(featured, trending, popular)
    }

    override suspend fun getHero(): Media? = runCatching {
        val raw = get(endpoints.hero).trim()
        val obj = JSONObject(raw)
        val payload = obj.optJSONObject("data") ?: obj.optJSONObject("featured") ?: obj
        parseMedia(payload)
    }.getOrElse { getHome().featured }

    override suspend fun getTrending(): List<Media> = runCatching {
        parsePagedMedia(get(endpoints.trending)).items
    }.getOrElse { getHome().trending }

    override suspend fun getPopular(): List<Media> = runCatching {
        parsePagedMedia(get(endpoints.popular)).items
    }.getOrElse { getHome().popular }

    override suspend fun getCatalog(category: CatalogCategory, cursor: String?): PagedResult<Media> {
        val template = when (category) {
            CatalogCategory.DISCOVER -> endpoints.discover
            CatalogCategory.MOVIES -> endpoints.movies
            CatalogCategory.SERIES -> endpoints.series
        }
        val path = template.replace("{cursor}", encode(cursor.orEmpty()))
        return parsePagedMedia(get(path))
    }

    override suspend fun search(query: String, cursor: String?): PagedResult<Media> {
        val path = endpoints.search
            .replace("{query}", encode(query))
            .replace("{cursor}", encode(cursor.orEmpty()))
        return parsePagedMedia(get(path))
    }

    override suspend fun getDetail(mediaId: String): MediaDetail {
        val obj = JSONObject(get(endpoints.detail.replace("{id}", encode(mediaId))))
        val payload = obj.optJSONObject("data") ?: obj
        val seasons = parseSeasons(payload.optJSONArray("seasons"))
        val related = parseMediaList(payload.opt("related"))
        return MediaDetail(
            media = parseMedia(payload),
            genres = payload.optJSONArray("genres").toStringList(),
            seasons = seasons,
            related = related
        )
    }

    override suspend fun resolveStream(mediaId: String, episodeId: String?): StreamSource {
        var path = endpoints.stream.replace("{id}", encode(mediaId))
        if (!episodeId.isNullOrBlank()) {
            val sep = if (path.contains("?")) "&" else "?"
            path = "$path${sep}episodeId=${encode(episodeId)}"
        }
        val obj = JSONObject(get(path))
        val payload = obj.optJSONObject("data") ?: obj
        val headersJson = payload.optJSONObject("headers") ?: JSONObject()
        val headers = headersJson.keys().asSequence().associateWith { headersJson.optString(it) }
        val backups = payload.optJSONArray("backupUrls").toStringList()
        val subtitles = parseSubtitles(payload.optJSONArray("subtitles"))
        val drm = payload.optJSONObject("drm")?.let { d ->
            val drmHeadersJson = d.optJSONObject("headers") ?: JSONObject()
            val drmHeaders = drmHeadersJson.keys().asSequence().associateWith { drmHeadersJson.optString(it) }
            val license = d.optString("licenseUrl")
            if (license.isNotBlank()) DrmConfig(d.optString("scheme", "widevine"), license, drmHeaders) else null
        }
        val expiresAt = if (payload.has("expiresAtEpochMs") && !payload.isNull("expiresAtEpochMs")) {
            payload.optLong("expiresAtEpochMs")
        } else null
        return StreamSource(
            url = payload.getString("url"),
            mimeType = payload.optString("mimeType").takeIf { it.isNotBlank() },
            headers = headers,
            backupUrls = backups,
            subtitles = subtitles,
            drmConfig = drm,
            expiresAtEpochMs = expiresAt,
            codecHints = payload.optJSONArray("codecs").toStringList()
        )
    }

    private fun parsePagedMedia(raw: String): PagedResult<Media> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            return PagedResult(items = parseMediaList(JSONArray(trimmed)), nextCursor = null, hasMore = false)
        }
        val obj = JSONObject(trimmed)
        val items = parseMediaList(obj.opt("items") ?: obj.opt("data") ?: obj.opt("results"))
        val nextCursor = obj.optString("nextCursor").takeIf { it.isNotBlank() }
        val hasMore = obj.optBoolean("hasMore", nextCursor != null)
        return PagedResult(items = items, nextCursor = nextCursor, hasMore = hasMore)
    }

    private fun parseMediaList(value: Any?): List<Media> {
        val array = when (value) {
            is JSONArray -> value
            is JSONObject -> value.optJSONArray("items")
                ?: value.optJSONArray("data")
                ?: value.optJSONArray("results")
                ?: JSONArray()
            is String -> {
                val t = value.trim()
                if (t.startsWith("[")) JSONArray(t)
                else if (t.startsWith("{")) {
                    val o = JSONObject(t)
                    o.optJSONArray("items") ?: o.optJSONArray("data") ?: o.optJSONArray("results") ?: JSONArray()
                } else JSONArray()
            }
            else -> JSONArray()
        }
        return (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::parseMedia) }
    }

    private fun parseMedia(o: JSONObject) = Media(
        id = o.optString("id"),
        title = o.optString("title", "Untitled"),
        posterUrl = o.optString("posterUrl").takeIf(String::isNotBlank),
        backdropUrl = o.optString("backdropUrl").takeIf(String::isNotBlank),
        overview = o.optString("overview"),
        rating = if (o.has("rating") && !o.isNull("rating")) o.optDouble("rating") else null,
        year = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
        type = o.optString("type", "movie"),
        durationSeconds = if (o.has("durationSeconds") && !o.isNull("durationSeconds")) o.optLong("durationSeconds") else null,
        maturityRating = o.optString("maturityRating").takeIf(String::isNotBlank)
    )

    private fun parseSeasons(arr: JSONArray?): List<Season> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { idx ->
            val s = arr.optJSONObject(idx) ?: return@mapNotNull null
            val epArr = s.optJSONArray("episodes")
            val episodes = if (epArr != null) {
                (0 until epArr.length()).mapNotNull { eIdx ->
                    val e = epArr.optJSONObject(eIdx) ?: return@mapNotNull null
                    Episode(
                        id = e.optString("id"),
                        seasonNumber = s.optInt("seasonNumber", idx + 1),
                        episodeNumber = e.optInt("episodeNumber", eIdx + 1),
                        title = e.optString("title", "Episode ${eIdx + 1}"),
                        overview = e.optString("overview"),
                        durationSeconds = if (e.has("durationSeconds") && !e.isNull("durationSeconds")) e.optLong("durationSeconds") else null,
                        thumbnailUrl = e.optString("thumbnailUrl").takeIf(String::isNotBlank)
                    )
                }
            } else emptyList()
            Season(
                seasonNumber = s.optInt("seasonNumber", idx + 1),
                title = s.optString("title", "Season ${idx + 1}"),
                episodes = episodes
            )
        }
    }

    private fun parseSubtitles(arr: JSONArray?): List<SubtitleTrack> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            val url = o.optString("url")
            if (url.isBlank()) return@mapNotNull null
            SubtitleTrack(
                id = o.optString("id", "sub_$idx"),
                label = o.optString("label", o.optString("language", "Subtitle ${idx + 1}")),
                languageCode = o.optString("languageCode", o.optString("language", "und")),
                url = url,
                mimeType = o.optString("mimeType", "text/vtt")
            )
        }
    }

    private fun encode(raw: String): String = URLEncoder.encode(raw, "UTF-8")

    private fun JSONArray?.toStringList(): List<String> =
        this?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) } } ?: emptyList()
}
