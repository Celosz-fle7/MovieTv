package com.nobuzero.stream.features.tv.player.controlbar

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.player.PlayerController
import com.nobuzero.stream.player.PlayerRuntimeState
import com.nobuzero.stream.presentation.PlayerPopupZone
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun PlayerControlBarSubZone(
    title: String,
    seekStepSeconds: Int,
    pendingFocusRestoreKey: String?,
    activePopup: PlayerPopupZone,
    playerState: PlayerRuntimeState,
    playerController: PlayerController,
    vm: StreamViewModel,
    modifier: Modifier = Modifier
) {
    val tokens = NobuzeroTheme.tokens
    val playPauseRequester = remember { FocusRequester() }
    val qualityBtnRequester = remember { FocusRequester() }
    val subtitleBtnRequester = remember { FocusRequester() }
    val audioBtnRequester = remember { FocusRequester() }
    val mirrorBtnRequester = remember { FocusRequester() }

    LaunchedEffect(activePopup, pendingFocusRestoreKey) {
        if (activePopup == PlayerPopupZone.NONE) {
            when (pendingFocusRestoreKey) {
                "player_btn_quality" -> runCatching { qualityBtnRequester.requestFocus() }
                "player_btn_subtitle" -> runCatching { subtitleBtnRequester.requestFocus() }
                "player_btn_audio" -> runCatching { audioBtnRequester.requestFocus() }
                "player_btn_mirror" -> runCatching { mirrorBtnRequester.requestFocus() }
                else -> runCatching { playPauseRequester.requestFocus() }
            }
            if (pendingFocusRestoreKey != null) vm.dispatch(StreamIntent.ClearFocusRestore)
        }
    }

    val seekMs = seekStepSeconds * 1_000L

    Box(modifier = modifier.fillMaxWidth()) {
        Image(
            painter = painterResource(R.drawable.bg_player_bottom_scrim),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize()
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    color = tokens.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    "${playerState.streamFormat} · ${playerState.detectedCodecs.joinToString("/").uppercase()} · M${playerState.activeMirrorIndex + 1}/${playerState.totalMirrors}",
                    color = tokens.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(Color(0x99090B10), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
                    fontWeight = FontWeight.SemiBold
                )
                PlayerActionChip(R.drawable.ic_player_close, "Close", ZoneIds.PLAYER_CONTROL_BAR, "player_btn_close", vm) {
                    vm.dispatch(StreamIntent.ClosePlayer)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlayerActionChip(
                    iconRes = if (playerState.isPlaying) R.drawable.ic_player_pause else R.drawable.ic_player_play,
                    label = if (playerState.isPlaying) "Pause" else "Play",
                    zoneId = ZoneIds.PLAYER_CONTROL_BAR,
                    itemKey = "player_btn_play",
                    vm = vm,
                    modifier = Modifier.focusRequester(playPauseRequester)
                ) { playerController.togglePlayPause() }

                PlayerActionChip(R.drawable.ic_player_rew10, "-${seekStepSeconds}s", ZoneIds.PLAYER_CONTROL_BAR, "player_btn_rew", vm) {
                    playerController.seekBy(-seekMs)
                }
                PlayerActionChip(R.drawable.ic_player_ff10, "+${seekStepSeconds}s", ZoneIds.PLAYER_CONTROL_BAR, "player_btn_ff", vm) {
                    playerController.seekBy(seekMs)
                }
                PlayerActionChip(
                    R.drawable.ic_player_quality,
                    "Quality",
                    ZoneIds.PLAYER_CONTROL_BAR,
                    "player_btn_quality",
                    vm,
                    Modifier.focusRequester(qualityBtnRequester)
                ) { vm.dispatch(StreamIntent.OpenPlayerPopup(PlayerPopupZone.QUALITY, "player_btn_quality")) }

                PlayerActionChip(
                    R.drawable.ic_player_subtitle,
                    "Subtitles",
                    ZoneIds.PLAYER_CONTROL_BAR,
                    "player_btn_subtitle",
                    vm,
                    Modifier.focusRequester(subtitleBtnRequester)
                ) { vm.dispatch(StreamIntent.OpenPlayerPopup(PlayerPopupZone.SUBTITLE, "player_btn_subtitle")) }

                PlayerActionChip(
                    R.drawable.ic_player_audio,
                    "Audio",
                    ZoneIds.PLAYER_CONTROL_BAR,
                    "player_btn_audio",
                    vm,
                    Modifier.focusRequester(audioBtnRequester)
                ) { vm.dispatch(StreamIntent.OpenPlayerPopup(PlayerPopupZone.AUDIO, "player_btn_audio")) }

                if (playerState.totalMirrors > 1) {
                    PlayerActionChip(
                        R.drawable.ic_player_mirror,
                        "Mirror",
                        ZoneIds.PLAYER_CONTROL_BAR,
                        "player_btn_mirror",
                        vm,
                        Modifier.focusRequester(mirrorBtnRequester)
                    ) { vm.dispatch(StreamIntent.OpenPlayerPopup(PlayerPopupZone.MIRROR, "player_btn_mirror")) }
                }
            }
            playerState.playbackError?.let { Text(it, color = tokens.danger, fontSize = 13.sp) }
        }
    }
}

@Composable
private fun PlayerActionChip(
    @DrawableRes iconRes: Int,
    label: String,
    zoneId: ZoneId,
    itemKey: String,
    vm: StreamViewModel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val tokens = NobuzeroTheme.tokens
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = modifier
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(zoneId, itemKey))
            }
            .background(if (focused) tokens.surfaceFocus else tokens.surface.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
            .border(1.dp, if (focused) tokens.borderFocus else tokens.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Image(painter = painterResource(iconRes), contentDescription = label, modifier = Modifier.size(16.dp))
        Text(text = label, color = tokens.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
