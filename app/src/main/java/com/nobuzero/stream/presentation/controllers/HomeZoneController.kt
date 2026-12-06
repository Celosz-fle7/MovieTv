package com.nobuzero.stream.presentation.controllers

import com.nobuzero.stream.core.zone.RenderPriority
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLoadState
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.core.zone.ZoneSupervisor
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

/**
 * Isolated Home state controller: Hero, Trending, Continue Watching, and Recommended
 * each own an independent StateFlow so updating one rail never recomposes sibling rails.
 */
class HomeZoneController(
    private val scope: CoroutineScope,
    private val repository: StreamingRepository,
    private val libraryRepository: UserLibraryRepository?,
    private val zoneManager: ZoneManager,
    private val supervisor: ZoneSupervisor
) {
    private val _hero = MutableStateFlow(HeroZoneSlice())
    val hero: StateFlow<HeroZoneSlice> = _hero.asStateFlow()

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

    fun loadAllStaggered() {
        loadHero(RenderPriority.P0_CRITICAL.staggerDelayMs)
        loadTrending(RenderPriority.P1_ABOVE_FOLD.staggerDelayMs)
        loadRecommended(RenderPriority.P2_BELOW_FOLD.staggerDelayMs)
    }

    fun retry(zoneId: ZoneId) {
        when (zoneId) {
            ZoneIds.HOME_HERO -> loadHero(0L)
            ZoneIds.HOME_RAIL_TRENDING -> loadTrending(0L)
            ZoneIds.HOME_RAIL_POPULAR -> loadRecommended(0L)
        }
    }

    private fun loadHero(delayMs: Long) {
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

    private fun loadTrending(delayMs: Long) {
        supervisor.launchZone(
            zoneId = ZoneIds.HOME_RAIL_TRENDING,
            staggerDelayMs = delayMs,
            onLoading = { _trending.update { it.copy(state = ZoneUiState.Loading) } },
            onSuccess = {
                val list = MaturityFilter.filterMedia(repository.getTrending(), kidsModeActive, maxMaturityRating)
                val z = if (list.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(list.size)
                zoneManager.setLoadState(ZoneIds.HOME_RAIL_TRENDING, if (list.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(list.size))
                _trending.value = RailZoneSlice(z, list)
            },
            onError = { msg -> _trending.update { it.copy(state = ZoneUiState.Error(msg)) } }
        )
    }

    private fun loadRecommended(delayMs: Long) {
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
