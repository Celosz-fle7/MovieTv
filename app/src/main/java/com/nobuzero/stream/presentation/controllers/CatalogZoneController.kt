package com.nobuzero.stream.presentation.controllers

import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLoadState
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.core.zone.ZoneSupervisor
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.MaturityFilter
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.StreamingRepository
import com.nobuzero.stream.domain.UserLibraryRepository
import com.nobuzero.stream.presentation.ZoneUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchZoneSlice(
    val query: String = "",
    val state: ZoneUiState = ZoneUiState.Empty,
    val results: List<Media> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val selectedGenre: String? = null,
    val genreChips: List<String> = listOf("Sci-Fi", "Drama", "Thriller", "Documentary", "Movie", "Series", "Kids")
)

/**
 * Isolated controller for Discover, Movies, Series, Search, and My List grid zones.
 */
class CatalogZoneController(
    private val scope: CoroutineScope,
    private val repository: StreamingRepository,
    private val libraryRepository: UserLibraryRepository?,
    private val zoneManager: ZoneManager,
    private val supervisor: ZoneSupervisor
) {
    private val _discover = MutableStateFlow(RailZoneSlice<Media>())
    val discover: StateFlow<RailZoneSlice<Media>> = _discover.asStateFlow()

    private val _movies = MutableStateFlow(RailZoneSlice<Media>())
    val movies: StateFlow<RailZoneSlice<Media>> = _movies.asStateFlow()

    private val _series = MutableStateFlow(RailZoneSlice<Media>())
    val series: StateFlow<RailZoneSlice<Media>> = _series.asStateFlow()

    private val _search = MutableStateFlow(SearchZoneSlice())
    val search: StateFlow<SearchZoneSlice> = _search.asStateFlow()

    private val _myList = MutableStateFlow(RailZoneSlice<Media>(ZoneUiState.Empty, emptyList()))
    val myList: StateFlow<RailZoneSlice<Media>> = _myList.asStateFlow()

    private val _myListIds = MutableStateFlow<Set<String>>(emptySet())
    val myListIds: StateFlow<Set<String>> = _myListIds.asStateFlow()

    @Volatile private var kidsModeActive: Boolean = false
    @Volatile private var maxMaturityRating: String = "18+"

    init {
        libraryRepository?.let { lib ->
            scope.launch { lib.observeMyListIds().collect { _myListIds.value = it } }
            scope.launch {
                lib.observeMyListMedia().collect { rawItems ->
                    val items = MaturityFilter.filterMedia(rawItems, kidsModeActive, maxMaturityRating)
                    val z = if (items.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(items.size)
                    zoneManager.setLoadState(ZoneIds.TAB_MY_LIST, if (items.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(items.size))
                    _myList.value = RailZoneSlice(z, items)
                }
            }
        }
    }

    fun updateProfileMaturity(isKids: Boolean, maxRating: String) {
        kidsModeActive = isKids
        maxMaturityRating = maxRating
    }

    fun loadCategory(category: CatalogCategory, cursor: String? = null) {
        val (zoneId, flow) = when (category) {
            CatalogCategory.DISCOVER -> ZoneIds.TAB_DISCOVER to _discover
            CatalogCategory.MOVIES -> ZoneIds.TAB_MOVIES to _movies
            CatalogCategory.SERIES -> ZoneIds.TAB_SERIES to _series
        }
        supervisor.launchZone(
            zoneId = zoneId,
            onLoading = { flow.update { it.copy(state = ZoneUiState.Loading) } },
            onSuccess = {
                val page = repository.getCatalog(category, cursor)
                val filtered = MaturityFilter.filterMedia(page.items, kidsModeActive, maxMaturityRating)
                val z = if (filtered.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(filtered.size)
                zoneManager.setLoadState(zoneId, if (filtered.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(filtered.size))
                flow.value = RailZoneSlice(z, filtered)
            },
            onError = { msg -> flow.update { it.copy(state = ZoneUiState.Error(msg)) } }
        )
    }

    fun onSearchQueryChanged(query: String) {
        _search.update { it.copy(query = query, selectedGenre = if (query.isBlank()) null else it.selectedGenre) }
        val effectiveQuery = query.trim()
        if (effectiveQuery.isBlank()) {
            supervisor.cancelZone(ZoneIds.TAB_SEARCH)
            zoneManager.setLoadState(ZoneIds.TAB_SEARCH, ZoneLoadState.Empty)
            _search.update { it.copy(state = ZoneUiState.Empty, results = emptyList()) }
            return
        }
        supervisor.launchZone(
            zoneId = ZoneIds.TAB_SEARCH,
            staggerDelayMs = 260L,
            onLoading = { _search.update { it.copy(state = ZoneUiState.Loading) } },
            onSuccess = {
                val page = repository.search(effectiveQuery)
                val filtered = MaturityFilter.filterMedia(page.items, kidsModeActive, maxMaturityRating)
                val z = if (filtered.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(filtered.size)
                zoneManager.setLoadState(ZoneIds.TAB_SEARCH, if (filtered.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(filtered.size))
                _search.update { slice ->
                    val updatedRecents = if (effectiveQuery.length >= 2) {
                        (listOf(effectiveQuery) + slice.recentSearches.filterNot { it.equals(effectiveQuery, ignoreCase = true) }).take(6)
                    } else slice.recentSearches
                    slice.copy(state = z, results = filtered, recentSearches = updatedRecents)
                }
            },
            onError = { msg -> _search.update { it.copy(state = ZoneUiState.Error(msg)) } }
        )
    }

    fun onGenreChipSelected(genre: String?) {
        val next = if (_search.value.selectedGenre == genre) null else genre
        _search.update { it.copy(selectedGenre = next) }
        onSearchQueryChanged(next.orEmpty())
    }

    fun clearRecentSearches() {
        _search.update { it.copy(recentSearches = emptyList()) }
    }

    fun retry(zoneId: ZoneId) {
        when (zoneId) {
            ZoneIds.TAB_DISCOVER -> loadCategory(CatalogCategory.DISCOVER)
            ZoneIds.TAB_MOVIES -> loadCategory(CatalogCategory.MOVIES)
            ZoneIds.TAB_SERIES -> loadCategory(CatalogCategory.SERIES)
            ZoneIds.TAB_SEARCH -> onSearchQueryChanged(_search.value.query)
        }
    }

    fun toggleMyList(media: Media) {
        scope.launch {
            val lib = libraryRepository
            if (lib != null) {
                lib.toggleMyList(media)
            } else {
                val updated = _myListIds.value.toMutableSet().apply { if (!add(media.id)) remove(media.id) }
                _myListIds.value = updated
            }
        }
    }
}
