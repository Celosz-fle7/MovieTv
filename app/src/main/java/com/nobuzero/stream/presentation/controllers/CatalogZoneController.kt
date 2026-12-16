package com.nobuzero.stream.presentation.controllers

import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLoadState
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.core.zone.ZoneSupervisor
import com.nobuzero.stream.data.newtv.NewTvCatalogSpec
import com.nobuzero.stream.data.newtv.NewTvFilterQuery
import com.nobuzero.stream.data.newtv.NewTvProvider
import com.nobuzero.stream.data.newtv.NewTvTabType
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.GenreShelf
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
    val genreChips: List<String> = listOf("Action", "Comedy", "Horror", "Sci-Fi", "Crime", "Anime", "Thriller")
)

/**
 * Isolated controller for Discover (Top 10 per genre across 3 providers), Movies, Series, Search, and My List.
 */
class CatalogZoneController(
    private val scope: CoroutineScope,
    private val repository: StreamingRepository,
    private val newTvProvider: NewTvProvider? = null,
    private val libraryRepository: UserLibraryRepository?,
    private val zoneManager: ZoneManager,
    private val supervisor: ZoneSupervisor
) {
    private val _discover = MutableStateFlow(RailZoneSlice<Media>())
    val discover: StateFlow<RailZoneSlice<Media>> = _discover.asStateFlow()

    private val _discoverShelves = MutableStateFlow(RailZoneSlice<GenreShelf>())
    val discoverShelves: StateFlow<RailZoneSlice<GenreShelf>> = _discoverShelves.asStateFlow()

    private val _movies = MutableStateFlow(RailZoneSlice<Media>())
    val movies: StateFlow<RailZoneSlice<Media>> = _movies.asStateFlow()

    private val _series = MutableStateFlow(RailZoneSlice<Media>())
    val series: StateFlow<RailZoneSlice<Media>> = _series.asStateFlow()

    private val _filter = MutableStateFlow(NewTvFilterQuery())
    val filter: StateFlow<NewTvFilterQuery> = _filter.asStateFlow()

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

    fun selectSubProvider(
        networkId: String,
        category: CatalogCategory = CatalogCategory.DISCOVER,
        tab: NewTvTabType = NewTvTabType.ALL
    ) {
        val updated = _filter.value.copy(
            ottId = networkId,
            tab = tab,
            selectedGenre = null
        )
        _filter.value = updated
        loadCategory(category, updated.toCursor(), append = false)
    }

    fun selectDiscoverTab(tab: NewTvTabType, category: CatalogCategory = CatalogCategory.DISCOVER) {
        val updated = _filter.value.copy(tab = tab, selectedGenre = null)
        _filter.value = updated
        loadCategory(category, updated.toCursor(), append = false)
    }

    fun updateFilter(category: CatalogCategory, transform: (NewTvFilterQuery) -> NewTvFilterQuery) {
        val next = transform(_filter.value)
        _filter.value = next
        loadCategory(category, next.toCursor(), append = false)
    }

    fun loadNextPage(category: CatalogCategory) {
        val flow = flowFor(category)
        val nextCursor = flow.value.nextCursor ?: return
        loadCategory(category, nextCursor, append = true)
    }

    fun loadCategory(category: CatalogCategory, cursor: String? = null, append: Boolean = false) {
        val defaultTab = when (category) {
            CatalogCategory.MOVIES -> NewTvTabType.MOVIES
            CatalogCategory.SERIES -> NewTvTabType.SERIES
            CatalogCategory.DISCOVER -> _filter.value.tab
        }
        val effectiveFilter = if (cursor != null) {
            NewTvFilterQuery.parse(cursor, defaultTab).also { parsed ->
                if (!append) _filter.value = parsed
            }
        } else {
            val base = _filter.value.copy(tab = defaultTab)
            _filter.value = base
            base
        }
        val effectiveCursor = effectiveFilter.toCursor()
        val zoneId = zoneIdFor(category)
        val flow = flowFor(category)

        supervisor.launchZone(
            zoneId = zoneId,
            onLoading = {
                if (!append) {
                    flow.update { it.copy(state = ZoneUiState.Loading) }
                    if (category == CatalogCategory.DISCOVER) {
                        _discoverShelves.update { it.copy(state = ZoneUiState.Loading) }
                    }
                }
            },
            onSuccess = {
                if (category == CatalogCategory.DISCOVER && newTvProvider != null) {
                    val pageData = newTvProvider.loadProviderPage(effectiveFilter.ottId, effectiveFilter.tab)
                    val top10Shelves = NewTvCatalogSpec.buildTop10DiscoverShelves(pageData.shelves)
                        .mapNotNull { shelf ->
                            val items = MaturityFilter.filterMedia(shelf.items, kidsModeActive, maxMaturityRating)
                            if (items.isEmpty()) null else shelf.copy(items = items)
                        }
                    val flat = top10Shelves.flatMap { it.items }.distinctBy { it.id }
                    val z = if (top10Shelves.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(top10Shelves.size)
                    zoneManager.setLoadState(zoneId, if (top10Shelves.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(top10Shelves.size))
                    _discoverShelves.value = RailZoneSlice(z, top10Shelves)
                    _discover.value = RailZoneSlice(if (flat.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(flat.size), flat)
                } else {
                    val page = repository.getCatalog(category, effectiveCursor)
                    val filtered = MaturityFilter.filterMedia(page.items, kidsModeActive, maxMaturityRating)
                    val merged = if (append) (flow.value.items + filtered).distinctBy { it.id } else filtered
                    val z = if (merged.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(merged.size)
                    zoneManager.setLoadState(zoneId, if (merged.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(merged.size))
                    flow.value = RailZoneSlice(
                        state = z,
                        items = merged,
                        nextCursor = page.nextCursor,
                        hasMore = page.hasMore
                    )
                    if (category == CatalogCategory.DISCOVER) {
                        val fallbackTop10 = if (merged.isEmpty()) emptyList() else listOf(
                            GenreShelf("discover_top10", "Top 10 · Discover", items = merged.take(10), isTop10 = true)
                        )
                        _discoverShelves.value = RailZoneSlice(z, fallbackTop10)
                    }
                }
            },
            onError = { msg ->
                if (!append) {
                    flow.update { it.copy(state = ZoneUiState.Error(msg)) }
                    if (category == CatalogCategory.DISCOVER) {
                        _discoverShelves.update { it.copy(state = ZoneUiState.Error(msg)) }
                    }
                }
            }
        )
    }

    private fun zoneIdFor(category: CatalogCategory): ZoneId = when (category) {
        CatalogCategory.DISCOVER -> ZoneIds.TAB_DISCOVER
        CatalogCategory.MOVIES -> ZoneIds.TAB_MOVIES
        CatalogCategory.SERIES -> ZoneIds.TAB_SERIES
    }

    private fun flowFor(category: CatalogCategory): MutableStateFlow<RailZoneSlice<Media>> = when (category) {
        CatalogCategory.DISCOVER -> _discover
        CatalogCategory.MOVIES -> _movies
        CatalogCategory.SERIES -> _series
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
            ZoneIds.TAB_DISCOVER -> loadCategory(CatalogCategory.DISCOVER, _filter.value.toCursor())
            ZoneIds.TAB_MOVIES -> loadCategory(CatalogCategory.MOVIES, _filter.value.copy(tab = NewTvTabType.MOVIES).toCursor())
            ZoneIds.TAB_SERIES -> loadCategory(CatalogCategory.SERIES, _filter.value.copy(tab = NewTvTabType.SERIES).toCursor())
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
