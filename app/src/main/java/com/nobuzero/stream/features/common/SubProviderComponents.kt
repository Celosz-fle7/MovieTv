package com.nobuzero.stream.features.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.data.newtv.NewTvCatalogSpec
import com.nobuzero.stream.data.newtv.NewTvProviderSpec
import com.nobuzero.stream.data.newtv.NewTvTabType
import com.nobuzero.stream.domain.GenreShelf
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.controllers.GenreWindowSlice
import com.nobuzero.stream.rendering.AppImageLoader
import com.nobuzero.stream.ui.theme.NobuzeroTheme

/**
 * 3-Provider visual strip (Netflix, Prime Video, Hotstar) using official artwork from ott.php.
 * Works across both Mobile touch and Android TV D-pad focus.
 */
@Composable
fun NewTvProviderLogoStrip(
    selectedOttId: String,
    onSelect: (NewTvProviderSpec) -> Unit,
    modifier: Modifier = Modifier,
    cardHeight: Dp = 66.dp
) {
    val tokens = NobuzeroTheme.tokens
    val context = LocalContext.current

    Row(
        modifier = modifier.fillMaxWidth().focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        NewTvCatalogSpec.providers.forEach { sp ->
            val selected = selectedOttId.equals(sp.id, ignoreCase = true)
            var focused by remember { mutableStateOf(false) }
            val brandColor = Color(sp.brandColorHex)
            val cardReq = remember(sp.cardImageUrl) {
                AppImageLoader.buildRequest(context, sp.cardImageUrl, 480, 240, crossfade = true)
            }
            val logoReq = remember(sp.logoUrl) {
                AppImageLoader.buildRequest(context, sp.logoUrl, 320, 120, crossfade = true)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(cardHeight)
                    .onFocusChanged { focused = it.isFocused }
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.surfaceElevated)
                    .border(
                        width = if (selected || focused) 2.dp else 1.dp,
                        color = when {
                            focused -> tokens.borderFocus
                            selected -> brandColor
                            else -> tokens.border.copy(alpha = 0.5f)
                        },
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelect(sp) }
                    .focusable()
            ) {
                if (cardReq != null) {
                    AsyncImage(
                        model = cardReq,
                        contentDescription = sp.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = if (selected) 0.25f else 0.55f),
                                    Color.Black.copy(alpha = if (selected) 0.62f else 0.78f)
                                )
                            )
                        )
                )
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (logoReq != null) {
                        AsyncImage(
                            model = logoReq,
                            contentDescription = sp.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(26.dp)
                        )
                    } else {
                        Text(
                            text = sp.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .width(if (selected) 26.dp else 0.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (selected) brandColor else Color.Transparent)
                    )
                }
            }
        }
    }
}

/**
 * Provider sub-tab selector directly under the 3 provider cards (`All`, `TV Series`, `Movies`).
 */
@Composable
fun NewTvTabSelectorRow(
    selectedTab: NewTvTabType,
    onSelect: (NewTvTabType) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NobuzeroTheme.tokens
    LazyRow(
        modifier = modifier.fillMaxWidth().focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        items(NewTvTabType.entries, key = { it.apiPage }) { tab ->
            val selected = selectedTab == tab
            var focused by remember { mutableStateOf(false) }
            Text(
                text = tab.label,
                color = if (selected) tokens.onPrimary else if (focused) tokens.textPrimary else tokens.textSecondary,
                fontSize = 13.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                    .onFocusChanged { focused = it.isFocused }
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        when {
                            selected -> tokens.primary
                            focused -> tokens.surfaceFocus
                            else -> tokens.surfaceElevated
                        }
                    )
                    .border(
                        width = if (selected || focused) 1.5.dp else 1.dp,
                        color = if (focused) tokens.borderFocus else if (selected) tokens.primary else tokens.border.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable { onSelect(tab) }
                    .focusable()
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            )
        }
    }
}

/**
 * Horizontal scrollable genre shelf rail with a right-side `⋮ ↗` button to open the full Genre Window;
 * tapping any poster immediately starts playback.
 */
@Composable
fun NewTvGenreShelfRail(
    shelf: GenreShelf,
    ottId: String,
    zoneId: ZoneId,
    vm: StreamViewModel,
    cardWidth: Dp,
    showRankBadges: Boolean = false,
    horizontalSpacing: Dp = 10.dp
) {
    val tokens = NobuzeroTheme.tokens
    var expandFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (shelf.isTop10 || showRankBadges) {
                    Text(
                        text = "TOP 10",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFE50914))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = shelf.title,
                    color = tokens.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .onFocusChanged { expandFocused = it.isFocused }
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (expandFocused) tokens.primary else tokens.surfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (expandFocused) tokens.borderFocus else tokens.border.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { vm.dispatch(StreamIntent.OpenGenreWindow(shelf, ottId)) }
                    .focusable()
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "⋮ ↗",
                    color = if (expandFocused) tokens.onPrimary else tokens.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            itemsIndexed(
                items = shelf.items,
                key = { idx, item -> "${shelf.id}_${idx}_${item.id}" },
                contentType = { _, _ -> "newtv_shelf_card" }
            ) { idx, media ->
                BoundedPosterTile(
                    media = media,
                    zoneId = zoneId,
                    vm = vm,
                    cardWidth = cardWidth,
                    rankBadge = if (showRankBadges || shelf.isTop10) idx + 1 else null
                ) {
                    vm.dispatch(StreamIntent.PlayMedia(media, zoneId))
                }
            }
        }
    }
}

/**
 * Full-grid Genre Window ("jendela genre") opened from a shelf's `⋮ ↗` button,
 * showing all items belonging to that genre across rotated batches.
 */
@Composable
fun NewTvGenreWindowOverlay(
    slice: GenreWindowSlice,
    isTv: Boolean,
    vm: StreamViewModel
) {
    val tokens = NobuzeroTheme.tokens
    val prov = NewTvCatalogSpec.findProvider(slice.ottId)
    var closeFocused by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(tokens.background.copy(alpha = 0.96f))
            .statusBarsPadding()
            .padding(horizontal = if (isTv) 30.dp else 14.dp, vertical = if (isTv) 20.dp else 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(18.dp))
                .background(tokens.surface.copy(alpha = 0.95f))
                .border(1.dp, tokens.border.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .padding(if (isTv) 22.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "← Tutup",
                    color = if (closeFocused) tokens.onPrimary else tokens.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .onFocusChanged { closeFocused = it.isFocused }
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (closeFocused) tokens.primary else tokens.surfaceElevated)
                        .border(1.dp, if (closeFocused) tokens.borderFocus else tokens.border, RoundedCornerShape(10.dp))
                        .clickable { vm.dispatch(StreamIntent.CloseGenreWindow) }
                        .focusable()
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = slice.title,
                        color = tokens.textPrimary,
                        fontSize = if (isTv) 22.sp else 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${prov.name} · ${slice.items.size} konten",
                        color = tokens.textSecondary,
                        fontSize = 12.sp
                    )
                }
                if (slice.expanding) {
                    CircularProgressIndicator(
                        color = tokens.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (slice.items.isEmpty()) {
                    Text("Tidak ada konten pada genre ini.", color = tokens.textSecondary)
                } else {
                    BoundedMediaGrid(
                        media = slice.items,
                        zoneId = ZoneIds.GENRE_WINDOW,
                        vm = vm,
                        columns = if (isTv) 5 else 3
                    )
                }
            }
        }
    }
}
