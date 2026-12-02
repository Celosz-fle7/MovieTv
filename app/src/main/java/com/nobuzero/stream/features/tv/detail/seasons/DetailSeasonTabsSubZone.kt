package com.nobuzero.stream.features.tv.detail.seasons

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.Episode
import com.nobuzero.stream.domain.Season
import com.nobuzero.stream.features.common.formatDurationBadge
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

/**
 * Isolated Season Switcher + Episode Rail micro-zone (ZoneIds.DETAIL_SEASONS).
 */
@Composable
fun DetailSeasonTabsSubZone(
    seasons: List<Season>,
    selectedSeasonIndex: Int,
    vm: StreamViewModel,
    verticalEpisodes: Boolean = false
) {
    if (seasons.isEmpty()) return
    val tokens = NobuzeroTheme.tokens
    val safeIndex = selectedSeasonIndex.coerceIn(0, seasons.lastIndex)
    val activeSeason = seasons[safeIndex]

    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(seasons, key = { _, s -> s.seasonNumber }) { idx, season ->
                var focused by remember { mutableStateOf(false) }
                val active = idx == safeIndex
                Text(
                    text = "${season.title} (${season.episodes.size})",
                    color = when {
                        active -> tokens.onPrimary
                        focused -> tokens.textPrimary
                        else -> tokens.textSecondary
                    },
                    fontSize = 13.sp,
                    fontWeight = if (active || focused) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.DETAIL_SEASONS, "season_${season.seasonNumber}"))
                        }
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            when {
                                active -> tokens.primary
                                focused -> tokens.surfaceFocus
                                else -> tokens.surface
                            }
                        )
                        .border(
                            width = if (focused) 1.5.dp else 1.dp,
                            color = if (focused) tokens.borderFocus else tokens.border,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { vm.dispatch(StreamIntent.SelectDetailSeason(idx)) }
                        .focusable()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        if (verticalEpisodes) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                activeSeason.episodes.forEach { ep ->
                    MobileEpisodeRow(ep, vm)
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(activeSeason.episodes, key = { it.id }) { ep ->
                    TvEpisodeCard(ep, vm)
                }
            }
        }
    }
}

@Composable
private fun TvEpisodeCard(ep: Episode, vm: StreamViewModel) {
    val tokens = NobuzeroTheme.tokens
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.04f else 1.0f,
        animationSpec = tween(130),
        label = "epCardScale"
    )
    Column(
        Modifier
            .width(248.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.DETAIL_SEASONS, ep.id))
            }
            .clip(tokens.cardShape)
            .background(if (focused) tokens.surfaceFocus else tokens.surface)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) tokens.borderFocus else tokens.border,
                shape = tokens.cardShape
            )
            .clickable { vm.dispatch(StreamIntent.RequestPlayback(ep.id)) }
            .focusable()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "EPISODE ${ep.episodeNumber}",
                color = tokens.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            formatDurationBadge(ep.durationSeconds)?.let {
                Text(it, color = tokens.textMuted, fontSize = 11.sp)
            }
        }
        Text(
            ep.title,
            color = tokens.textPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (ep.overview.isNotBlank()) {
            Text(
                ep.overview,
                color = tokens.textSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MobileEpisodeRow(ep: Episode, vm: StreamViewModel) {
    val tokens = NobuzeroTheme.tokens
    Row(
        Modifier
            .fillMaxWidth()
            .clip(tokens.cardShape)
            .background(tokens.surface)
            .border(1.dp, tokens.border.copy(alpha = 0.6f), tokens.cardShape)
            .clickable { vm.dispatch(StreamIntent.RequestPlayback(ep.id)) }
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(108.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.bg_hero_fallback),
                contentDescription = ep.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Image(
                painter = painterResource(R.drawable.ic_player_play),
                contentDescription = "Play episode",
                modifier = Modifier.size(22.dp)
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("E${ep.episodeNumber} · ${ep.title}", color = tokens.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                formatDurationBadge(ep.durationSeconds)?.let {
                    Text(it, color = tokens.textMuted, fontSize = 11.sp)
                }
            }
            if (ep.overview.isNotBlank()) {
                Text(ep.overview, color = tokens.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
