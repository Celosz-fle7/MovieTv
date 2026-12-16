package com.nobuzero.stream.core.zone

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@JvmInline
value class ZoneId(val value: String)

/**
 * Staggered rendering & fetch priority so critical above-the-fold zones paint first
 * without starving low-RAM Android TV CPUs or congesting upstream APIs.
 */
enum class RenderPriority(val order: Int, val staggerDelayMs: Long) {
    P0_CRITICAL(0, 0L),       // Hero Banner & Active Navigation
    P1_ABOVE_FOLD(1, 40L),    // Continue Watching & First Rail (Trending)
    P2_BELOW_FOLD(2, 160L),   // Recommended / Popular / Secondary Rails
    P3_ON_DEMAND(3, 0L)       // Category Grids, Detail, Profile, Settings, Popups
}

/**
 * 3-Tier Canonical Zone Registry: Macro Feature -> Sub-Zone -> Micro-Zone.
 */
object ZoneIds {
    // TV Shell & Sidebar
    val TV_SHELL_TOP_BAR = ZoneId("tv.shell.top_bar")
    val TV_SHELL_NETWORK_BANNER = ZoneId("tv.shell.network_banner")
    val NAV_TV_SIDEBAR = ZoneId("tv.sidebar.nav")
    val TV_SIDEBAR_PROFILE = ZoneId("tv.sidebar.profile")

    // Mobile Navigation & Home
    val NAV_MOBILE_BOTTOM = ZoneId("mobile.nav.bottom")
    val MOBILE_HOME_TOP_BAR = ZoneId("mobile.home.top_bar")
    val MOBILE_HOME_CATEGORY_PILLS = ZoneId("mobile.home.category_pills")
    val HOME_SEARCH_BAR = ZoneId("home.search.bar")

    // Shared Home Content Micro-Zones
    val HOME_HERO = ZoneId("home.hero.banner")
    val HOME_HERO_CTA = ZoneId("home.hero.cta")
    val HOME_RAIL_CONTINUE_WATCHING = ZoneId("home.rail.continue_watching")
    val HOME_RAIL_TRENDING = ZoneId("home.rail.trending")
    val HOME_RAIL_POPULAR = ZoneId("home.rail.popular")

    // Category / Grid Tabs
    val TAB_DISCOVER = ZoneId("tab.discover.grid")
    val TAB_MOVIES = ZoneId("tab.movies.grid")
    val TAB_SERIES = ZoneId("tab.series.grid")
    val TAB_SEARCH = ZoneId("tab.search.grid")
    val TAB_MY_LIST = ZoneId("tab.my_list.grid")
    val GENRE_WINDOW = ZoneId("genre.window.grid")

    // Detail Sub-Zones
    val DETAIL_ROOT = ZoneId("detail.root")
    val DETAIL_ACTIONS = ZoneId("detail.actions")
    val DETAIL_SEASONS = ZoneId("detail.seasons")
    val DETAIL_RELATED = ZoneId("detail.related")

    // Player Micro-Zones
    val PLAYER_SURFACE = ZoneId("player.surface")
    val PLAYER_CONTROL_BAR = ZoneId("player.control_bar")
    val PLAYER_POPUP_QUALITY = ZoneId("player.popup.quality")
    val PLAYER_POPUP_SUBTITLE = ZoneId("player.popup.subtitle")
    val PLAYER_POPUP_AUDIO = ZoneId("player.popup.audio")
    val PLAYER_POPUP_MIRROR = ZoneId("player.popup.mirror")
    val PLAYER_POPUP_EPISODES = ZoneId("player.popup.episodes")
    val PLAYER_POPUP_SPEED = ZoneId("player.popup.speed")
    val PLAYER_SKIP_MARKER = ZoneId("player.skip_marker")
    val PLAYER_UP_NEXT = ZoneId("player.up_next")
    val PLAYER_SCREEN_LOCK = ZoneId("player.screen_lock")
    val SEARCH_RECENT = ZoneId("search.recent")
    val SEARCH_GENRE_CHIPS = ZoneId("search.genre_chips")
    val PROFILE_PIN_DIALOG = ZoneId("profile.pin_dialog")

    // Profile Sub-Zones (6 sub-zones)
    val TAB_PROFILE = ZoneId("profile.root")
    val PROFILE_IDENTITY = ZoneId("profile.account_identity")
    val PROFILE_SWITCHER = ZoneId("profile.switcher")
    val PROFILE_MY_LIST = ZoneId("profile.my_list")
    val PROFILE_HISTORY = ZoneId("profile.watch_history")
    val PROFILE_DOWNLOADS = ZoneId("profile.offline_downloads")
    val PROFILE_DEVICES = ZoneId("profile.devices_activity")

    // Settings Sub-Zones (7 sub-zones)
    val TAB_SETTINGS = ZoneId("settings.root")
    val SETTINGS_PLAYBACK = ZoneId("settings.playback_engine")
    val SETTINGS_CODEC = ZoneId("settings.codec_decoder")
    val SETTINGS_SUBTITLE_AUDIO = ZoneId("settings.subtitle_audio")
    val SETTINGS_NETWORK = ZoneId("settings.network_mirrors")
    val SETTINGS_STORAGE = ZoneId("settings.storage_cache")
    val SETTINGS_APPEARANCE = ZoneId("settings.appearance_lang")
    val SETTINGS_SYSTEM = ZoneId("settings.system_updates")
    val SETTINGS_POPUP_SELECTOR = ZoneId("settings.popup.selector")

    // System Dialog
    val SYSTEM_ERROR_DIALOG = ZoneId("system.error_dialog")

    val ALL_STATIC_ZONES: List<ZoneId> = listOf(
        TV_SHELL_TOP_BAR, TV_SHELL_NETWORK_BANNER, NAV_TV_SIDEBAR, TV_SIDEBAR_PROFILE,
        NAV_MOBILE_BOTTOM, MOBILE_HOME_TOP_BAR, MOBILE_HOME_CATEGORY_PILLS, HOME_SEARCH_BAR,
        HOME_HERO, HOME_HERO_CTA, HOME_RAIL_CONTINUE_WATCHING, HOME_RAIL_TRENDING, HOME_RAIL_POPULAR,
        TAB_DISCOVER, TAB_MOVIES, TAB_SERIES, TAB_SEARCH, TAB_MY_LIST, GENRE_WINDOW,
        DETAIL_ROOT, DETAIL_ACTIONS, DETAIL_SEASONS, DETAIL_RELATED,
        PLAYER_SURFACE, PLAYER_CONTROL_BAR, PLAYER_POPUP_QUALITY, PLAYER_POPUP_SUBTITLE, PLAYER_POPUP_AUDIO, PLAYER_POPUP_MIRROR,
        PLAYER_POPUP_EPISODES, PLAYER_POPUP_SPEED,
        PLAYER_SKIP_MARKER, PLAYER_UP_NEXT, PLAYER_SCREEN_LOCK, SEARCH_RECENT, SEARCH_GENRE_CHIPS, PROFILE_PIN_DIALOG,
        TAB_PROFILE, PROFILE_IDENTITY, PROFILE_SWITCHER, PROFILE_MY_LIST, PROFILE_HISTORY, PROFILE_DOWNLOADS, PROFILE_DEVICES,
        TAB_SETTINGS, SETTINGS_PLAYBACK, SETTINGS_CODEC, SETTINGS_SUBTITLE_AUDIO, SETTINGS_NETWORK,
        SETTINGS_STORAGE, SETTINGS_APPEARANCE, SETTINGS_SYSTEM, SETTINGS_POPUP_SELECTOR,
        SYSTEM_ERROR_DIALOG
    )
}

enum class ZoneLifecycle { CREATED, VISIBLE, HIDDEN, DISPOSED }

sealed interface ZoneLoadState {
    data object Idle : ZoneLoadState
    data object Loading : ZoneLoadState
    data class Content(val itemCount: Int, val fromCache: Boolean = false) : ZoneLoadState
    data object Empty : ZoneLoadState
    data class Error(val message: String, val recoverable: Boolean = true) : ZoneLoadState
}

data class ZoneSnapshot(
    val id: ZoneId,
    val lifecycle: ZoneLifecycle,
    val loadState: ZoneLoadState = ZoneLoadState.Idle,
    val priority: RenderPriority = RenderPriority.P3_ON_DEMAND,
    val lastFocusedKey: String? = null,
    val revision: Long = 0L
)

class ZoneManager {
    private val mutableZones = MutableStateFlow<Map<ZoneId, ZoneSnapshot>>(emptyMap())
    val zones: StateFlow<Map<ZoneId, ZoneSnapshot>> = mutableZones.asStateFlow()

    fun registerAll(ids: Iterable<ZoneId>) {
        mutableZones.update { current ->
            val next = current.toMutableMap()
            ids.forEach { id ->
                if (!next.containsKey(id)) {
                    next[id] = ZoneSnapshot(id, ZoneLifecycle.CREATED)
                }
            }
            next
        }
    }

    fun register(id: ZoneId, priority: RenderPriority = RenderPriority.P3_ON_DEMAND) {
        mutableZones.update { current ->
            if (current.containsKey(id)) current
            else current + (id to ZoneSnapshot(id, ZoneLifecycle.CREATED, priority = priority))
        }
    }

    fun snapshot(id: ZoneId): ZoneSnapshot? = mutableZones.value[id]

    fun setLifecycle(id: ZoneId, lifecycle: ZoneLifecycle) = update(id) {
        it.copy(lifecycle = lifecycle, revision = it.revision + 1)
    }

    fun setLoadState(id: ZoneId, state: ZoneLoadState) = update(id) {
        it.copy(loadState = state, revision = it.revision + 1)
    }

    fun rememberFocus(id: ZoneId, key: String?) = update(id) {
        it.copy(lastFocusedKey = key)
    }

    fun unregister(id: ZoneId) {
        mutableZones.update { it - id }
    }

    private inline fun update(id: ZoneId, crossinline transform: (ZoneSnapshot) -> ZoneSnapshot) {
        mutableZones.update { current ->
            val existing = current[id] ?: ZoneSnapshot(id, ZoneLifecycle.CREATED)
            current + (id to transform(existing))
        }
    }
}
