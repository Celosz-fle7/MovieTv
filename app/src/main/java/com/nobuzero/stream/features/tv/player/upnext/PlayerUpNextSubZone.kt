package com.nobuzero.stream.features.tv.player.upnext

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.Episode
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

/**
 * Isolated Up Next episode countdown micro-zone (ZoneIds.PLAYER_UP_NEXT).
 * Appears during the final 15 seconds of a series episode when a next episode exists.
 */
@Composable
fun PlayerUpNextSubZone(
    nextEpisode: Episode?,
    remainingMs: Long,
    dismissed: Boolean,
    autoplayEnabled: Boolean,
    vm: StreamViewModel,
    onPlayNext: (Episode) -> Unit,
    modifier: Modifier = Modifier
) {
    if (nextEpisode == null || dismissed) return
    if (remainingMs !in 1L..15_000L) return

    val secondsLeft = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
    val tokens = NobuzeroTheme.tokens
    var playFocused by remember { mutableStateOf(false) }
    var dismissFocused by remember { mutableStateOf(false) }

    LaunchedEffect(nextEpisode.id, autoplayEnabled, remainingMs <= 1_000L) {
        if (autoplayEnabled && remainingMs <= 1_000L) {
            onPlayNext(nextEpisode)
        }
    }

    Column(
        modifier = modifier
            .widthIn(min = 250.dp, max = 320.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surfaceElevated.copy(alpha = 0.94f))
            .border(1.dp, tokens.borderFocus, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (autoplayEnabled) "UP NEXT IN ${secondsLeft}S" else "UP NEXT",
            color = tokens.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "S${nextEpisode.seasonNumber}E${nextEpisode.episodeNumber} · ${nextEpisode.title}",
            color = tokens.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(Modifier.fillMaxWidth().height(3.dp).background(tokens.surface, RoundedCornerShape(2.dp))) {
            val ratio = (1f - (remainingMs.toFloat() / 15_000f)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth(ratio).height(3.dp).background(tokens.primary, RoundedCornerShape(2.dp)))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Play Next",
                color = tokens.onPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .onFocusChanged {
                        playFocused = it.isFocused
                        if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.PLAYER_UP_NEXT, "upnext_play"))
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (playFocused) tokens.primary else tokens.primary.copy(alpha = 0.88f))
                    .border(if (playFocused) 1.5.dp else 0.dp, tokens.borderFocus, RoundedCornerShape(8.dp))
                    .clickable { onPlayNext(nextEpisode) }
                    .focusable()
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
            Text(
                text = "Hide",
                color = tokens.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .onFocusChanged { dismissFocused = it.isFocused }
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (dismissFocused) tokens.surfaceFocus else tokens.surface)
                    .border(1.dp, if (dismissFocused) tokens.borderFocus else tokens.border, RoundedCornerShape(8.dp))
                    .clickable { vm.dispatch(StreamIntent.DismissPlayerUpNext) }
                    .focusable()
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}
