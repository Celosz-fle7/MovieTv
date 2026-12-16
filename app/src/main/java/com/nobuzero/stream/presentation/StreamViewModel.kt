package com.nobuzero.stream.presentation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nobuzero.stream.data.AppUpdateCheckResult
import com.nobuzero.stream.data.AppUpdateManager
import com.nobuzero.stream.data.newtv.NewTvProvider
import com.nobuzero.stream.data.newtv.NewTvTabType
import com.nobuzero.stream.core.back.BackManager
import com.nobuzero.stream.core.cache.NamespacedMemoryCache
import com.nobuzero.stream.core.decoder.DecoderCapabilityManager
import com.nobuzero.stream.core.focus.ZoneFocusManager
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLifecycle
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.core.zone.ZoneSupervisor
import com.nobuzero.stream.domain.AppPreferencesRepository
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.ProfileRepository
import com.nobuzero.stream.domain.StreamingRepository
import com.nobuzero.stream.domain.UserLibraryRepository
import com.nobuzero.stream.presentation.controllers.CatalogZoneController
import com.nobuzero.stream.presentation.controllers.DetailZoneController
import com.nobuzero.stream.presentation.controllers.HomeZoneController
import com.nobuzero.stream.presentation.controllers.PlayerZoneController
import com.nobuzero.stream.presentation.controllers.ProfileZoneController
import com.nobuzero.stream.presentation.controllers.SettingsZoneController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Root coordinator ViewModel delegating state and execution to 6 isolated feature controllers.
 * Each feature controller owns its own StateFlow and ZoneSupervisor coroutine boundary,
 * ensuring zero cascade failure and zero cross-zone Compose recomposition.
 */
class StreamViewModel(
    repository: StreamingRepository,
    newTvProvider: NewTvProvider? = null,
    libraryRepository: UserLibraryRepository? = null,
    profileRepository: ProfileRepository? = null,
    preferencesRepository: AppPreferencesRepository? = null,
    memoryCache: NamespacedMemoryCache = NamespacedMemoryCache(),
    decoderCapabilityManager: DecoderCapabilityManager = DecoderCapabilityManager(),
    val zoneManager: ZoneManager = ZoneManager(),
    val focusManager: ZoneFocusManager = ZoneFocusManager(),
    val backManager: BackManager = BackManager()
) : ViewModel() {

    private val supervisor = ZoneSupervisor(viewModelScope, zoneManager)

    private val _shell = MutableStateFlow(ShellNavState())
    val shell: StateFlow<ShellNavState> = _shell.asStateFlow()

    private val _updateState = MutableStateFlow(AppUpdateUiState())
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    val homeController = HomeZoneController(viewModelScope, repository, newTvProvider, libraryRepository, zoneManager, supervisor)
    val catalogController = CatalogZoneController(viewModelScope, repository, newTvProvider, libraryRepository, zoneManager, supervisor)
    val detailController = DetailZoneController(
        repository = repository,
        zoneManager = zoneManager,
        focusManager = focusManager,
        supervisor = supervisor,
        watchProgressLookup = { mediaId ->
            homeController.continueWatching.value.items.firstOrNull { it.media.id == mediaId }
        }
    )
    val playerControllerZone = PlayerZoneController(viewModelScope, repository, libraryRepository, zoneManager, focusManager)
    val profileController = ProfileZoneController(
        scope = viewModelScope,
        profileRepository = profileRepository,
        memoryCache = memoryCache,
        onProfileChanged = { profile ->
            val isKids = profile?.isKids ?: false
            val maxRating = profile?.maxMaturityRating ?: "18+"
            homeController.updateProfileMaturity(isKids, maxRating)
            catalogController.updateProfileMaturity(isKids, maxRating)
        },
        onReloadHome = { homeController.loadAllStaggered() }
    )
    val settingsController = SettingsZoneController(
        viewModelScope, preferencesRepository, decoderCapabilityManager, memoryCache, zoneManager, focusManager
    ) {
        homeController.loadAllStaggered()
    }

    init {
        zoneManager.registerAll(ZoneIds.ALL_STATIC_ZONES)
        configureZoneRoutes()
        configureBackStack()
        homeController.loadAllStaggered()
    }

    private fun configureZoneRoutes() {
        focusManager.registerRoute(ZoneIds.NAV_TV_SIDEBAR.value, ZoneFocusManager.Direction.RIGHT, ZoneIds.HOME_HERO.value)
        focusManager.registerRoute(ZoneIds.HOME_HERO.value, ZoneFocusManager.Direction.LEFT, ZoneIds.NAV_TV_SIDEBAR.value)
        focusManager.registerRoute(ZoneIds.HOME_HERO.value, ZoneFocusManager.Direction.DOWN, ZoneIds.HOME_RAIL_TRENDING.value)
        focusManager.registerRoute(ZoneIds.HOME_RAIL_TRENDING.value, ZoneFocusManager.Direction.UP, ZoneIds.HOME_HERO.value)
        focusManager.registerRoute(ZoneIds.HOME_RAIL_TRENDING.value, ZoneFocusManager.Direction.DOWN, ZoneIds.HOME_RAIL_CONTINUE_WATCHING.value)
        focusManager.registerRoute(ZoneIds.HOME_RAIL_CONTINUE_WATCHING.value, ZoneFocusManager.Direction.UP, ZoneIds.HOME_RAIL_TRENDING.value)
        focusManager.registerRoute(ZoneIds.HOME_RAIL_CONTINUE_WATCHING.value, ZoneFocusManager.Direction.DOWN, ZoneIds.HOME_RAIL_POPULAR.value)
        focusManager.registerRoute(ZoneIds.HOME_RAIL_POPULAR.value, ZoneFocusManager.Direction.UP, ZoneIds.HOME_RAIL_CONTINUE_WATCHING.value)
    }

    private fun configureBackStack() {
        backManager.register(BackManager.Layer.DIALOG) {
            if (_updateState.value.popupVisible && !_updateState.value.downloading) {
                dismissUpdatePopup(); true
            } else if (_shell.value.error != null) {
                dispatch(StreamIntent.ErrorDismissed); true
            } else false
        }
        backManager.register(BackManager.Layer.PLAYER_POPUP) {
            val p = playerControllerZone.slice.value
            if (p.visible && p.activePopup != PlayerPopupZone.NONE) {
                dispatch(StreamIntent.ClosePlayerPopup); true
            } else false
        }
        backManager.register(BackManager.Layer.SETTINGS_POPUP) {
            if (settingsController.slice.value.activeSelectorPopup != null) {
                dispatch(StreamIntent.CloseSettingsSelector); true
            } else false
        }
        backManager.register(BackManager.Layer.PLAYER) {
            val p = playerControllerZone.slice.value
            if (p.visible) {
                if (p.screenLocked) dispatch(StreamIntent.TogglePlayerScreenLock)
                else dispatch(StreamIntent.ClosePlayer)
                true
            } else false
        }
        backManager.register(BackManager.Layer.DETAIL) {
            if (detailController.slice.value.selected != null) {
                dispatch(StreamIntent.CloseDetail); true
            } else false
        }
        backManager.register(BackManager.Layer.ZONE) {
            if (catalogController.genreWindow.value.visible) {
                dispatch(StreamIntent.CloseGenreWindow); true
            } else false
        }
        backManager.register(BackManager.Layer.NAVIGATION) {
            if (_shell.value.destination != AppDestination.HOME) {
                dispatch(StreamIntent.Navigate(AppDestination.HOME)); true
            } else false
        }
    }

    fun dispatchBack(): Boolean = backManager.dispatchBack()

    fun hasActiveBackTarget(): Boolean =
        _updateState.value.popupVisible ||
            _shell.value.error != null ||
            playerControllerZone.slice.value.visible ||
            settingsController.slice.value.activeSelectorPopup != null ||
            detailController.slice.value.selected != null ||
            catalogController.genreWindow.value.visible ||
            _shell.value.destination != AppDestination.HOME

    fun dispatch(intent: StreamIntent) {
        when (intent) {
            StreamIntent.LoadHome -> homeController.loadAllStaggered()
            is StreamIntent.SelectHomeOtt -> homeController.selectProvider(intent.ottId)
            is StreamIntent.SelectHomeTab -> homeController.selectTab(intent.tab)
            is StreamIntent.SelectDiscoverOtt -> catalogController.selectSubProvider(intent.ottId, CatalogCategory.DISCOVER)
            is StreamIntent.SelectDiscoverTab -> catalogController.selectDiscoverTab(intent.tab, CatalogCategory.DISCOVER)
            is StreamIntent.OpenGenreWindow -> catalogController.openGenreWindow(intent.shelf, intent.ottId)
            StreamIntent.CloseGenreWindow -> catalogController.closeGenreWindow()
            is StreamIntent.RetryZone -> retryZone(intent.zoneId)
            is StreamIntent.Navigate -> navigateTo(intent.destination)
            is StreamIntent.SelectSubProvider -> {
                if (detailController.slice.value.selected != null) detailController.close()
                if (settingsController.slice.value.activeSelectorPopup != null) settingsController.closeSelectorPopup()
                _shell.update { it.copy(destination = AppDestination.DISCOVER, error = null) }
                catalogController.selectSubProvider(intent.networkId, CatalogCategory.DISCOVER)
            }
            is StreamIntent.SearchChanged -> catalogController.onSearchQueryChanged(intent.query)
            is StreamIntent.SelectSearchGenre -> catalogController.onGenreChipSelected(intent.genre)
            StreamIntent.ClearRecentSearches -> catalogController.clearRecentSearches()
            is StreamIntent.SelectMedia -> detailController.open(intent.media, intent.sourceZone)
            is StreamIntent.PlayMedia -> {
                detailController.open(intent.media, intent.sourceZone)
                playerControllerZone.requestPlayback(intent.media, intent.episodeId, intent.startPositionMs)
            }
            is StreamIntent.SelectDetailSeason -> detailController.selectSeason(intent.seasonIndex)
            StreamIntent.CloseDetail, StreamIntent.ClearSelection -> detailController.close()
            StreamIntent.ToggleMyList -> detailController.slice.value.selected?.let(catalogController::toggleMyList)
            is StreamIntent.ToggleMediaMyList -> catalogController.toggleMyList(intent.media)
            is StreamIntent.RequestPlayback -> {
                val media = detailController.slice.value.selected ?: return
                playerControllerZone.requestPlayback(media, intent.episodeId, intent.startPositionMs)
            }
            StreamIntent.ClosePlayer -> playerControllerZone.closePlayer()
            StreamIntent.TogglePlayerControls -> playerControllerZone.toggleControls()
            StreamIntent.TogglePlayerScreenLock -> playerControllerZone.toggleScreenLock()
            StreamIntent.MarkIntroSkipped -> playerControllerZone.markIntroSkipped()
            StreamIntent.DismissPlayerUpNext -> playerControllerZone.dismissUpNext()
            is StreamIntent.OpenPlayerPopup -> playerControllerZone.openPopup(intent.popup, intent.triggerKey)
            StreamIntent.ClosePlayerPopup -> playerControllerZone.closePopup()
            is StreamIntent.SwitchProfile -> profileController.switchProfile(intent.profileId)
            is StreamIntent.ToggleProfileKids -> profileController.toggleKidsMode(intent.profileId)
            is StreamIntent.SetProfilePin -> profileController.setPin(intent.profileId, intent.pin)
            StreamIntent.SignOutProfile -> profileController.signOutToGuest()
            is StreamIntent.UpdateSettings -> settingsController.updateSettings(intent.transform)
            is StreamIntent.OpenSettingsSelector -> settingsController.openSelectorPopup(intent.popup)
            StreamIntent.CloseSettingsSelector -> settingsController.closeSelectorPopup()
            StreamIntent.ResetSettings -> settingsController.resetDefaults()
            StreamIntent.ClearAppCache -> settingsController.clearCatalogCache()
            is StreamIntent.OnZoneItemFocused -> {
                zoneManager.rememberFocus(intent.zoneId, intent.itemKey)
                focusManager.remember(intent.zoneId.value, intent.itemKey)
                _shell.update { it.copy(activeZoneId = intent.zoneId.value) }
            }
            StreamIntent.ClearFocusRestore -> {
                playerControllerZone.clearFocusRestore()
                settingsController.clearFocusRestore()
            }
            StreamIntent.ErrorDismissed -> {
                zoneManager.setLifecycle(ZoneIds.SYSTEM_ERROR_DIALOG, ZoneLifecycle.HIDDEN)
                playerControllerZone.clearStreamError()
                _shell.update { it.copy(error = null) }
            }
            is StreamIntent.CheckAppUpdate -> checkAppUpdate(intent.openPopupIfUpToDate)
            StreamIntent.DismissAppUpdatePopup -> dismissUpdatePopup()
        }
    }

    fun checkAppUpdate(openPopupIfUpToDate: Boolean = true) {
        if (_updateState.value.checking || _updateState.value.downloading) return
        viewModelScope.launch {
            _updateState.update {
                it.copy(
                    checking = true,
                    popupVisible = if (openPopupIfUpToDate) true else it.popupVisible,
                    errorMessage = null,
                    statusMessage = "Memeriksa pembaruan terbaru..."
                )
            }
            when (val res = AppUpdateManager.checkLatestRelease()) {
                is AppUpdateCheckResult.UpdateAvailable -> {
                    _updateState.update {
                        it.copy(
                            checking = false,
                            popupVisible = true,
                            availableRelease = res.release,
                            upToDateVersion = null,
                            statusMessage = "Versi baru v${res.release.versionName} tersedia!",
                            errorMessage = null
                        )
                    }
                }
                is AppUpdateCheckResult.UpToDate -> {
                    _updateState.update {
                        it.copy(
                            checking = false,
                            popupVisible = openPopupIfUpToDate,
                            availableRelease = null,
                            upToDateVersion = res.currentVersion,
                            statusMessage = "Aplikasi sudah versi terbaru (v${res.currentVersion}).",
                            errorMessage = null
                        )
                    }
                }
                is AppUpdateCheckResult.Error -> {
                    _updateState.update {
                        it.copy(
                            checking = false,
                            popupVisible = openPopupIfUpToDate,
                            errorMessage = res.message,
                            statusMessage = "Gagal memeriksa update."
                        )
                    }
                }
            }
        }
    }

    fun startUpdateDownload(context: Context) {
        val release = _updateState.value.availableRelease ?: return
        if (_updateState.value.downloading) return
        viewModelScope.launch {
            _updateState.update {
                it.copy(
                    downloading = true,
                    downloadProgress = 0,
                    errorMessage = null,
                    statusMessage = "Mengunduh v${release.versionName}..."
                )
            }
            val res = AppUpdateManager.downloadAndInstall(context, release.apkUrl) { pct ->
                _updateState.update { cur -> cur.copy(downloadProgress = pct) }
            }
            res.fold(
                onSuccess = {
                    _updateState.update {
                        it.copy(
                            downloading = false,
                            downloadProgress = 100,
                            statusMessage = "Installer dibuka untuk v${release.versionName}"
                        )
                    }
                },
                onFailure = { err ->
                    _updateState.update {
                        it.copy(
                            downloading = false,
                            errorMessage = err.message ?: "Gagal mengunduh APK",
                            statusMessage = "Unduhan gagal."
                        )
                    }
                }
            )
        }
    }

    fun dismissUpdatePopup() {
        if (_updateState.value.downloading) return
        _updateState.update { it.copy(popupVisible = false) }
    }

    private fun navigateTo(destination: AppDestination) {
        if (detailController.slice.value.selected != null) detailController.close()
        if (settingsController.slice.value.activeSelectorPopup != null) settingsController.closeSelectorPopup()
        _shell.update { it.copy(destination = destination, error = null) }
        when (destination) {
            AppDestination.DISCOVER -> catalogController.loadCategory(
                CatalogCategory.DISCOVER,
                catalogController.filter.value.toCursor()
            )
            AppDestination.MOVIES -> catalogController.loadCategory(
                CatalogCategory.MOVIES,
                catalogController.filter.value.copy(tab = NewTvTabType.MOVIES, selectedGenre = null).toCursor()
            )
            AppDestination.SERIES -> catalogController.loadCategory(
                CatalogCategory.SERIES,
                catalogController.filter.value.copy(tab = NewTvTabType.SERIES, selectedGenre = null).toCursor()
            )
            else -> Unit
        }
    }

    private fun retryZone(zoneId: ZoneId) {
        when (zoneId) {
            ZoneIds.HOME_HERO, ZoneIds.HOME_RAIL_TRENDING, ZoneIds.HOME_RAIL_POPULAR -> homeController.retry(zoneId)
            ZoneIds.TAB_DISCOVER, ZoneIds.TAB_MOVIES, ZoneIds.TAB_SERIES, ZoneIds.TAB_SEARCH -> catalogController.retry(zoneId)
            ZoneIds.DETAIL_ROOT -> detailController.retry()
            else -> homeController.loadAllStaggered()
        }
    }

    fun recordWatchProgress(positionMs: Long, durationMs: Long) {
        val media = detailController.slice.value.selected ?: return
        playerControllerZone.recordWatchProgress(media, positionMs, durationMs)
    }

    override fun onCleared() {
        supervisor.cancelAll()
        super.onCleared()
    }

    class Factory(
        private val repository: StreamingRepository,
        private val newTvProvider: NewTvProvider? = null,
        private val libraryRepository: UserLibraryRepository? = null,
        private val profileRepository: ProfileRepository? = null,
        private val preferencesRepository: AppPreferencesRepository? = null,
        private val memoryCache: NamespacedMemoryCache = NamespacedMemoryCache(),
        private val decoderCapabilityManager: DecoderCapabilityManager = DecoderCapabilityManager(),
        private val zoneManager: ZoneManager = ZoneManager(),
        private val focusManager: ZoneFocusManager = ZoneFocusManager(),
        private val backManager: BackManager = BackManager()
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = StreamViewModel(
            repository, newTvProvider, libraryRepository, profileRepository, preferencesRepository,
            memoryCache, decoderCapabilityManager, zoneManager, focusManager, backManager
        ) as T
    }
}
