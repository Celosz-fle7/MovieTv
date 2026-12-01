package com.nobuzero.stream.presentation.controllers

import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLoadState
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.core.zone.ZoneSupervisor
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.StreamingRepository
import com.nobuzero.stream.domain.UserLibraryRepository
import com.nobuzero.stream.presentation.ZoneUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchZoneSlice(
    val query: String = "",
    val state: ZoneUiState = ZoneUiState.Empty,
    val results: List<Media> = emptyList()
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

    init {
        libraryRepository?.let { lib ->
            scope.launch { lib.observeMyListIds().collect { _myListIds.value = it } }
            scope.launch {
                lib.observeMyListMedia().collect { items ->
                    val z = if (items.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(items.size)
                    zoneManager.setLoadState(ZoneIds.TAB_MY_LIST, if (items.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(items.size))
                    _myList.value = RailZoneSlice(z, items)
                }
            }
        }
    }

    fun loadCategory(category: CatalogCategory) {
        val (zoneId, flow) = when (category) {
            CatalogCategory.DISCOVER -> ZoneIds.TAB_DISCOVER to _discover
            CatalogCategory.MOVIES -> ZoneIds.TAB_MOVIES to _movies
            CatalogCategory.SERIES -> ZoneIds.TAB_SERIES to _series
        }
        supervisor.launchZone(
            zoneId = zoneId,
            onLoading = { flow.update { it.copy(state = ZoneUiState.Loading) } },
            onSuccess = {
                val page = repository.getCatalog(category)
                val z = if (page.items.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(page.items.size)
                zoneManager.setLoadState(zoneId, if (page.items.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(page.items.size))
                flow.value = RailZoneSlice(z, page.items)
            },
            onError = { msg -> flow.update { it.copy(state = ZoneUiState.Error(msg)) } }
        )
    }

    fun onSearchQueryChanged(query: String) {
        _search.update { it.copy(query = query) }
        if (query.isBlank()) {
            supervisor.cancelZone(ZoneIds.TAB_SEARCH)
            zoneManager.setLoadState(ZoneIds.TAB_SEARCH, ZoneLoadState.Empty)
            _search.value = SearchZoneSlice(query = query, state = ZoneUiState.Empty, results = emptyList())
            return
        }
        supervisor.launchZone(
            zoneId = ZoneIds.TAB_SEARCH,
            staggerDelayMs = 300L,
            onLoading = { _search.update { it.copy(state = ZoneUiState.Loading) } },
            onSuccess = {
                val page = repository.search(query)
                val z = if (page.items.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(page.items.size)
                zoneManager.setLoadState(ZoneIds.TAB_SEARCH, if (page.items.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(page.items.size))
                _search.update { it.copy(state = z, results = page.items) }
            },
            onError = { msg -> _search.update { it.copy(state = ZoneUiState.Error(msg)) } }
        )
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
