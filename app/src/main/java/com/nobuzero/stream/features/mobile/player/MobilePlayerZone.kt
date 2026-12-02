package com.nobuzero.stream.features.mobile.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.AspectRatioFrameLayout
import com.nobuzero.stream.R
import com.nobuzero.stream.domain.PlayerUiConfig
import com.nobuzero.stream.domain.VideoFit
import com.nobuzero.stream.features.tv.player.surface.PlayerSurfaceSubZone
import com.nobuzero.stream.player.PlayerController
import com.nobuzero.stream.player.PlayerRuntimeState
import com.nobuzero.stream.presentation.PlayerPopupZone
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.AppTokens
import com.nobuzero.stream.ui.theme.NobuzeroTheme
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun MobilePlayerZone(
    playerState: PlayerRuntimeState,
    playerController: PlayerController,
    vm: StreamViewModel
) {
    val playerSlice by vm.playerControllerZone.slice.collectAsStateWithLifecycle()
    val detailSlice by vm.detailController.slice.collectAsStateWithLifecycle()
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()
    val playerUi = settingsSlice.settings.playerUi
    val tokens = NobuzeroTheme.tokens
    val controlsVisible = playerSlice.controlsVisible
    val seekMs = settingsSlice.settings.seekStepSeconds * 1_000L
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }

    val resizeMode = when (playerUi.videoFit) {
        VideoFit.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoFit.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        VideoFit.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    LaunchedEffect(controlsVisible, playerState.isPlaying) {
        if (controlsVisible) {
            while (true) {
                val p = playerController.player
                positionMs = p.currentPosition.coerceAtLeast(0L)
                durationMs = p.duration.coerceAtLeast(0L)
                delay(500)
            }
        }
    }

    LaunchedEffect(controlsVisible, playerState.isPlaying, playerSlice.activePopup, playerUi.autoHideControlsSeconds) {
        if (controlsVisible && playerState.isPlaying && playerSlice.activePopup == PlayerPopupZone.NONE) {
            delay(playerUi.autoHideControlsSeconds.coerceAtLeast(2) * 1_000L)
            vm.dispatch(StreamIntent.TogglePlayerControls)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        PlayerSurfaceSubZone(
            playerController = playerController,
            isBuffering = playerState.isBuffering,
            onSurfaceTap = {},
            resizeMode = resizeMode
        )

        if (!controlsVisible) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(playerUi.doubleTapSeek, playerUi.tapToPause, seekMs) {
                        detectTapGestures(
                            onTap = {
                                if (playerUi.tapToPause) playerController.togglePlayPause()
                                vm.dispatch(StreamIntent.TogglePlayerControls)
                            },
                            onDoubleTap = { offset ->
                                if (playerUi.doubleTapSeek) {
                                    playerController.seekBy(if (offset.x < size.width / 2f) -seekMs else seekMs)
                                }
                            }
                        )
                    }
            )
        }

        if (controlsVisible) {
            PlayerControls(
                title = detailSlice.selected?.title.orEmpty().ifBlank { "Now Playing" },
                playerState = playerState,
                playerUi = playerUi,
                tokens = tokens,
                positionMs = positionMs,
                durationMs = durationMs,
                seekStepSeconds = settingsSlice.settings.seekStepSeconds,
                onClose = { vm.dispatch(StreamIntent.ClosePlayer) },
                onTogglePlay = { playerController.togglePlayPause() },
                onSeekBy = { playerController.seekBy(it) },
                onOpenPopup = { popup -> vm.dispatch(StreamIntent.OpenPlayerPopup(popup, "mobile_popup")) },
                onBackgroundTap = { vm.dispatch(StreamIntent.TogglePlayerControls) }
            )
        }

        when (playerSlice.activePopup) {
            PlayerPopupZone.QUALITY -> MobileOptionSheet(
                title = "Video Quality",
                options = playerState.qualityOptions.map { it.id to it.label },
                selectedId = playerState.selectedQualityId,
                tokens = tokens,
                onSelect = { playerController.selectQuality(it); vm.dispatch(StreamIntent.ClosePlayerPopup) },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) }
            )
            PlayerPopupZone.SUBTITLE -> MobileOptionSheet(
                title = "Subtitles",
                options = playerState.subtitleOptions.map { it.id to it.label },
                selectedId = playerState.selectedSubtitleId,
                tokens = tokens,
                onSelect = { playerController.selectSubtitle(it); vm.dispatch(StreamIntent.ClosePlayerPopup) },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) }
            )
            PlayerPopupZone.AUDIO -> MobileOptionSheet(
                title = "Audio Track",
                options = playerState.audioOptions.map { it.id to it.label },
                selectedId = playerState.selectedAudioId,
                tokens = tokens,
                onSelect = { playerController.selectAudio(it); vm.dispatch(StreamIntent.ClosePlayerPopup) },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) }
            )
            PlayerPopupZone.MIRROR -> MobileOptionSheet(
                title = "Stream Mirror",
                options = (0 until playerState.totalMirrors).map { idx -> "m_$idx" to "Mirror Server ${idx + 1}" },
                selectedId = "m_${playerState.activeMirrorIndex}",
                tokens = tokens,
                onSelect = { vm.dispatch(StreamIntent.ClosePlayerPopup) },
                onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) }
            )
            PlayerPopupZone.NONE -> Unit
        }
    }
}

@Composable
private fun PlayerControls(
    title: String,
    playerState: PlayerRuntimeState,
    playerUi: PlayerUiConfig,
    tokens: AppTokens,
    positionMs: Long,
    durationMs: Long,
    seekStepSeconds: Int,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onOpenPopup: (PlayerPopupZone) -> Unit,
    onBackgroundTap: () -> Unit
) {
    val ratio = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x66000000))
    ) {
        Box(Modifier.fillMaxSize().clickable(onClick = onBackgroundTap))
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(title, color = tokens.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${playerState.streamFormat} · ${playerState.detectedCodecs.joinToString("/").uppercase()} · Mirror ${playerState.activeMirrorIndex + 1}/${playerState.totalMirrors}",
                    color = tokens.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            MobilePlayerChip(R.drawable.ic_player_close, "Close", tokens, onClose)
        }

        Spacer(Modifier.weight(1f))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(tokens.surface.copy(alpha = 0.85f))
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(if (playerState.isPlaying) R.drawable.ic_player_pause else R.drawable.ic_player_play),
                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().height(4.dp).background(tokens.surfaceElevated, RoundedCornerShape(2.dp))) {
                Box(Modifier.fillMaxWidth(ratio).height(4.dp).background(tokens.primary, RoundedCornerShape(2.dp)))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(positionMs), color = tokens.textSecondary, fontSize = 11.sp)
                Text(
                    if (playerUi.showRemainingTime) "-${formatTime((durationMs - positionMs).coerceAtLeast(0L))}" else formatTime(durationMs),
                    color = tokens.textSecondary,
                    fontSize = 11.sp
                )
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MobilePlayerChip(R.drawable.ic_player_rew10, "-${seekStepSeconds}s", tokens) { onSeekBy(-seekStepSeconds * 1_000L) }
                MobilePlayerChip(R.drawable.ic_player_ff10, "+${seekStepSeconds}s", tokens) { onSeekBy(seekStepSeconds * 1_000L) }
                MobilePlayerChip(R.drawable.ic_player_quality, playerState.qualityOptions.firstOrNull { it.id == playerState.selectedQualityId }?.label ?: "Quality", tokens) {
                    onOpenPopup(PlayerPopupZone.QUALITY)
                }
                MobilePlayerChip(R.drawable.ic_player_subtitle, "Subtitles", tokens) { onOpenPopup(PlayerPopupZone.SUBTITLE) }
                MobilePlayerChip(R.drawable.ic_player_audio, "Audio", tokens) { onOpenPopup(PlayerPopupZone.AUDIO) }
                if (playerState.totalMirrors > 1) {
                    MobilePlayerChip(R.drawable.ic_player_mirror, "Mirror", tokens) { onOpenPopup(PlayerPopupZone.MIRROR) }
                }
            }
            playerState.playbackError?.let { Text(it, color = tokens.danger, fontSize = 12.sp) }
        }
        }
    }
}

@Composable
private fun MobilePlayerChip(
    iconRes: Int,
    label: String,
    tokens: AppTokens,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.surface.copy(alpha = 0.9f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Image(painter = painterResource(iconRes), contentDescription = label, modifier = Modifier.size(16.dp))
        Text(label, color = tokens.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun MobileOptionSheet(
    title: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    tokens: AppTokens,
    onSelect: (String) -> Unit,
    onClose: () -> Unit
) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(tokens.surfaceElevated)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(title, color = tokens.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            options.forEach { (id, label) ->
                val active = id == selectedId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) tokens.surfaceFocus else Color.Transparent)
                        .clickable { onSelect(id) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (active) "●  $label" else "    $label",
                        color = if (active) tokens.textPrimary else tokens.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}
