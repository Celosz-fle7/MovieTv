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
 * Provider-agnostic playback source contract.
 * Supports HLS, DASH, MP4, WebM, MKV, or ANY progressive stream,
 * along with mirror fallbacks, multi-language subtitles, DRM, and token expiry.
 */
data class StreamSource(
    val url: String,
    val mimeType: String?,
    val headers: Map<String, String> = emptyMap(),
    val backupUrls: List<String> = emptyList(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val drmConfig: DrmConfig? = null,
    val expiresAtEpochMs: Long? = null,
    val codecHints: List<String> = emptyList()
) {
    fun allCandidateUrls(): List<String> = (listOf(url) + backupUrls).filter { it.isNotBlank() }.distinct()
}

data class PagedResult<T>(
    val items: List<T>,
    val nextCursor: String? = null,
    val hasMore: Boolean = false
)

data class HomeContent(
    val featured: Media?,
    val trending: List<Media>,
    val popular: List<Media>
)

data class WatchProgress(
    val media: Media,
    val episodeId: String? = null,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtEpochMs: Long
)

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
