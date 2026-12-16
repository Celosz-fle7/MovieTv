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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.nobuzero.stream.data.newtv.NewTvCatalogSpec
import com.nobuzero.stream.data.newtv.NewTvProviderSpec
import com.nobuzero.stream.data.newtv.NewTvTabType
import com.nobuzero.stream.domain.GenreShelf
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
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
 * Horizontal scrollable genre shelf rail; tapping any poster immediately starts playback.
 */
@Composable
fun NewTvGenreShelfRail(
    shelf: GenreShelf,
    zoneId: ZoneId,
    vm: StreamViewModel,
    cardWidth: Dp,
    showRankBadges: Boolean = false,
    horizontalSpacing: Dp = 10.dp
) {
    val tokens = NobuzeroTheme.tokens
    Column(
        modifier = Modifier.fillMaxWidth().focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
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
