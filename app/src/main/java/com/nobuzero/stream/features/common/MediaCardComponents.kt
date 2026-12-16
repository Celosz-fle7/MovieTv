package com.nobuzero.stream.features.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.rendering.AppImageLoader
import com.nobuzero.stream.ui.theme.NobuzeroTheme

/**
 * Bounded-decode poster card using shared design tokens:
 * real aspect-ratio poster art, GPU-only graphicsLayer focus scale (safe for 1 GB RAM STBs),
 * tonal focus ring, rating/maturity badges, and optional Continue Watching progress bar.
 */
@Composable
fun BoundedPosterTile(
    media: Media,
    zoneId: ZoneId,
    vm: StreamViewModel,
    modifier: Modifier = Modifier,
    cardWidth: Dp? = null,
    progressRatio: Float? = null,
    rankBadge: Int? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1.0f,
        animationSpec = tween(durationMillis = 140),
        label = "posterFocusScale"
    )
    val tokens = NobuzeroTheme.tokens
    val context = LocalContext.current
    val request = remember(media.posterUrl) {
        AppImageLoader.buildRequest(context, media.posterUrl, 420, 630)
    }

    val baseModifier = if (cardWidth != null) modifier.width(cardWidth) else modifier.fillMaxWidth()

    Column(
        baseModifier
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(zoneId, media.id))
            }
            .clip(tokens.cardShape)
            .background(if (focused) tokens.surfaceFocus else Color.Transparent)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) tokens.borderFocus else Color.Transparent,
                shape = tokens.cardShape
            )
            .clickable(onClick = onClick)
            .focusable()
            .padding(if (focused) 4.dp else 0.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(tokens.cardAspect)
                .clip(tokens.cardShape)
                .background(tokens.surfaceElevated)
                .border(
                    width = 0.75.dp,
                    color = tokens.border.copy(alpha = 0.3f),
                    shape = tokens.cardShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.img_poster_fallback),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (request != null) {
                AsyncImage(
                    model = request,
                    contentDescription = media.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Image(
                painter = painterResource(R.drawable.bg_card_bottom_scrim),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxWidth().height(56.dp).align(Alignment.BottomCenter)
            )
            if (rankBadge != null) {
                Text(
                    "#$rankBadge",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(Color(0xDD11131A), RoundedCornerShape(5.dp))
                        .border(1.dp, Color(0xFFE50914), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (tokens.showMaturityBadge) {
                media.maturityRating?.let { badge ->
                    Text(
                        badge,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .background(Color(0xCC090B10), RoundedCornerShape(4.dp))
                            .border(1.dp, tokens.primary.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            media.rating?.let { score ->
                Text(
                    "%.1f".format(score),
                    color = tokens.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .background(Color(0xCC090B10), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        if (progressRatio != null && progressRatio > 0f) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).background(tokens.surfaceElevated, RoundedCornerShape(2.dp))) {
                Box(
                    Modifier
                        .fillMaxWidth(progressRatio.coerceIn(0.05f, 1f))
                        .height(4.dp)
                        .background(tokens.primary, RoundedCornerShape(2.dp))
                )
            }
        }
        if (tokens.showCardMeta && media.title.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                media.title,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
            Text(
                "${media.year ?: "—"} · ${media.type.uppercase()}",
                color = tokens.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BoundedMediaGrid(
    media: List<Media>,
    zoneId: ZoneId,
    vm: StreamViewModel,
    columns: Int,
    hasMore: Boolean = false,
    onLoadMore: (() -> Unit)? = null
) {
    val tokens = NobuzeroTheme.tokens
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns.coerceAtLeast(2)),
        modifier = Modifier.fillMaxSize().focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        items(
            items = media,
            key = { it.id },
            contentType = { "media_grid_card" }
        ) { item ->
            BoundedPosterTile(
                media = item,
                zoneId = zoneId,
                vm = vm,
                modifier = Modifier.fillMaxWidth()
            ) { vm.dispatch(StreamIntent.PlayMedia(item, zoneId)) }
        }
        if (hasMore && onLoadMore != null) {
            item(
                key = "load_more_footer",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "load_more_footer"
            ) {
                var focused by remember { mutableStateOf(false) }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .onFocusChanged { focused = it.isFocused }
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (focused) tokens.primary else tokens.surfaceElevated)
                        .border(1.dp, if (focused) tokens.borderFocus else tokens.border, RoundedCornerShape(12.dp))
                        .clickable(onClick = onLoadMore)
                        .focusable()
                        .padding(vertical = 12.dp)
                ) {
                    Text(
                        "Load More",
                        color = if (focused) tokens.onPrimary else tokens.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun FixedZoneRailSkeleton(cardWidth: Dp, cardHeight: Dp, count: Int = 4) {
    val tokens = NobuzeroTheme.tokens
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(count) {
            Box(
                Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .background(tokens.surface, tokens.cardShape)
                    .border(1.dp, tokens.border, tokens.cardShape)
            )
        }
    }
}

@Composable
fun FixedHeroSkeleton(height: Dp) {
    val tokens = NobuzeroTheme.tokens
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .background(tokens.surface, RoundedCornerShape(18.dp))
            .border(1.dp, tokens.border, RoundedCornerShape(18.dp))
    )
}

@Composable
fun ZoneEmptyGraphic(label: String) {
    val tokens = NobuzeroTheme.tokens
    Column(
        Modifier.fillMaxWidth().padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.img_empty_state),
            contentDescription = label,
            modifier = Modifier.size(140.dp, 94.dp)
        )
        Text(label, color = tokens.textSecondary, fontSize = 14.sp)
    }
}

@Composable
fun ZoneReloadFallback(message: String, onReload: () -> Unit) {
    val tokens = NobuzeroTheme.tokens
    var focused by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(message, color = tokens.danger, modifier = Modifier.weight(1f, fill = false), fontSize = 13.sp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .onFocusChanged { focused = it.isFocused }
                .clip(RoundedCornerShape(8.dp))
                .background(if (focused) tokens.surfaceFocus else tokens.surface)
                .border(1.dp, tokens.border, RoundedCornerShape(8.dp))
                .clickable(onClick = onReload)
                .focusable()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_action_reload),
                contentDescription = "Reload",
                modifier = Modifier.size(16.dp)
            )
            Text("Reload", color = tokens.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
    }
}

fun formatDurationBadge(seconds: Long?): String? {
    if (seconds == null || seconds <= 0L) return null
    val totalMinutes = seconds / 60L
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return if (hours > 0L) "${hours}h ${mins}m" else "${mins}m"
}

fun formatClockMs(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}
