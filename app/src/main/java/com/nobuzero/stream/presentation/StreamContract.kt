package com.nobuzero.stream.presentation

import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.data.AppReleaseInfo
import com.nobuzero.stream.data.newtv.NewTvTabType
import com.nobuzero.stream.domain.AppSettings
import com.nobuzero.stream.domain.GenreShelf
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.presentation.controllers.SettingsSelectorPopup

sealed interface ZoneUiState {
    data object Loading : ZoneUiState
    data object Empty : ZoneUiState
    data class Content(val count: Int, val fromCache: Boolean = false) : ZoneUiState
    data class Error(val message: String, val recoverable: Boolean = true) : ZoneUiState
}

enum class AppDestination { HOME, DISCOVER, SEARCH, MY_LIST, MOVIES, SERIES, SETTINGS, PROFILE }

enum class PlayerPopupZone { NONE, QUALITY, SUBTITLE, AUDIO, MIRROR, EPISODES, SPEED }

data class ShellNavState(
    val destination: AppDestination = AppDestination.HOME,
    val activeZoneId: String? = null,
    val error: String? = null
)

data class AppUpdateUiState(
    val checking: Boolean = false,
    val popupVisible: Boolean = false,
    val availableRelease: AppReleaseInfo? = null,
    val upToDateVersion: String? = null,
    val downloading: Boolean = false,
    val downloadProgress: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

sealed interface StreamIntent {
    data object LoadHome : StreamIntent
    data class SelectHomeOtt(val ottId: String) : StreamIntent
    data class SelectHomeTab(val tab: NewTvTabType) : StreamIntent
    data class SelectDiscoverOtt(val ottId: String) : StreamIntent
    data class SelectDiscoverTab(val tab: NewTvTabType) : StreamIntent
    data class OpenGenreWindow(val shelf: GenreShelf, val ottId: String) : StreamIntent
    data object CloseGenreWindow : StreamIntent
    data class RetryZone(val zoneId: ZoneId) : StreamIntent
    data class Navigate(val destination: AppDestination) : StreamIntent
    data class SelectSubProvider(val networkId: String) : StreamIntent
    data class SearchChanged(val query: String) : StreamIntent
    data class SelectSearchGenre(val genre: String?) : StreamIntent
    data object ClearRecentSearches : StreamIntent
    data class SelectMedia(val media: Media, val sourceZone: ZoneId? = null) : StreamIntent
    data class PlayMedia(val media: Media, val sourceZone: ZoneId? = null, val episodeId: String? = null, val startPositionMs: Long = 0L) : StreamIntent
    data class SelectDetailSeason(val seasonIndex: Int) : StreamIntent
    data object CloseDetail : StreamIntent
    data object ToggleMyList : StreamIntent
    data class ToggleMediaMyList(val media: Media) : StreamIntent
    data class RequestPlayback(val episodeId: String? = null, val startPositionMs: Long = 0L) : StreamIntent
    data object ClosePlayer : StreamIntent
    data object TogglePlayerControls : StreamIntent
    data object TogglePlayerScreenLock : StreamIntent
    data object MarkIntroSkipped : StreamIntent
    data object DismissPlayerUpNext : StreamIntent
    data class OpenPlayerPopup(val popup: PlayerPopupZone, val triggerKey: String) : StreamIntent
    data object ClosePlayerPopup : StreamIntent
    data class SwitchProfile(val profileId: String) : StreamIntent
    data class ToggleProfileKids(val profileId: String) : StreamIntent
    data class SetProfilePin(val profileId: String, val pin: String?) : StreamIntent
    data object SignOutProfile : StreamIntent
    data class UpdateSettings(val transform: (AppSettings) -> AppSettings) : StreamIntent
    data class OpenSettingsSelector(val popup: SettingsSelectorPopup) : StreamIntent
    data object CloseSettingsSelector : StreamIntent
    data object ResetSettings : StreamIntent
    data object ClearAppCache : StreamIntent
    data class OnZoneItemFocused(val zoneId: ZoneId, val itemKey: String) : StreamIntent
    data object ClearFocusRestore : StreamIntent
    data object ClearSelection : StreamIntent
    data object ErrorDismissed : StreamIntent
    data class CheckAppUpdate(val openPopupIfUpToDate: Boolean = true) : StreamIntent
    data object DismissAppUpdatePopup : StreamIntent
}
