package com.nobuzero.stream.features.tv.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.features.common.formatClockMs
import com.nobuzero.stream.features.common.formatDurationBadge
import com.nobuzero.stream.features.tv.detail.related.DetailRelatedSubZone
import com.nobuzero.stream.features.tv.detail.seasons.DetailSeasonTabsSubZone
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun TvDetailZone(vm: StreamViewModel, onClose: () -> Unit) {
    val detailSlice by vm.detailController.slice.collectAsStateWithLifecycle()
    val playerSlice by vm.playerControllerZone.slice.collectAsStateWithLifecycle()
    val myListIds by vm.catalogController.myListIds.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    val context = LocalContext.current

    val media = detailSlice.selected ?: return
    val playFocusRequester = remember { FocusRequester() }
    LaunchedEffect(media.id) { runCatching { playFocusRequester.requestFocus() } }

    val backdropReq = remember(media.backdropUrl) {
        media.backdropUrl?.takeIf(String::isNotBlank)?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(1280, 720)
                .precision(Precision.INEXACT)
                .build()
        }
    }

    Box(Modifier.fillMaxSize().background(tokens.background).focusGroup()) {
        // Full-bleed ambient backdrop with scrim
        Box(Modifier.fillMaxWidth().height(340.dp)) {
            Image(
                painter = painterResource(R.drawable.bg_hero_fallback),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (backdropReq != null) {
                AsyncImage(
                    model = backdropReq,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Image(
                painter = painterResource(R.drawable.bg_hero_scrim),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.fillMaxSize().background(tokens.background.copy(alpha = 0.55f)))
        }

        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item(key = "detail_back") {
                var backFocused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .onFocusChanged { backFocused = it.isFocused }
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (backFocused) tokens.surfaceFocus else tokens.surface.copy(alpha = 0.75f))
                        .border(1.dp, if (backFocused) tokens.borderFocus else tokens.border, RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose)
                        .focusable()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Image(painter = painterResource(R.drawable.ic_player_close), contentDescription = "Back", modifier = Modifier.size(14.dp))
                    Text("Back", color = tokens.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            item(key = "detail_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        DetailBadge(media.type.uppercase(), tokens.primary, tokens.onPrimary)
                        media.year?.let { DetailBadge(it.toString(), tokens.surfaceElevated, tokens.textPrimary) }
                        media.maturityRating?.let { DetailBadge(it, tokens.surfaceElevated, tokens.textSecondary) }
                        media.rating?.let { DetailBadge("★ %.1f".format(it), tokens.surfaceElevated, tokens.primary) }
                        formatDurationBadge(media.durationSeconds)?.let { DetailBadge(it, tokens.surfaceElevated, tokens.textSecondary) }
                    }
                    Text(media.title, color = tokens.textPrimary, style = MaterialTheme.typography.displaySmall)
                    detailSlice.detail?.genres?.takeIf { it.isNotEmpty() }?.let { genres ->
                        Text(genres.joinToString("  ·  "), color = tokens.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        media.overview,
                        color = tokens.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(0.75f)
                    )
                }
            }

            item(key = "detail_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (detailSlice.loading) CircularProgressIndicator(color = tokens.primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    detailSlice.error?.let { ZoneReloadFallback(it) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.DETAIL_ROOT)) } }

                    val resume = detailSlice.resumeProgress
                    Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (resume != null && resume.positionMs > 10_000L) {
                            DetailActionChip(
                                iconRes = R.drawable.ic_player_play,
                                label = if (playerSlice.streamLoading) "Loading…" else "Resume · ${formatClockMs(resume.positionMs)}",
                                primary = true,
                                modifier = Modifier.focusRequester(playFocusRequester),
                                enabled = !playerSlice.streamLoading,
                                onFocus = { vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.DETAIL_ACTIONS, "detail_resume")) }
                            ) {
                                vm.dispatch(StreamIntent.RequestPlayback(resume.episodeId, resume.positionMs))
                            }
                            DetailActionChip(
                                iconRes = R.drawable.ic_action_reload,
                                label = "Start Over",
                                primary = false,
                                enabled = !playerSlice.streamLoading,
                                onFocus = { vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.DETAIL_ACTIONS, "detail_restart")) }
                            ) {
                                vm.dispatch(StreamIntent.RequestPlayback(resume.episodeId, 0L))
                            }
                        } else {
                            DetailActionChip(
                                iconRes = R.drawable.ic_player_play,
                                label = if (playerSlice.streamLoading) "Loading…" else "Play Now",
                                primary = true,
                                modifier = Modifier.focusRequester(playFocusRequester),
                                enabled = !playerSlice.streamLoading,
                                onFocus = { vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.DETAIL_ACTIONS, "detail_play")) }
                            ) {
                                vm.dispatch(StreamIntent.RequestPlayback())
                            }
                        }

                        DetailActionChip(
                            iconRes = R.drawable.ic_nav_mylist,
                            label = if (media.id in myListIds) "In My List" else "Add to My List",
                            primary = false,
                            onFocus = { vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.DETAIL_ACTIONS, "detail_mylist")) }
                        ) {
                            vm.dispatch(StreamIntent.ToggleMyList)
                        }
                    }

                    playerSlice.streamError?.let {
                        Text(it, color = tokens.danger, fontSize = 13.sp)
                    }
                }
            }

            detailSlice.detail?.seasons?.takeIf { it.isNotEmpty() }?.let { seasons ->
                item(key = "detail_seasons") {
                    DetailSeasonTabsSubZone(
                        seasons = seasons,
                        selectedSeasonIndex = detailSlice.selectedSeasonIndex,
                        vm = vm,
                        verticalEpisodes = false
                    )
                }
            }

            detailSlice.detail?.related?.takeIf { it.isNotEmpty() }?.let { related ->
                item(key = "detail_related") {
                    DetailRelatedSubZone(related = related, vm = vm, cardWidth = 172.dp)
                }
            }
        }
    }
}

@Composable
private fun DetailBadge(label: String, bg: Color, fg: Color) {
    Text(
        text = label,
        color = fg,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun DetailActionChip(
    iconRes: Int,
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onFocus: () -> Unit,
    onClick: () -> Unit
) {
    val tokens = NobuzeroTheme.tokens
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.04f else 1.0f,
        animationSpec = tween(130),
        label = "detailActionScale"
    )
    val bg = when {
        primary && focused -> tokens.primary
        primary -> tokens.primary.copy(alpha = 0.9f)
        focused -> tokens.surfaceFocus
        else -> tokens.surface
    }
    val fg = if (primary) tokens.onPrimary else tokens.textPrimary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, if (focused) tokens.borderFocus else tokens.border, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .focusable()
            .padding(horizontal = 18.dp, vertical = 11.dp)
    ) {
        Image(painter = painterResource(iconRes), contentDescription = label, modifier = Modifier.size(16.dp))
        Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
