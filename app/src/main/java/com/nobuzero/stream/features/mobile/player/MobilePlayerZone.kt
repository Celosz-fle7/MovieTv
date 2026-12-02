package com.nobuzero.stream.features.mobile.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.AspectRatioFrameLayout
import com.nobuzero.stream.R
import com.nobuzero.stream.domain.Episode
import com.nobuzero.stream.domain.PlayerUiConfig
import com.nobuzero.stream.domain.VideoFit
import com.nobuzero.stream.features.common.formatClockMs
import com.nobuzero.stream.features.tv.player.skip.PlayerSkipMarkerSubZone
import com.nobuzero.stream.features.tv.player.surface.PlayerSurfaceSubZone
import com.nobuzero.stream.features.tv.player.upnext.PlayerUpNextSubZone
import com.nobuzero.stream.player.PlayerController
import com.nobuzero.stream.player.PlayerRuntimeState
import com.nobuzero.stream.presentation.PlayerPopupZone
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.AppTokens
import com.nobuzero.stream.ui.theme.NobuzeroTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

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
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    val controlsVisible = playerSlice.controlsVisible
    val screenLocked = playerSlice.screenLocked
    val seekMs = settingsSlice.settings.seekStepSeconds * 1_000L
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var showUnlockPill by remember { mutableStateOf(false) }

    val resizeMode = when (playerUi.videoFit) {
        VideoFit.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoFit.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        VideoFit.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    LaunchedEffect(playerState.isPlaying, controlsVisible) {
        while (true) {
            val p = playerController.player
            positionMs = p.currentPosition.coerceAtLeast(0L)
            durationMs = p.duration.coerceAtLeast(0L)
            delay(500)
        }
    }

    LaunchedEffect(gestureHudLabel) {
        if (gestureHudLabel != null) {
            delay(1_100L)
            gestureHudLabel = null
        }
    }

    LaunchedEffect(showUnlockPill) {
        if (showUnlockPill) {
            delay(2_500L)
            showUnlockPill = false
        }
    }

    LaunchedEffect(controlsVisible, playerState.isPlaying, playerSlice.activePopup, playerUi.autoHideControlsSeconds) {
        if (controlsVisible && playerState.isPlaying && playerSlice.activePopup == PlayerPopupZone.NONE) {
            delay(playerUi.autoHideControlsSeconds.coerceAtLeast(2) * 1_000L)
            vm.dispatch(StreamIntent.TogglePlayerControls)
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
            isBuffering = playerState.isBuffering,
            onSurfaceTap = {},
            resizeMode = resizeMode
        )

        if (screenLocked) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures(onTap = { showUnlockPill = true }) }
            ) {
                if (showUnlockPill) {
                    Text(
                        text = "Locked · Tap to Unlock",
                        color = tokens.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(20.dp))
                            .background(tokens.surfaceElevated.copy(alpha = 0.92f))
                            .border(1.dp, tokens.primary, RoundedCornerShape(20.dp))
                            .clickable { vm.dispatch(StreamIntent.TogglePlayerScreenLock) }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        } else if (!controlsVisible) {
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
                                    val delta = if (offset.x < size.width / 2f) -seekMs else seekMs
                                    playerController.seekBy(delta)
                                    gestureHudLabel = if (delta < 0) "-${settingsSlice.settings.seekStepSeconds}s" else "+${settingsSlice.settings.seekStepSeconds}s"
                                }
                            }
                        )
                    }
                    .pointerInput(playerUi.gestureBrightnessVolume, playerUi.gestureSensitivity) {
                        if (!playerUi.gestureBrightnessVolume) return@pointerInput
                        var dragSideLeft = true
                        var brightness = activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                        detectVerticalDragGestures(
                            onDragStart = { startOffset ->
                                dragSideLeft = startOffset.x < size.width / 2f
                            },
                            onVerticalDrag = { _, dragAmount ->
                                val sensitivity = (playerUi.gestureSensitivity.coerceIn(0.2f, 1.5f)) / 420f
                                val delta = -dragAmount * sensitivity
                                if (dragSideLeft) {
                                    brightness = (brightness + delta).coerceIn(0.05f, 1.0f)
                                    activity?.window?.let { win ->
                                        val lp = win.attributes
                                        lp.screenBrightness = brightness
                                        win.attributes = lp
                                    }
                                    gestureHudLabel = "Brightness ${(brightness * 100).roundToInt()}%"
                                } else if (audioManager != null) {
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    val step = if (delta > 0.03f) 1 else if (delta < -0.03f) -1 else 0
                                    if (step != 0) {
                                        val nextVol = (curVol + step).coerceIn(0, maxVol)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                        gestureHudLabel = "Volume ${(nextVol * 100f / maxVol).roundToInt()}%"
                                    }
                                }
                            }
                        )
                    }
            )
        }

        gestureHudLabel?.let { hud ->
            Text(
                text = hud,
                color = tokens.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC090B10))
                    .border(1.dp, tokens.primary.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (!screenLocked) {
            PlayerSkipMarkerSubZone(
                marker = playerSlice.streamSource?.introMarker,
                positionMs = positionMs,
                alreadySkipped = playerSlice.introSkipped,
                autoSkipEnabled = settingsSlice.settings.autoSkipIntro,
                vm = vm,
                onSkipTo = { target -> playerController.player.seekTo(target) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 92.dp)
            )

            PlayerUpNextSubZone(
                nextEpisode = nextEpisode,
                remainingMs = (durationMs - positionMs).coerceAtLeast(0L),
                dismissed = playerSlice.upNextDismissed,
                autoplayEnabled = settingsSlice.settings.autoplayNextEpisode,
                vm = vm,
                onPlayNext = { ep -> vm.dispatch(StreamIntent.RequestPlayback(ep.id, 0L)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 92.dp)
            )
        }

        if (controlsVisible && !screenLocked) {
            PlayerControls(
                title = detailSlice.selected?.title.orEmpty().ifBlank { "Now Playing" },
                playerState = playerState,
                playerUi = playerUi,
                tokens = tokens,
                positionMs = positionMs,
                durationMs = durationMs,
                seekStepSeconds = settingsSlice.settings.seekStepSeconds,
                canPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null,
                onClose = { vm.dispatch(StreamIntent.ClosePlayer) },
                onTogglePlay = { playerController.togglePlayPause() },
                onSeekBy = { playerController.seekBy(it) },
                onLockScreen = { vm.dispatch(StreamIntent.TogglePlayerScreenLock) },
                onEnterPip = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                        runCatching {
                            val params = PictureInPictureParams.Builder()
                                .setAspectRatio(Rational(16, 9))
                                .build()
                            activity.enterPictureInPictureMode(params)
                        }
                    }
                },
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
                badges = mirrorBadges,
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
    canPip: Boolean,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onLockScreen: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenPopup: (PlayerPopupZone) -> Unit,
    onBackgroundTap: () -> Unit
) {
    val ratio = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Box(Modifier.fillMaxSize().background(Color(0x66000000))) {
        Box(Modifier.fillMaxSize().clickable(onClick = onBackgroundTap))
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                if (canPip) {
                    MobileTextChip("PiP", tokens, onEnterPip)
                }
                MobileTextChip("Lock", tokens, onLockScreen)
                MobilePlayerChip(R.drawable.ic_player_close, "Close", tokens, onClose)
            }

            Spacer(Modifier.weight(1f))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(tokens.surface.copy(alpha = 0.85f))
                        .border(1.dp, tokens.primary.copy(alpha = 0.5f), CircleShape)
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
                    Text(formatClockMs(positionMs), color = tokens.textSecondary, style = NobuzeroTheme.tabularTimeStyle)
                    Text(
                        if (playerUi.showRemainingTime) "-${formatClockMs((durationMs - positionMs).coerceAtLeast(0L))}" else formatClockMs(durationMs),
                        color = tokens.textSecondary,
                        style = NobuzeroTheme.tabularTimeStyle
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
private fun MobileTextChip(label: String, tokens: AppTokens, onClick: () -> Unit) {
    Text(
        text = label,
        color = tokens.textPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.surface.copy(alpha = 0.9f))
            .border(1.dp, tokens.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    )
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
    badges: Map<String, String> = emptyMap(),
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
                val badge = badges[id]
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) tokens.surfaceFocus else Color.Transparent)
                        .clickable { onSelect(id) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (active) "●  $label" else "    $label",
                        color = if (active) tokens.textPrimary else tokens.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                    if (!badge.isNullOrBlank()) {
                        Text(badge, color = if (active) tokens.primary else tokens.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
