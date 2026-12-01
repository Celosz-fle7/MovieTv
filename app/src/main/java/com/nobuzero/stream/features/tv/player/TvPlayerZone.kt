package com.nobuzero.stream.features.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.tv.player.controlbar.PlayerControlBarSubZone
import com.nobuzero.stream.features.tv.player.popup.PlayerTrackPopupSubZone
import com.nobuzero.stream.features.tv.player.surface.PlayerSurfaceSubZone
import com.nobuzero.stream.player.PlayerController
import com.nobuzero.stream.player.PlayerRuntimeState
import com.nobuzero.stream.presentation.PlayerPopupZone
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun TvPlayerZone(
    playerState: PlayerRuntimeState,
    playerController: PlayerController,
    vm: StreamViewModel
) {
    val playerSlice by vm.playerControllerZone.slice.collectAsStateWithLifecycle()
    val detailSlice by vm.detailController.slice.collectAsStateWithLifecycle()
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        PlayerSurfaceSubZone(
            playerController = playerController,
            isBuffering = playerState.isBuffering,
            onSurfaceTap = { vm.dispatch(StreamIntent.TogglePlayerControls) }
        )

        if (playerSlice.controlsVisible) {
            PlayerControlBarSubZone(
                title = detailSlice.selected?.title.orEmpty(),
                seekStepSeconds = settingsSlice.settings.seekStepSeconds,
                pendingFocusRestoreKey = playerSlice.pendingFocusRestoreKey,
                activePopup = playerSlice.activePopup,
                playerState = playerState,
                playerController = playerController,
                vm = vm,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        when (playerSlice.activePopup) {
            PlayerPopupZone.QUALITY -> PlayerTrackPopupSubZone(
                title = "Video Quality",
                zoneId = ZoneIds.PLAYER_POPUP_QUALITY,
                options = playerState.qualityOptions.map { it.id to it.label },
                selectedId = playerState.selectedQualityId,
                vm = vm,
                onSelect = { playerController.selectQuality(it); vm.dispatch(StreamIntent.ClosePlayerPopup) },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                modifier = Modifier.align(Alignment.CenterEnd).padding(24.dp)
            )
            PlayerPopupZone.SUBTITLE -> PlayerTrackPopupSubZone(
                title = "Subtitles",
                zoneId = ZoneIds.PLAYER_POPUP_SUBTITLE,
                options = playerState.subtitleOptions.map { it.id to it.label },
                selectedId = playerState.selectedSubtitleId,
                vm = vm,
                onSelect = { playerController.selectSubtitle(it); vm.dispatch(StreamIntent.ClosePlayerPopup) },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                modifier = Modifier.align(Alignment.CenterEnd).padding(24.dp)
            )
            PlayerPopupZone.AUDIO -> PlayerTrackPopupSubZone(
                title = "Audio Track",
                zoneId = ZoneIds.PLAYER_POPUP_AUDIO,
                options = playerState.audioOptions.map { it.id to it.label },
                selectedId = playerState.selectedAudioId,
                vm = vm,
                onSelect = { playerController.selectAudio(it); vm.dispatch(StreamIntent.ClosePlayerPopup) },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                modifier = Modifier.align(Alignment.CenterEnd).padding(24.dp)
            )
            PlayerPopupZone.MIRROR -> PlayerTrackPopupSubZone(
                title = "Stream Mirror",
                zoneId = ZoneIds.PLAYER_POPUP_MIRROR,
                options = (0 until playerState.totalMirrors).map { idx -> "m_$idx" to "Mirror Server ${idx + 1}" },
                selectedId = "m_${playerState.activeMirrorIndex}",
                vm = vm,
                onSelect = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                modifier = Modifier.align(Alignment.CenterEnd).padding(24.dp)
            )
            PlayerPopupZone.NONE -> Unit
        }
    }
}
