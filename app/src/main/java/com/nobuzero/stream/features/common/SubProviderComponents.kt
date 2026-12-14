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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nobuzero.stream.data.flixvision.CatalogFilterQuery
import com.nobuzero.stream.data.flixvision.FlixVisionCatalogSpec
import com.nobuzero.stream.data.flixvision.MediaFilterType
import com.nobuzero.stream.data.flixvision.SortByOption
import com.nobuzero.stream.data.flixvision.SubProviderSpec
import com.nobuzero.stream.ui.theme.NobuzeroTheme

/**
 * Horizontal strip of 18 FlixVision Sub-Provider logo cards (Netflix, Disney+, Prime Video, etc.).
 * Supports both Mobile touch and Android TV D-pad focus.
 */
@Composable
fun SubProviderLogoRail(
    selectedNetworkId: String?,
    onSelect: (SubProviderSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NobuzeroTheme.tokens
    LazyRow(
        modifier = modifier.fillMaxWidth().focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        items(FlixVisionCatalogSpec.subProviders, key = { it.id }) { sp ->
            val selected = selectedNetworkId == sp.id
            var focused by remember { mutableStateOf(false) }
            val brandColor = Color(sp.brandColorHex)
            val context = LocalContext.current
            val logoReq = remember(sp.logoUrl) {
                sp.logoUrl?.let { url ->
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(true)
                        .build()
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(96.dp)
                    .onFocusChanged { focused = it.isFocused }
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                brandColor.copy(alpha = if (selected || focused) 0.34f else 0.16f),
                                tokens.surfaceElevated
                            )
                        )
                    )
                    .border(
                        width = if (selected || focused) 1.5.dp else 0.75.dp,
                        color = when {
                            focused -> tokens.borderFocus
                            selected -> tokens.primary
                            else -> tokens.border.copy(alpha = 0.55f)
                        },
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelect(sp) }
                    .focusable()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = if (sp.logoUrl != null) 0.92f else 0.08f))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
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
                            text = sp.shortBadge,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = sp.name,
                    color = if (selected || focused) tokens.textPrimary else tokens.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Compact text tabs for the 18 FlixVision networks.
 * Used by the mobile Discover surface instead of the oversized logo rail.
 */
@Composable
fun NetworkTabRow(
    selectedNetworkId: String?,
    onSelect: (SubProviderSpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NobuzeroTheme.tokens
    LazyRow(
        modifier = modifier.fillMaxWidth().focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        items(FlixVisionCatalogSpec.subProviders, key = { it.id }) { sp ->
            val selected = selectedNetworkId == sp.id
            var focused by remember { mutableStateOf(false) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .onFocusChanged { focused = it.isFocused }
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(sp) }
                    .focusable()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = sp.name,
                    color = if (selected || focused) tokens.textPrimary else tokens.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .width(if (selected) 18.dp else 0.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (selected) tokens.primary else Color.Transparent)
                )
            }
        }
    }
}

/**
 * Multi-tier filter bar shown after selecting a sub-provider:
 * 1) Type: Series / Movies
 * 2) Sort By: Popularity / Release Date
 * 3) Genre list (All, Action & Adventure, Animation, Comedy, Crime, Documentary, Drama, Family, Kids, Mystery, News, Reality, Sci-Fi & Fantasy, Soap, Talk, War & Politics, Western)
 * 4) Year: All Years, 2026..2012
 */
@Composable
fun SubProviderFilterBar(
    filter: CatalogFilterQuery,
    allowTypeSwitch: Boolean = true,
    onFilterChanged: ((CatalogFilterQuery) -> CatalogFilterQuery) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NobuzeroTheme.tokens
    val genres = remember(filter.mediaType) { FlixVisionCatalogSpec.genresFor(filter.mediaType) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Row 1: Type (Series / Movies) + Sort By (Popularity / Release Date)
        LazyRow(
            modifier = Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (allowTypeSwitch) {
                items(MediaFilterType.entries, key = { "type_${it.apiType}" }) { typeOpt ->
                    FilterChipItem(
                        label = typeOpt.label,
                        selected = filter.mediaType == typeOpt,
                        accent = true,
                        onClick = {
                            if (filter.mediaType != typeOpt) {
                                onFilterChanged { it.copy(mediaType = typeOpt, genreId = null) }
                            }
                        }
                    )
                }
            }
            items(SortByOption.entries, key = { "sort_${it.key}" }) { sortOpt ->
                FilterChipItem(
                    label = "by ${sortOpt.label}",
                    selected = filter.sortBy == sortOpt,
                    accent = false,
                    onClick = {
                        if (filter.sortBy != sortOpt) {
                            onFilterChanged { it.copy(sortBy = sortOpt) }
                        }
                    }
                )
            }
        }

        // Row 2: Genres
        LazyRow(
            modifier = Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(genres, key = { it.id ?: "genre_all" }) { genre ->
                FilterChipItem(
                    label = genre.label,
                    selected = filter.genreId == genre.id,
                    accent = true,
                    onClick = {
                        onFilterChanged { it.copy(genreId = genre.id) }
                    }
                )
            }
        }

        // Row 3: Years
        LazyRow(
            modifier = Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(FlixVisionCatalogSpec.years, key = { it?.toString() ?: "year_all" }) { yr ->
                FilterChipItem(
                    label = yr?.toString() ?: "All Years",
                    selected = filter.year == yr,
                    accent = false,
                    onClick = {
                        onFilterChanged { it.copy(year = yr) }
                    }
                )
            }
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    accent: Boolean,
    onClick: () -> Unit
) {
    val tokens = NobuzeroTheme.tokens
    var focused by remember { mutableStateOf(false) }
    val activeBg = if (accent) tokens.primary else tokens.surfaceFocus
    val activeFg = if (accent) tokens.onPrimary else tokens.textPrimary
    Text(
        text = label,
        color = if (selected) activeFg else if (focused) tokens.textPrimary else tokens.textSecondary,
        fontSize = 12.sp,
        fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) activeBg else if (focused) tokens.surfaceFocus else tokens.surfaceElevated)
            .then(
                if (selected || focused) {
                    Modifier.border(
                        width = 1.dp,
                        color = if (focused) tokens.borderFocus else tokens.primary,
                        shape = RoundedCornerShape(8.dp)
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}
