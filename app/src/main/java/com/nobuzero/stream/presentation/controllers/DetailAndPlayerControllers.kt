package com.nobuzero.stream.presentation.controllers

import com.nobuzero.stream.core.focus.ZoneFocusManager
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.core.zone.ZoneLifecycle
import com.nobuzero.stream.core.zone.ZoneLoadState
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.core.zone.ZoneSupervisor
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.MediaDetail
import com.nobuzero.stream.domain.StreamSource
import com.nobuzero.stream.domain.StreamingRepository
import com.nobuzero.stream.domain.UserLibraryRepository
import com.nobuzero.stream.domain.WatchProgress
import com.nobuzero.stream.presentation.PlayerPopupZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailZoneSlice(
    val selected: Media? = null,
    val detail: MediaDetail? = null,
    val selectedSeasonIndex: Int = 0,
    val resumeProgress: WatchProgress? = null,
    val loading: Boolean = false,
    val error: String? = null
)

data class PlayerZoneSlice(
    val visible: Boolean = false,
    val controlsVisible: Boolean = true,
    val screenLocked: Boolean = false,
    val activePopup: PlayerPopupZone = PlayerPopupZone.NONE,
    val currentEpisodeId: String? = null,
    val resumePositionMs: Long = 0L,
    val introSkipped: Boolean = false,
    val upNextDismissed: Boolean = false,
    val streamLoading: Boolean = false,
    val streamSource: StreamSource? = null,
    val streamError: String? = null,
    val pendingFocusRestoreKey: String? = null
)

class DetailZoneController(
    private val repository: StreamingRepository,
    private val zoneManager: ZoneManager,
    private val focusManager: ZoneFocusManager,
    private val supervisor: ZoneSupervisor,
    private val watchProgressLookup: (String) -> WatchProgress? = { null }
) {
    private val _slice = MutableStateFlow(DetailZoneSlice())
    val slice: StateFlow<DetailZoneSlice> = _slice.asStateFlow()

    fun open(media: Media, sourceZone: ZoneId?) {
        focusManager.pushModalZone(ZoneIds.DETAIL_ROOT.value, sourceZone?.value, media.id)
        val resume = watchProgressLookup(media.id)
        _slice.value = DetailZoneSlice(selected = media, resumeProgress = resume, selectedSeasonIndex = 0, loading = true)
        supervisor.launchZone(
            zoneId = ZoneIds.DETAIL_ROOT,
            onLoading = { _slice.update { it.copy(loading = true, error = null) } },
            onSuccess = {
                val detail = repository.getDetail(media.id)
                zoneManager.setLoadState(ZoneIds.DETAIL_ROOT, ZoneLoadState.Content(1))
                _slice.update { it.copy(detail = detail, loading = false, resumeProgress = watchProgressLookup(media.id)) }
            },
            onError = { msg -> _slice.update { it.copy(loading = false, error = msg) } }
        )
    }

    fun selectSeason(index: Int) {
        val count = _slice.value.detail?.seasons?.size ?: 0
        if (count <= 0) return
        _slice.update { it.copy(selectedSeasonIndex = index.coerceIn(0, count - 1)) }
    }

    fun retry() {
        val current = _slice.value.selected ?: return
        open(current, null)
    }

    fun close(): String? {
        supervisor.cancelZone(ZoneIds.DETAIL_ROOT)
        zoneManager.setLifecycle(ZoneIds.DETAIL_ROOT, ZoneLifecycle.HIDDEN)
        val restore = focusManager.popModalZone()
        _slice.value = DetailZoneSlice()
        return restore?.itemKey
    }
}

class PlayerZoneController(
    private val scope: CoroutineScope,
    private val repository: StreamingRepository,
    private val libraryRepository: UserLibraryRepository?,
    private val zoneManager: ZoneManager,
    private val focusManager: ZoneFocusManager
) {
    private val _slice = MutableStateFlow(PlayerZoneSlice())
    val slice: StateFlow<PlayerZoneSlice> = _slice.asStateFlow()

    fun requestPlayback(media: Media, episodeId: String? = null, startPositionMs: Long = 0L) {
        scope.launch {
            focusManager.pushModalZone(ZoneIds.PLAYER_CONTROL_BAR.value, ZoneIds.DETAIL_ACTIONS.value, "detail_play")
            zoneManager.setLifecycle(ZoneIds.PLAYER_SURFACE, ZoneLifecycle.VISIBLE)
            zoneManager.setLifecycle(ZoneIds.PLAYER_CONTROL_BAR, ZoneLifecycle.VISIBLE)
            _slice.update {
                it.copy(
                    visible = true,
                    controlsVisible = true,
                    screenLocked = false,
                    activePopup = PlayerPopupZone.NONE,
                    currentEpisodeId = episodeId,
                    resumePositionMs = startPositionMs.coerceAtLeast(0L),
                    introSkipped = false,
                    upNextDismissed = false,
                    streamLoading = true,
                    streamSource = null,
                    streamError = null
                )
            }
            runCatching { repository.getStream(media.id, episodeId) }
                .onSuccess { source ->
                    _slice.update {
                        it.copy(
                            streamLoading = false,
                            streamSource = source,
                            streamError = null
                        )
                    }
                }
                .onFailure { err ->
                    val msg = err.message?.takeIf { it.isNotBlank() && it.length < 160 } ?: "Playback unavailable"
                    _slice.update { it.copy(streamLoading = false, streamError = msg) }
                }
        }
    }

    fun toggleControls() {
        if (_slice.value.screenLocked) return
        _slice.update { it.copy(controlsVisible = !it.controlsVisible) }
    }

    fun toggleScreenLock() {
        _slice.update { current ->
            val nextLocked = !current.screenLocked
            zoneManager.setLifecycle(ZoneIds.PLAYER_SCREEN_LOCK, if (nextLocked) ZoneLifecycle.VISIBLE else ZoneLifecycle.HIDDEN)
            current.copy(
                screenLocked = nextLocked,
                controlsVisible = !nextLocked,
                activePopup = if (nextLocked) PlayerPopupZone.NONE else current.activePopup
            )
        }
    }

    fun markIntroSkipped() {
        zoneManager.setLifecycle(ZoneIds.PLAYER_SKIP_MARKER, ZoneLifecycle.HIDDEN)
        _slice.update { it.copy(introSkipped = true) }
    }

    fun dismissUpNext() {
        zoneManager.setLifecycle(ZoneIds.PLAYER_UP_NEXT, ZoneLifecycle.HIDDEN)
        _slice.update { it.copy(upNextDismissed = true) }
    }

    fun openPopup(popup: PlayerPopupZone, triggerKey: String) {
        if (_slice.value.screenLocked) return
        val popupZoneId = popupZoneId(popup) ?: return
        focusManager.pushModalZone(popupZoneId.value, ZoneIds.PLAYER_CONTROL_BAR.value, triggerKey)
        zoneManager.setLifecycle(popupZoneId, ZoneLifecycle.VISIBLE)
        _slice.update { it.copy(activePopup = popup, controlsVisible = true) }
    }

    fun closePopup() {
        val current = _slice.value.activePopup
        val popupZoneId = popupZoneId(current) ?: return
        zoneManager.setLifecycle(popupZoneId, ZoneLifecycle.HIDDEN)
        val restore = focusManager.popModalZone()
        _slice.update {
            it.copy(activePopup = PlayerPopupZone.NONE, pendingFocusRestoreKey = restore?.itemKey)
        }
    }

    fun closePlayer() {
        if (_slice.value.activePopup != PlayerPopupZone.NONE) closePopup()
        zoneManager.setLifecycle(ZoneIds.PLAYER_SURFACE, ZoneLifecycle.HIDDEN)
        zoneManager.setLifecycle(ZoneIds.PLAYER_CONTROL_BAR, ZoneLifecycle.HIDDEN)
        zoneManager.setLifecycle(ZoneIds.PLAYER_SKIP_MARKER, ZoneLifecycle.HIDDEN)
        zoneManager.setLifecycle(ZoneIds.PLAYER_UP_NEXT, ZoneLifecycle.HIDDEN)
        zoneManager.setLifecycle(ZoneIds.PLAYER_SCREEN_LOCK, ZoneLifecycle.HIDDEN)
        val restore = focusManager.popModalZone()
        _slice.value = PlayerZoneSlice(pendingFocusRestoreKey = restore?.itemKey)
    }

    fun clearFocusRestore() {
        _slice.update { it.copy(pendingFocusRestoreKey = null) }
    }

    fun clearStreamError() {
        _slice.update { it.copy(streamError = null) }
    }

    fun recordWatchProgress(media: Media, positionMs: Long, durationMs: Long) {
        if (positionMs <= 0L) return
        val epId = _slice.value.currentEpisodeId
        scope.launch {
            libraryRepository?.saveWatchProgress(
                WatchProgress(
                    media = media,
                    episodeId = epId,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    private fun popupZoneId(popup: PlayerPopupZone): ZoneId? = when (popup) {
        PlayerPopupZone.QUALITY -> ZoneIds.PLAYER_POPUP_QUALITY
        PlayerPopupZone.SUBTITLE -> ZoneIds.PLAYER_POPUP_SUBTITLE
        PlayerPopupZone.AUDIO -> ZoneIds.PLAYER_POPUP_AUDIO
        PlayerPopupZone.MIRROR -> ZoneIds.PLAYER_POPUP_MIRROR
        PlayerPopupZone.EPISODES -> ZoneIds.PLAYER_POPUP_EPISODES
        PlayerPopupZone.SPEED -> ZoneIds.PLAYER_POPUP_SPEED
        PlayerPopupZone.NONE -> null
    }
}
