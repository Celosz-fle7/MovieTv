package com.nobuzero.stream.features.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.Episode
import com.nobuzero.stream.features.tv.player.controlbar.PlayerControlBarSubZone
import com.nobuzero.stream.features.tv.player.popup.PlayerTrackPopupSubZone
import com.nobuzero.stream.features.tv.player.skip.PlayerSkipMarkerSubZone
import com.nobuzero.stream.features.tv.player.surface.PlayerSurfaceSubZone
import com.nobuzero.stream.features.tv.player.upnext.PlayerUpNextSubZone
import com.nobuzero.stream.player.PlayerController
import com.nobuzero.stream.player.PlayerRuntimeState
import com.nobuzero.stream.presentation.PlayerPopupZone
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import kotlinx.coroutines.delay

@Composable
fun TvPlayerZone(
    playerState: PlayerRuntimeState,
    playerController: PlayerController,
    vm: StreamViewModel
) {
    val playerSlice by vm.playerControllerZone.slice.collectAsStateWithLifecycle()
    val detailSlice by vm.detailController.slice.collectAsStateWithLifecycle()
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()

    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(playerState.isPlaying) {
        while (true) {
            val p = playerController.player
            positionMs = p.currentPosition.coerceAtLeast(0L)
            durationMs = p.duration.coerceAtLeast(0L)
            delay(500L)
        }
    }

    val nextEpisode: Episode? = remember(detailSlice.detail, playerSlice.currentEpisodeId) {
        val allEpisodes = detailSlice.detail?.seasons?.flatMap { it.episodes }.orEmpty()
        val currentIdx = allEpisodes.indexOfFirst { it.id == playerSlice.currentEpisodeId }
        if (currentIdx >= 0 && currentIdx + 1 < allEpisodes.size) allEpisodes[currentIdx + 1] else null
    }

    val mirrorBadges: Map<String, String> = remember(playerSlice.streamSource, playerState.totalMirrors, playerState.activeMirrorIndex) {
        val health = playerSlice.streamSource?.mirrorHealth.orEmpty().associateBy { it.index }
        (0 until playerState.totalMirrors).associate { idx ->
            val h = health[idx]
            val badge = when {
                h?.latencyMs != null -> "${h.latencyMs} ms · ${h.status}"
                h != null -> h.status
                idx == playerState.activeMirrorIndex -> "Active"
                else -> "Standby"
            }
            "m_$idx" to badge
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        PlayerSurfaceSubZone(
            playerController = playerController,
            isBuffering = playerState.isBuffering && !playerSlice.streamLoading,
            onSurfaceTap = { vm.dispatch(StreamIntent.TogglePlayerControls) }
        )

        if (playerSlice.streamLoading) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFFE50914))
            }
        } else if (playerSlice.streamError != null) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = playerSlice.streamError.orEmpty(),
                    color = Color(0xFFFF6B6B),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        PlayerSkipMarkerSubZone(
            marker = playerSlice.streamSource?.introMarker,
            positionMs = positionMs,
            alreadySkipped = playerSlice.introSkipped,
            autoSkipEnabled = settingsSlice.settings.autoSkipIntro,
            vm = vm,
            onSkipTo = { target -> playerController.player.seekTo(target) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 36.dp, bottom = 128.dp)
        )

        PlayerUpNextSubZone(
            nextEpisode = nextEpisode,
            remainingMs = (durationMs - positionMs).coerceAtLeast(0L),
            dismissed = playerSlice.upNextDismissed,
            autoplayEnabled = settingsSlice.settings.autoplayNextEpisode,
            vm = vm,
            onPlayNext = { ep -> vm.dispatch(StreamIntent.RequestPlayback(ep.id, 0L)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 36.dp, bottom = 128.dp)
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
                badges = mirrorBadges,
                onSelect = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                modifier = Modifier.align(Alignment.CenterEnd).padding(24.dp)
            )
            PlayerPopupZone.SPEED -> PlayerTrackPopupSubZone(
                title = "Playback Speed",
                zoneId = ZoneIds.PLAYER_POPUP_SPEED,
                options = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).map { it.toString() to "${it}x" },
                selectedId = playerState.playbackSpeed.toString(),
                vm = vm,
                onSelect = {
                    it.toFloatOrNull()?.let(playerController::setPlaybackSpeed)
                    vm.dispatch(StreamIntent.ClosePlayerPopup)
                },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                modifier = Modifier.align(Alignment.CenterEnd).padding(24.dp)
            )
            PlayerPopupZone.EPISODES -> PlayerTrackPopupSubZone(
                title = "Episodes",
                zoneId = ZoneIds.PLAYER_POPUP_EPISODES,
                options = detailSlice.detail?.seasons?.flatMap { it.episodes }.orEmpty()
                    .map { ep -> ep.id to "S${ep.seasonNumber}E${ep.episodeNumber} · ${ep.title}" },
                selectedId = playerSlice.currentEpisodeId.orEmpty(),
                vm = vm,
                onSelect = { epId ->
                    vm.dispatch(StreamIntent.ClosePlayerPopup)
                    vm.dispatch(StreamIntent.RequestPlayback(epId, 0L))
                },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                modifier = Modifier.align(Alignment.CenterEnd).padding(24.dp)
            )
            PlayerPopupZone.NONE -> Unit
        }
    }
}
