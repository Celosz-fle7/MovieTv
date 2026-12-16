package com.nobuzero.stream.domain

import kotlinx.coroutines.flow.Flow

enum class CatalogCategory {
    DISCOVER,
    MOVIES,
    SERIES
}

data class Media(
    val id: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val overview: String,
    val rating: Double?,
    val year: Int?,
    val type: String,
    val durationSeconds: Long? = null,
    val maturityRating: String? = null
)

data class Episode(
    val id: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String = "",
    val durationSeconds: Long? = null,
    val thumbnailUrl: String? = null
)

data class Season(
    val seasonNumber: Int,
    val title: String,
    val episodes: List<Episode> = emptyList()
)

data class MediaDetail(
    val media: Media,
    val genres: List<String> = emptyList(),
    val seasons: List<Season> = emptyList(),
    val related: List<Media> = emptyList()
)

data class SubtitleTrack(
    val id: String,
    val label: String,
    val languageCode: String,
    val url: String,
    val mimeType: String = "text/vtt"
)

data class DrmConfig(
    val scheme: String,
    val licenseUrl: String,
    val headers: Map<String, String> = emptyMap()
)

/**
 * Provider-agnostic intro/recap skip interval.
 * Populated automatically once the contracted API supplies intro timestamps.
 */
data class IntroMarker(
    val startMs: Long,
    val endMs: Long,
    val label: String = "Skip Intro"
)

/**
 * Health & latency telemetry for a stream mirror candidate.
 */
data class MirrorHealth(
    val index: Int,
    val label: String,
    val latencyMs: Int? = null,
    val status: String = "Ready"
)

/**
 * Provider-agnostic playback source contract.
 * Supports HLS, DASH, MP4, WebM, MKV, or ANY progressive stream,
 * along with mirror fallbacks, multi-language subtitles, DRM, intro markers, and token expiry.
 */
data class StreamSource(
    val url: String,
    val mimeType: String?,
    val headers: Map<String, String> = emptyMap(),
    val backupUrls: List<String> = emptyList(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val drmConfig: DrmConfig? = null,
    val expiresAtEpochMs: Long? = null,
    val codecHints: List<String> = emptyList(),
    val introMarker: IntroMarker? = null,
    val mirrorHealth: List<MirrorHealth> = emptyList()
) {
    fun allCandidateUrls(): List<String> = (listOf(url) + backupUrls).filter { it.isNotBlank() }.distinct()
}

data class PagedResult<T>(
    val items: List<T>,
    val nextCursor: String? = null,
    val hasMore: Boolean = false
)

data class GenreShelf(
    val id: String,
    val title: String,
    val rowStyle: String = "h",
    val items: List<Media> = emptyList(),
    val isTop10: Boolean = false
)

data class HomeContent(
    val featured: Media?,
    val trending: List<Media>,
    val popular: List<Media>,
    val shelves: List<GenreShelf> = emptyList()
)

data class WatchProgress(
    val media: Media,
    val episodeId: String? = null,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtEpochMs: Long
)

/**
 * Deterministic maturity rating filter shared by Kids Mode across Home, Catalog, and Search zones.
 */
object MaturityFilter {
    private fun rank(rating: String?): Int = when (rating?.trim()?.uppercase()) {
        null, "", "ALL", "G", "SU", "TV-Y", "TV-G" -> 0
        "PG", "7+", "TV-Y7", "TV-PG" -> 1
        "PG-13", "13+", "TV-14" -> 2
        "16+", "R" -> 3
        else -> 4
    }

    fun isAllowed(mediaRating: String?, maxAllowedRating: String): Boolean {
        return rank(mediaRating) <= rank(maxAllowedRating)
    }

    fun filterMedia(items: List<Media>, isKidsMode: Boolean, maxAllowedRating: String): List<Media> {
        if (!isKidsMode) return items
        return items.filter { isAllowed(it.maturityRating, maxAllowedRating) }
    }
}

/**
 * Auth/session seam for future cloning provider contracts (JWT, device tokens, signed headers).
 */
interface AuthSessionProvider {
    suspend fun getAccessToken(): String? = null
    suspend fun getAdditionalHeaders(): Map<String, String> = emptyMap()
    suspend fun onUnauthorized(): Boolean = false
}

/**
 * Primary provider-independent streaming repository contract.
 * Each Home rail and category tab has an independent method so micro-zones can load, cache,
 * and fail independently without breaking unrelated UI sections.
 */
interface StreamingRepository {
    suspend fun getHome(): HomeContent
    suspend fun getHero(): Media? = getHome().featured
    suspend fun getHeroCarousel(): List<Media> = listOfNotNull(getHero())
    suspend fun getTrending(): List<Media> = getHome().trending
    suspend fun getPopular(): List<Media> = getHome().popular
    suspend fun getCatalog(category: CatalogCategory, cursor: String? = null): PagedResult<Media>
    suspend fun search(query: String, cursor: String? = null): PagedResult<Media>
    suspend fun getDetail(id: String): MediaDetail
    suspend fun getStream(id: String, episodeId: String? = null): StreamSource
}

/**
 * Async-ready library & continue-watching contract; swap local storage for remote API seamlessly.
 */
interface UserLibraryRepository {
    fun observeMyListIds(): Flow<Set<String>>
    fun observeMyListMedia(): Flow<List<Media>>
    fun observeContinueWatching(): Flow<List<WatchProgress>>
    suspend fun getMyListIds(): Set<String>
    suspend fun toggleMyList(media: Media): Set<String>
    suspend fun saveWatchProgress(progress: WatchProgress)
}
