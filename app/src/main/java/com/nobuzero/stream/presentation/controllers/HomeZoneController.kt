package com.nobuzero.stream.presentation.controllers

import com.nobuzero.stream.core.zone.RenderPriority
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLoadState
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.core.zone.ZoneSupervisor
import com.nobuzero.stream.data.newtv.NewTvProvider
import com.nobuzero.stream.data.newtv.NewTvTabType
import com.nobuzero.stream.domain.GenreShelf
import com.nobuzero.stream.domain.MaturityFilter
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.StreamingRepository
import com.nobuzero.stream.domain.UserLibraryRepository
import com.nobuzero.stream.domain.WatchProgress
import com.nobuzero.stream.presentation.ZoneUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HeroZoneSlice(
    val state: ZoneUiState = ZoneUiState.Loading,
    val featured: Media? = null,
    val carousel: List<Media> = emptyList()
)

data class RailZoneSlice<T>(
    val state: ZoneUiState = ZoneUiState.Loading,
    val items: List<T> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false
)

data class HomeFilterSlice(
    val ottId: String = "nf",
    val tab: NewTvTabType = NewTvTabType.ALL
)

/**
 * Isolated Home state controller: manages active provider (`nf`/`pv`/`hs`),
 * provider sub-tab (`all`/`show`/`movie`), Hero, Continue Watching, and dynamic global Genre shelves.
 */
class HomeZoneController(
    private val scope: CoroutineScope,
    private val repository: StreamingRepository,
    private val newTvProvider: NewTvProvider? = null,
    private val libraryRepository: UserLibraryRepository?,
    private val zoneManager: ZoneManager,
    private val supervisor: ZoneSupervisor
) {
    private val _homeFilter = MutableStateFlow(HomeFilterSlice())
    val homeFilter: StateFlow<HomeFilterSlice> = _homeFilter.asStateFlow()

    private val _hero = MutableStateFlow(HeroZoneSlice())
    val hero: StateFlow<HeroZoneSlice> = _hero.asStateFlow()

    private val _shelves = MutableStateFlow(RailZoneSlice<GenreShelf>())
    val shelves: StateFlow<RailZoneSlice<GenreShelf>> = _shelves.asStateFlow()

    private val _trending = MutableStateFlow(RailZoneSlice<Media>())
    val trending: StateFlow<RailZoneSlice<Media>> = _trending.asStateFlow()

    private val _continueWatching = MutableStateFlow(RailZoneSlice<WatchProgress>(ZoneUiState.Empty, emptyList()))
    val continueWatching: StateFlow<RailZoneSlice<WatchProgress>> = _continueWatching.asStateFlow()

    private val _recommended = MutableStateFlow(RailZoneSlice<Media>())
    val recommended: StateFlow<RailZoneSlice<Media>> = _recommended.asStateFlow()

    @Volatile private var kidsModeActive: Boolean = false
    @Volatile private var maxMaturityRating: String = "18+"

    init {
        libraryRepository?.let { lib ->
            scope.launch {
                lib.observeContinueWatching().collect { rawList ->
                    val list = if (kidsModeActive) {
                        rawList.filter { MaturityFilter.isAllowed(it.media.maturityRating, maxMaturityRating) }
                    } else rawList
                    val z = if (list.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(list.size)
                    zoneManager.setLoadState(ZoneIds.HOME_RAIL_CONTINUE_WATCHING, if (list.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(list.size))
                    _continueWatching.value = RailZoneSlice(z, list)
                }
            }
        }
    }

    fun updateProfileMaturity(isKids: Boolean, maxRating: String) {
        kidsModeActive = isKids
        maxMaturityRating = maxRating
    }

    fun selectProvider(ottId: String) {
        if (_homeFilter.value.ottId == ottId) return
        _homeFilter.update { it.copy(ottId = ottId, tab = NewTvTabType.ALL) }
        loadAllStaggered()
    }

    fun selectTab(tab: NewTvTabType) {
        if (_homeFilter.value.tab == tab) return
        _homeFilter.update { it.copy(tab = tab) }
        loadProviderShelves(0L)
    }

    fun loadAllStaggered() {
        if (newTvProvider != null) {
            loadProviderShelves(RenderPriority.P0_CRITICAL.staggerDelayMs)
        } else {
            loadFallbackHero(RenderPriority.P0_CRITICAL.staggerDelayMs)
            loadFallbackTrending(RenderPriority.P1_ABOVE_FOLD.staggerDelayMs)
            loadFallbackRecommended(RenderPriority.P2_BELOW_FOLD.staggerDelayMs)
        }
    }

    fun retry(zoneId: ZoneId) {
        if (newTvProvider != null) {
            loadProviderShelves(0L)
            return
        }
        when (zoneId) {
            ZoneIds.HOME_HERO -> loadFallbackHero(0L)
            ZoneIds.HOME_RAIL_TRENDING -> loadFallbackTrending(0L)
            ZoneIds.HOME_RAIL_POPULAR -> loadFallbackRecommended(0L)
        }
    }

    private fun loadProviderShelves(delayMs: Long) {
        val provider = newTvProvider ?: return
        val active = _homeFilter.value
        supervisor.launchZone(
            zoneId = ZoneIds.HOME_HERO,
            staggerDelayMs = delayMs,
            onLoading = {
                _hero.update { it.copy(state = ZoneUiState.Loading) }
                _shelves.update { it.copy(state = ZoneUiState.Loading) }
                _trending.update { it.copy(state = ZoneUiState.Loading) }
                _recommended.update { it.copy(state = ZoneUiState.Loading) }
            },
            onSuccess = {
                val pageData = provider.loadProviderPage(active.ottId, active.tab)
                val filteredHeroes = MaturityFilter.filterMedia(pageData.heroItems, kidsModeActive, maxMaturityRating)
                val curatedShelves = pageData.shelves.mapNotNull { shelf ->
                    val filteredItems = MaturityFilter.filterMedia(shelf.items, kidsModeActive, maxMaturityRating)
                    if (filteredItems.isEmpty()) null else shelf.copy(items = filteredItems)
                }
                val featured = filteredHeroes.firstOrNull() ?: curatedShelves.firstOrNull()?.items?.firstOrNull()
                val heroState = if (featured == null) ZoneUiState.Empty else ZoneUiState.Content(filteredHeroes.size)
                zoneManager.setLoadState(ZoneIds.HOME_HERO, if (featured == null) ZoneLoadState.Empty else ZoneLoadState.Content(filteredHeroes.size))
                _hero.value = HeroZoneSlice(heroState, featured, filteredHeroes)

                val shelvesState = if (curatedShelves.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(curatedShelves.size)
                zoneManager.setLoadState(ZoneIds.HOME_RAIL_TRENDING, if (curatedShelves.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(curatedShelves.size))
                _shelves.value = RailZoneSlice(shelvesState, curatedShelves)

                val firstRail = curatedShelves.firstOrNull()?.items.orEmpty()
                val secondRail = curatedShelves.drop(1).firstOrNull()?.items.orEmpty()
                _trending.value = RailZoneSlice(if (firstRail.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(firstRail.size), firstRail)
                _recommended.value = RailZoneSlice(if (secondRail.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(secondRail.size), secondRail)
                zoneManager.setLoadState(ZoneIds.HOME_RAIL_POPULAR, if (secondRail.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(secondRail.size))
            },
            onError = { msg ->
                _hero.update { it.copy(state = ZoneUiState.Error(msg)) }
                _shelves.update { it.copy(state = ZoneUiState.Error(msg)) }
                _trending.update { it.copy(state = ZoneUiState.Error(msg)) }
                _recommended.update { it.copy(state = ZoneUiState.Error(msg)) }
            }
        )
    }

    private fun loadFallbackHero(delayMs: Long) {
        supervisor.launchZone(
            zoneId = ZoneIds.HOME_HERO,
            staggerDelayMs = delayMs,
            onLoading = { _hero.update { it.copy(state = ZoneUiState.Loading) } },
            onSuccess = {
                val rawCarousel = repository.getHeroCarousel().ifEmpty { listOfNotNull(repository.getHero()) }
                val carousel = MaturityFilter.filterMedia(rawCarousel, kidsModeActive, maxMaturityRating)
                val featured = carousel.firstOrNull()
                val z = if (featured == null) ZoneUiState.Empty else ZoneUiState.Content(carousel.size)
                zoneManager.setLoadState(ZoneIds.HOME_HERO, if (featured == null) ZoneLoadState.Empty else ZoneLoadState.Content(carousel.size))
                _hero.value = HeroZoneSlice(z, featured, carousel)
            },
            onError = { msg -> _hero.update { it.copy(state = ZoneUiState.Error(msg)) } }
        )
    }

    private fun loadFallbackTrending(delayMs: Long) {
        supervisor.launchZone(
            zoneId = ZoneIds.HOME_RAIL_TRENDING,
            staggerDelayMs = delayMs,
            onLoading = { _trending.update { it.copy(state = ZoneUiState.Loading) } },
            onSuccess = {
                val list = MaturityFilter.filterMedia(repository.getTrending(), kidsModeActive, maxMaturityRating)
                val z = if (list.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(list.size)
                zoneManager.setLoadState(ZoneIds.HOME_RAIL_TRENDING, if (list.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(list.size))
                _trending.value = RailZoneSlice(z, list)
                if (list.isNotEmpty()) {
                    _shelves.value = RailZoneSlice(z, listOf(GenreShelf("trending", "Trending Now", items = list)))
                }
            },
            onError = { msg -> _trending.update { it.copy(state = ZoneUiState.Error(msg)) } }
        )
    }

    private fun loadFallbackRecommended(delayMs: Long) {
        supervisor.launchZone(
            zoneId = ZoneIds.HOME_RAIL_POPULAR,
            staggerDelayMs = delayMs,
            onLoading = { _recommended.update { it.copy(state = ZoneUiState.Loading) } },
            onSuccess = {
                val list = MaturityFilter.filterMedia(repository.getPopular(), kidsModeActive, maxMaturityRating)
                val z = if (list.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(list.size)
                zoneManager.setLoadState(ZoneIds.HOME_RAIL_POPULAR, if (list.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(list.size))
                _recommended.value = RailZoneSlice(z, list)
            },
            onError = { msg -> _recommended.update { it.copy(state = ZoneUiState.Error(msg)) } }
        )
    }
}
