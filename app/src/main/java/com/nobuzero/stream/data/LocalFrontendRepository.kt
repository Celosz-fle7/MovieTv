package com.nobuzero.stream.data

import android.content.Context
import com.nobuzero.stream.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Local frontend fixture used until the contracted cloning provider API is connected.
 * Implements independent per-zone repository calls, local WatchProgress persistence,
 * and reactive library/continue-watching flows.
 */
class LocalFrontendRepository(context: Context) : StreamingRepository, UserLibraryRepository {
    private val prefs = context.applicationContext.getSharedPreferences("nobuzero_frontend", Context.MODE_PRIVATE)

    private val catalog = listOf(
        Media("nz-001", "The Last Horizon", null, null, "A crew travels beyond the edge of known space and discovers a signal that changes everything.", 8.4, 2025, "movie", 7320L, "PG-13"),
        Media("nz-002", "City of Shadows", null, null, "A detective follows a trail through a city where every witness has something to hide.", 7.9, 2024, "movie", 6480L, "16+"),
        Media("nz-003", "Wild Earth", null, null, "A documentary journey through extraordinary landscapes and wildlife.", 9.1, 2025, "series", 3120L, "G"),
        Media("nz-004", "Silent Code", null, null, "A cybercrime analyst uncovers a conspiracy hidden inside an ordinary software update.", 8.1, 2023, "series", 2940L, "16+"),
        Media("nz-005", "Deep Blue", null, null, "An ocean research team encounters an unexplained phenomenon beneath the ice.", 7.7, 2024, "movie", 6120L, "PG-13"),
        Media("nz-006", "Afterlight", null, null, "Two strangers rebuild their lives after a global blackout.", 8.0, 2025, "series", 3060L, "13+"),
        Media("nz-007", "The Long Road", null, null, "A family crosses a changing continent in search of a new home.", 7.6, 2022, "movie", 6840L, "PG"),
        Media("nz-008", "Beyond the Gate", null, null, "An ancient gateway opens once every hundred years.", 8.6, 2025, "series", 3300L, "13+")
    )

    private val genreTagsById: Map<String, List<String>> = mapOf(
        "nz-001" to listOf("Movie", "Sci-Fi", "Adventure", "Drama"),
        "nz-002" to listOf("Movie", "Thriller", "Crime", "Drama"),
        "nz-003" to listOf("Series", "Documentary", "Kids", "Nature"),
        "nz-004" to listOf("Series", "Thriller", "Sci-Fi", "Tech"),
        "nz-005" to listOf("Movie", "Sci-Fi", "Thriller"),
        "nz-006" to listOf("Series", "Drama", "Sci-Fi"),
        "nz-007" to listOf("Movie", "Drama", "Kids", "Family"),
        "nz-008" to listOf("Series", "Sci-Fi", "Adventure", "Fantasy")
    )

    private val savedMediaById = MutableStateFlow<Map<String, Media>>(
        loadInitialSavedIds().mapNotNull { id -> catalog.firstOrNull { it.id == id }?.let { id to it } }.toMap()
    )
    private val continueWatchingFlow = MutableStateFlow<List<WatchProgress>>(loadPersistedProgress())

    private fun loadInitialSavedIds(): Set<String> =
        prefs.getStringSet("my_list", emptySet())?.toSet() ?: emptySet()

    private fun loadPersistedProgress(): List<WatchProgress> {
        val raw = prefs.getString("watch_progress_v1", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 5) return@mapNotNull null
            val media = catalog.firstOrNull { it.id == parts[0] } ?: return@mapNotNull null
            val episodeId = parts[1].takeIf { it.isNotBlank() }
            val pos = parts[2].toLongOrNull() ?: return@mapNotNull null
            val dur = parts[3].toLongOrNull() ?: return@mapNotNull null
            val updated = parts[4].toLongOrNull() ?: 0L
            WatchProgress(media, episodeId, pos, dur, updated)
        }.sortedByDescending { it.updatedAtEpochMs }.take(20).toList()
    }

    private fun persistProgress(items: List<WatchProgress>) {
        val encoded = items.take(20).joinToString("\n") { p ->
            "${p.media.id}|${p.episodeId.orEmpty()}|${p.positionMs}|${p.durationMs}|${p.updatedAtEpochMs}"
        }
        prefs.edit().putString("watch_progress_v1", encoded).apply()
    }

    override suspend fun getHome(): HomeContent = withContext(Dispatchers.IO) {
        HomeContent(catalog.firstOrNull(), catalog.drop(1), catalog.filter { (it.rating ?: 0.0) >= 8.0 })
    }

    override suspend fun getHero(): Media? = withContext(Dispatchers.IO) {
        catalog.firstOrNull()
    }

    override suspend fun getHeroCarousel(): List<Media> = withContext(Dispatchers.IO) {
        listOf(catalog[0], catalog[7], catalog[2], catalog[3]).filter { it.id.isNotBlank() }
    }

    override suspend fun getTrending(): List<Media> = withContext(Dispatchers.IO) {
        catalog.drop(1)
    }

    override suspend fun getPopular(): List<Media> = withContext(Dispatchers.IO) {
        catalog.filter { (it.rating ?: 0.0) >= 8.0 }
    }

    override suspend fun getCatalog(category: CatalogCategory, cursor: String?): PagedResult<Media> = withContext(Dispatchers.IO) {
        val items = when (category) {
            CatalogCategory.DISCOVER -> catalog
            CatalogCategory.MOVIES -> catalog.filter { it.type.equals("movie", ignoreCase = true) }
            CatalogCategory.SERIES -> catalog.filter { it.type.equals("series", ignoreCase = true) }
        }
        PagedResult(items = items, nextCursor = null, hasMore = false)
    }

    override suspend fun search(query: String, cursor: String?): PagedResult<Media> = withContext(Dispatchers.Default) {
        val q = query.trim()
        val matches = catalog.filter { media ->
            val tags = genreTagsById[media.id].orEmpty()
            media.title.contains(q, ignoreCase = true) ||
                media.overview.contains(q, ignoreCase = true) ||
                media.type.equals(q, ignoreCase = true) ||
                tags.any { it.contains(q, ignoreCase = true) }
        }
        PagedResult(items = matches, nextCursor = null, hasMore = false)
    }

    override suspend fun getDetail(id: String): MediaDetail = withContext(Dispatchers.IO) {
        val media = catalog.firstOrNull { it.id == id } ?: throw NoSuchElementException("Content not found")
        val seasons = if (media.type.equals("series", ignoreCase = true)) {
            listOf(
                Season(
                    seasonNumber = 1,
                    title = "Season 1",
                    episodes = listOf(
                        Episode("${media.id}-s1e1", 1, 1, "Pilot Signal", media.overview, 2880L),
                        Episode("${media.id}-s1e2", 1, 2, "Quiet Threshold", "New evidence shifts the course of the investigation.", 3000L),
                        Episode("${media.id}-s1e3", 1, 3, "Zero Meridian", "Tensions rise as the team reaches the boundary.", 3120L)
                    )
                ),
                Season(
                    seasonNumber = 2,
                    title = "Season 2",
                    episodes = listOf(
                        Episode("${media.id}-s2e1", 2, 1, "Return Vector", "Months later, an unexpected transmission reopens the mission.", 3060L),
                        Episode("${media.id}-s2e2", 2, 2, "Echo Chamber", "Alliances are tested when the truth surfaces.", 2940L)
                    )
                )
            )
        } else emptyList()
        MediaDetail(
            media = media,
            genres = genreTagsById[media.id] ?: listOf(if (media.type == "series") "Series" else "Movie", "Drama"),
            seasons = seasons,
            related = catalog.filter { it.id != id }.take(5)
        )
    }

    override suspend fun getStream(id: String, episodeId: String?): StreamSource {
        throw IllegalStateException("Playback API contract has not been connected. The player micro-zones and multi-codec pipeline are ready for the provider adapter.")
    }

    override fun observeMyListIds(): Flow<Set<String>> = savedMediaById.map { it.keys }

    override fun observeMyListMedia(): Flow<List<Media>> = savedMediaById.map { it.values.toList() }

    override fun observeContinueWatching(): Flow<List<WatchProgress>> = continueWatchingFlow.asStateFlow()

    override suspend fun getMyListIds(): Set<String> = savedMediaById.value.keys

    override suspend fun toggleMyList(media: Media): Set<String> = withContext(Dispatchers.IO) {
        val updated = savedMediaById.value.toMutableMap()
        if (updated.containsKey(media.id)) updated.remove(media.id) else updated[media.id] = media
        savedMediaById.value = updated
        prefs.edit().putStringSet("my_list", updated.keys.toSet()).apply()
        updated.keys.toSet()
    }

    override suspend fun saveWatchProgress(progress: WatchProgress) = withContext(Dispatchers.IO) {
        val current = continueWatchingFlow.value.filterNot { it.media.id == progress.media.id }
        val updated = listOf(progress) + current.take(19)
        continueWatchingFlow.value = updated
        persistProgress(updated)
    }
}
