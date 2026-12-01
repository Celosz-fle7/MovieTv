package com.nobuzero.stream.features.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

/**
 * Bounded-decode poster card with PNG fallback artwork, bottom scrim PNG,
 * crisp 1.5dp border, and high-contrast 2dp D-pad focus border.
 */
@Composable
fun BoundedPosterTile(
    media: Media,
    zoneId: ZoneId,
    vm: StreamViewModel,
    cardWidth: Dp,
    posterHeight: Dp,
    progressRatio: Float? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val request = remember(media.posterUrl) {
        media.posterUrl?.takeIf(String::isNotBlank)?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(320, 480)
                .precision(Precision.INEXACT)
                .build()
        }
    }

    val shape = RoundedCornerShape(12.dp)
    val borderColor = if (focused) Color(0xFFB8C7FF) else Color(0xFF26324A)
    val borderWidth = if (focused) 2.dp else 1.dp

    Column(
        Modifier
            .width(cardWidth)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(zoneId, media.id))
            }
            .background(if (focused) Color(0xFF283654) else Color(0xFF171C27), shape)
            .border(borderWidth, borderColor, shape)
            .clickable(onClick = onClick)
            .focusable()
            .padding(8.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(posterHeight)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1B2334)),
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
                modifier = Modifier.fillMaxWidth().height(52.dp).align(Alignment.BottomCenter)
            )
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
                        .border(1.dp, Color(0x55B8C7FF), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        if (progressRatio != null && progressRatio > 0f) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0xFF2B3447), RoundedCornerShape(2.dp))) {
                Box(
                    Modifier
                        .fillMaxWidth(progressRatio.coerceIn(0.05f, 1f))
                        .height(4.dp)
                        .background(Color(0xFFB8C7FF), RoundedCornerShape(2.dp))
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(media.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text("${media.year ?: "—"} · ${media.type.uppercase()}", color = Color(0xFF9EACD0), fontSize = 11.sp)
    }
}

@Composable
fun BoundedMediaGrid(
    media: List<Media>,
    zoneId: ZoneId,
    vm: StreamViewModel,
    columns: Int
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns.coerceAtLeast(2)),
        modifier = Modifier.fillMaxSize().focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                cardWidth = 180.dp,
                posterHeight = 140.dp
            ) { vm.dispatch(StreamIntent.SelectMedia(item, zoneId)) }
        }
    }
}

@Composable
fun FixedZoneRailSkeleton(cardWidth: Dp, cardHeight: Dp, count: Int = 4) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(count) {
            Box(
                Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .background(Color(0xFF171C27), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF26324A), RoundedCornerShape(12.dp))
            )
        }
    }
}

@Composable
fun FixedHeroSkeleton(height: Dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .background(Color(0xFF171C27), RoundedCornerShape(18.dp))
            .border(1.dp, Color(0xFF26324A), RoundedCornerShape(18.dp))
    )
}

@Composable
fun ZoneEmptyGraphic(label: String) {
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
        Text(label, color = Color.LightGray, fontSize = 14.sp)
    }
}

@Composable
fun ZoneReloadFallback(message: String, onReload: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(message, color = Color(0xFFFF9B9B), modifier = Modifier.weight(1f, fill = false), fontSize = 13.sp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .onFocusChanged { focused = it.isFocused }
                .background(if (focused) Color(0xFF33456F) else Color(0xFF1B2334), RoundedCornerShape(8.dp))
                .border(1.dp, Color(0xFF475C8A), RoundedCornerShape(8.dp))
                .clickable(onClick = onReload)
                .focusable()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_action_reload),
                contentDescription = "Reload",
                modifier = Modifier.size(16.dp)
            )
            Text("Reload", color = Color(0xFFB8C7FF), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
    }
}
