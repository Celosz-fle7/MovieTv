package com.nobuzero.stream.presentation.controllers

import com.nobuzero.stream.core.zone.RenderPriority
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLoadState
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.core.zone.ZoneSupervisor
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
    val featured: Media? = null
)

data class RailZoneSlice<T>(
    val state: ZoneUiState = ZoneUiState.Loading,
    val items: List<T> = emptyList()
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

    init {
        libraryRepository?.let { lib ->
            scope.launch {
                lib.observeContinueWatching().collect { list ->
                    val z = if (list.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(list.size)
                    zoneManager.setLoadState(ZoneIds.HOME_RAIL_CONTINUE_WATCHING, if (list.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(list.size))
                    _continueWatching.value = RailZoneSlice(z, list)
                }
            }
        }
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
                val item = repository.getHero()
                val z = if (item == null) ZoneUiState.Empty else ZoneUiState.Content(1)
                zoneManager.setLoadState(ZoneIds.HOME_HERO, if (item == null) ZoneLoadState.Empty else ZoneLoadState.Content(1))
                _hero.value = HeroZoneSlice(z, item)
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
                val list = repository.getTrending()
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
                val list = repository.getPopular()
                val z = if (list.isEmpty()) ZoneUiState.Empty else ZoneUiState.Content(list.size)
                zoneManager.setLoadState(ZoneIds.HOME_RAIL_POPULAR, if (list.isEmpty()) ZoneLoadState.Empty else ZoneLoadState.Content(list.size))
                _recommended.value = RailZoneSlice(z, list)
            },
            onError = { msg -> _recommended.update { it.copy(state = ZoneUiState.Error(msg)) } }
        )
    }
}
