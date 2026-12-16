package com.nobuzero.stream.features.mobile.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.AspectRatioFrameLayout
import com.nobuzero.stream.R
import com.nobuzero.stream.domain.Episode
import com.nobuzero.stream.domain.PlayerUiConfig
import com.nobuzero.stream.domain.Season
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

private val NETFLIX_RED = Color(0xFFE50914)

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
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    val controlsVisible = playerSlice.controlsVisible
    val screenLocked = playerSlice.screenLocked
    val seekMs = settingsSlice.settings.seekStepSeconds * 1_000L
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPreviewMs by remember { mutableLongStateOf(0L) }
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var showUnlockPill by remember { mutableStateOf(false) }

    // First-second orientation & immersive fullscreen detection
    DisposableEffect(activity, view) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (window != null && controller != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (window != null && controller != null) {
                WindowCompat.setDecorFitsSystemWindows(window, true)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(playerState.videoWidth, playerState.videoHeight) {
        val w = playerState.videoWidth
        val h = playerState.videoHeight
        if (w > 0 && h > 0 && activity != null) {
            activity.requestedOrientation = if (h > w) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
    }

    val resizeMode = when (playerUi.videoFit) {
        VideoFit.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoFit.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        VideoFit.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    LaunchedEffect(playerState.isPlaying, controlsVisible, isScrubbing) {
        while (true) {
            if (!isScrubbing) {
                val p = playerController.player
                positionMs = p.currentPosition.coerceAtLeast(0L)
                durationMs = p.duration.coerceAtLeast(0L)
            }
            delay(400)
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

    LaunchedEffect(controlsVisible, playerState.isPlaying, playerSlice.activePopup, playerUi.autoHideControlsSeconds, isScrubbing) {
        if (controlsVisible && playerState.isPlaying && !isScrubbing && playerSlice.activePopup == PlayerPopupZone.NONE) {
            delay(playerUi.autoHideControlsSeconds.coerceAtLeast(2) * 1_000L)
            vm.dispatch(StreamIntent.TogglePlayerControls)
        }
    }

    val seasons = detailSlice.detail?.seasons.orEmpty()
    val allEpisodes = remember(seasons) { seasons.flatMap { it.episodes } }
    val currentEpisode: Episode? = remember(allEpisodes, playerSlice.currentEpisodeId) {
        val cid = playerSlice.currentEpisodeId
        if (cid != null) allEpisodes.firstOrNull { it.id == cid } else allEpisodes.firstOrNull()
    }
    val nextEpisode: Episode? = remember(allEpisodes, currentEpisode) {
        val idx = currentEpisode?.let { cur -> allEpisodes.indexOfFirst { it.id == cur.id } } ?: -1
        if (idx >= 0 && idx + 1 < allEpisodes.size) allEpisodes[idx + 1] else null
    }

    val baseTitle = detailSlice.detail?.media?.title?.takeIf { it.isNotBlank() }
        ?: detailSlice.selected?.title?.takeIf { it.isNotBlank() }
        ?: "Now Playing"
    val headerTitle = if (currentEpisode != null) {
        "$baseTitle · S${currentEpisode.seasonNumber}:E${currentEpisode.episodeNumber} ${currentEpisode.title}"
    } else baseTitle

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
            onSurfaceTap = {},
            resizeMode = resizeMode
        )

        if (playerSlice.streamLoading) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = NETFLIX_RED)
                    Text("Memuat stream...", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        } else if (playerSlice.streamError != null) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(playerSlice.streamError.orEmpty(), color = tokens.danger, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MobileTextChip("Retry", tokens) {
                            vm.dispatch(StreamIntent.RequestPlayback(playerSlice.currentEpisodeId, playerSlice.resumePositionMs))
                        }
                        MobileTextChip("Close", tokens) { vm.dispatch(StreamIntent.ClosePlayer) }
                    }
                }
            }
        }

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
                            .border(1.dp, NETFLIX_RED, RoundedCornerShape(20.dp))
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
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC090B10))
                    .border(1.dp, NETFLIX_RED.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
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
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 104.dp)
            )

            PlayerUpNextSubZone(
                nextEpisode = nextEpisode,
                remainingMs = (durationMs - positionMs).coerceAtLeast(0L),
                dismissed = playerSlice.upNextDismissed,
                autoplayEnabled = settingsSlice.settings.autoplayNextEpisode,
                vm = vm,
                onPlayNext = { ep -> vm.dispatch(StreamIntent.RequestPlayback(ep.id, 0L)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 104.dp)
            )
        }

        if (controlsVisible && !screenLocked && !playerSlice.streamLoading && playerSlice.streamError == null) {
            NetflixPlayerControls(
                title = headerTitle,
                playerState = playerState,
                playerUi = playerUi,
                tokens = tokens,
                positionMs = if (isScrubbing) scrubPreviewMs else positionMs,
                durationMs = durationMs,
                seekStepSeconds = settingsSlice.settings.seekStepSeconds,
                hasEpisodes = seasons.isNotEmpty(),
                hasNextEpisode = nextEpisode != null,
                canPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null,
                onClose = { vm.dispatch(StreamIntent.ClosePlayer) },
                onTogglePlay = { playerController.togglePlayPause() },
                onSeekBy = { playerController.seekBy(it) },
                onScrubChanged = { ms ->
                    isScrubbing = true
                    scrubPreviewMs = ms
                },
                onScrubFinished = {
                    playerController.seekTo(scrubPreviewMs)
                    positionMs = scrubPreviewMs
                    isScrubbing = false
                },
                onPlayNextEpisode = {
                    nextEpisode?.let { ep -> vm.dispatch(StreamIntent.RequestPlayback(ep.id, 0L)) }
                },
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
            PlayerPopupZone.SPEED -> {
                val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                MobileOptionSheet(
                    title = "Playback Speed",
                    options = speeds.map { it.toString() to "${it}x" },
                    selectedId = playerState.playbackSpeed.toString(),
                    tokens = tokens,
                    onSelect = {
                        it.toFloatOrNull()?.let(playerController::setPlaybackSpeed)
                        vm.dispatch(StreamIntent.ClosePlayerPopup)
                    },
                    onClose = { vm.dispatch(StreamIntent.ClosePlayerPopup) }
                )
            }
            PlayerPopupZone.EPISODES -> MobileEpisodesSheet(
                seasons = seasons,
                selectedSeasonIndex = detailSlice.selectedSeasonIndex,
                currentEpisodeId = currentEpisode?.id,
                tokens = tokens,
                onSelectSeason = { vm.dispatch(StreamIntent.SelectDetailSeason(it)) },
                onSelectEpisode = { ep ->
                    vm.dispatch(StreamIntent.ClosePlayerPopup)
                    vm.dispatch(StreamIntent.RequestPlayback(ep.id, 0L))
                },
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
private fun NetflixPlayerControls(
    title: String,
    playerState: PlayerRuntimeState,
    playerUi: PlayerUiConfig,
    tokens: AppTokens,
    positionMs: Long,
    durationMs: Long,
    seekStepSeconds: Int,
    hasEpisodes: Boolean,
    hasNextEpisode: Boolean,
    canPip: Boolean,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onScrubChanged: (Long) -> Unit,
    onScrubFinished: () -> Unit,
    onPlayNextEpisode: () -> Unit,
    onLockScreen: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenPopup: (PlayerPopupZone) -> Unit,
    onBackgroundTap: () -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val sliderPos = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xCC000000),
                        0.28f to Color(0x33000000),
                        0.70f to Color(0x33000000),
                        1f to Color(0xE6000000)
                    )
                )
                .clickable(onClick = onBackgroundTap)
        )

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MobilePlayerChip(R.drawable.ic_player_close, "Back", tokens, onClose)
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${playerState.streamFormat} · ${playerState.playbackSpeed}x",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                if (canPip) MobileTextChip("PiP", tokens, onEnterPip)
                MobileTextChip("Lock", tokens, onLockScreen)
            }

            Spacer(Modifier.weight(1f))

            // Netflix center transport cluster: -10s | Play/Pause | +10s
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CenterTransportButton(R.drawable.ic_player_rew10, "-${seekStepSeconds}s", 48.dp) {
                    onSeekBy(-seekStepSeconds * 1_000L)
                }
                Box(
                    Modifier
                        .size(70.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        .clickable(onClick = onTogglePlay),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(if (playerState.isPlaying) R.drawable.ic_player_pause else R.drawable.ic_player_play),
                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(34.dp)
                    )
                }
                CenterTransportButton(R.drawable.ic_player_ff10, "+${seekStepSeconds}s", 48.dp) {
                    onSeekBy(seekStepSeconds * 1_000L)
                }
            }

            Spacer(Modifier.weight(1f))

            // Netflix bottom seekbar + action chips
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Slider(
                    value = sliderPos,
                    onValueChange = { frac ->
                        onScrubChanged((frac * safeDuration).toLong())
                    },
                    onValueChangeFinished = onScrubFinished,
                    colors = SliderDefaults.colors(
                        thumbColor = NETFLIX_RED,
                        activeTrackColor = NETFLIX_RED,
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier.fillMaxWidth().height(26.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatClockMs(positionMs), color = Color.White, style = NobuzeroTheme.tabularTimeStyle)
                    Text(
                        if (playerUi.showRemainingTime) "-${formatClockMs((durationMs - positionMs).coerceAtLeast(0L))}" else formatClockMs(durationMs),
                        color = Color.White.copy(alpha = 0.8f),
                        style = NobuzeroTheme.tabularTimeStyle
                    )
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MobileTextChip("Speed (${playerState.playbackSpeed}x)", tokens) { onOpenPopup(PlayerPopupZone.SPEED) }
                    if (hasEpisodes) {
                        MobileTextChip("Episodes", tokens) { onOpenPopup(PlayerPopupZone.EPISODES) }
                    }
                    if (hasNextEpisode) {
                        MobileTextChip("Next Ep", tokens, onPlayNextEpisode)
                    }
                    MobilePlayerChip(R.drawable.ic_player_quality, playerState.qualityOptions.firstOrNull { it.id == playerState.selectedQualityId }?.label ?: "Quality", tokens) {
                        onOpenPopup(PlayerPopupZone.QUALITY)
                    }
                    MobilePlayerChip(R.drawable.ic_player_audio, "Audio", tokens) { onOpenPopup(PlayerPopupZone.AUDIO) }
                    MobilePlayerChip(R.drawable.ic_player_subtitle, "Subtitles", tokens) { onOpenPopup(PlayerPopupZone.SUBTITLE) }
                }
                playerState.playbackError?.let { Text(it, color = tokens.danger, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun CenterTransportButton(iconRes: Int, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(painter = painterResource(iconRes), contentDescription = label, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun MobileTextChip(label: String, tokens: AppTokens, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .border(1.dp, tokens.border.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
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
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .border(1.dp, tokens.border.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Image(painter = painterResource(iconRes), contentDescription = label, modifier = Modifier.size(16.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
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
                .heightIn(max = 320.dp)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(tokens.surfaceElevated)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(title, color = NETFLIX_RED, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            LazyColumn {
                items(options, key = { it.first }) { (id, label) ->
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
                            color = if (active) Color.White else tokens.textSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                        if (!badge.isNullOrBlank()) {
                            Text(badge, color = if (active) NETFLIX_RED else tokens.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileEpisodesSheet(
    seasons: List<Season>,
    selectedSeasonIndex: Int,
    currentEpisodeId: String?,
    tokens: AppTokens,
    onSelectSeason: (Int) -> Unit,
    onSelectEpisode: (Episode) -> Unit,
    onClose: () -> Unit
) {
    val activeSeason = seasons.getOrNull(selectedSeasonIndex) ?: seasons.firstOrNull()
    Box(
        Modifier.fillMaxSize().background(Color(0xAA000000)).clickable(onClick = onClose),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(tokens.surfaceElevated)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text("Episodes", color = NETFLIX_RED, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (seasons.size > 1) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    seasons.forEachIndexed { idx, s ->
                        val active = idx == selectedSeasonIndex
                        Text(
                            text = s.title,
                            color = if (active) Color.White else tokens.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) NETFLIX_RED else tokens.surface)
                                .clickable { onSelectSeason(idx) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(activeSeason?.episodes.orEmpty(), key = { it.id }) { ep ->
                    val playing = ep.id == currentEpisodeId
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (playing) tokens.surfaceFocus else tokens.surface)
                            .clickable { onSelectEpisode(ep) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            "${ep.episodeNumber}. ${ep.title}",
                            color = if (playing) NETFLIX_RED else Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (ep.overview.isNotBlank()) {
                            Text(
                                ep.overview,
                                color = tokens.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
