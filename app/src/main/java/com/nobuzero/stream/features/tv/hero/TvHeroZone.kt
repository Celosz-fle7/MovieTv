package com.nobuzero.stream.features.tv.hero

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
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
import com.nobuzero.stream.features.common.FixedHeroSkeleton
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun TvHeroZone(vm: StreamViewModel) {
    val heroSlice by vm.homeController.hero.collectAsStateWithLifecycle()
    val myListIds by vm.catalogController.myListIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val tokens = NobuzeroTheme.tokens

    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("HERO · FEATURED", color = tokens.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        when (val heroZoneState = heroSlice.state) {
            ZoneUiState.Loading -> FixedHeroSkeleton(height = 220.dp)
            ZoneUiState.Empty -> Text("No featured content available", color = tokens.textSecondary)
            is ZoneUiState.Error -> ZoneReloadFallback(heroZoneState.message) {
                vm.dispatch(StreamIntent.RetryZone(ZoneIds.HOME_HERO))
            }
            is ZoneUiState.Content -> heroSlice.featured?.let { media ->
                val inMyList = media.id in myListIds
                var focused by remember { mutableStateOf(false) }
                val backdropReq = remember(media.backdropUrl) {
                    media.backdropUrl?.takeIf(String::isNotBlank)?.let { url ->
                        ImageRequest.Builder(context)
                            .data(url)
                            .size(960, 540)
                            .precision(Precision.INEXACT)
                            .build()
                    }
                }
                val shape = RoundedCornerShape(18.dp)

                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp)
                        .clip(shape)
                        .border(if (focused) 2.dp else 1.dp, if (focused) tokens.borderFocus else tokens.border, shape)
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.HOME_HERO, media.id))
                        }
                        .clickable { vm.dispatch(StreamIntent.SelectMedia(media, ZoneIds.HOME_HERO)) }
                        .focusable()
                ) {
                    Image(
                        painter = painterResource(R.drawable.bg_hero_fallback),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    if (backdropReq != null) {
                        AsyncImage(
                            model = backdropReq,
                            contentDescription = media.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                    Image(
                        painter = painterResource(R.drawable.bg_hero_scrim),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.matchParentSize()
                    )

                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "FEATURED · ${media.year ?: "—"} · ${media.maturityRating ?: "ALL"}",
                            color = tokens.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(media.title, color = tokens.textPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text(media.overview, color = tokens.textSecondary, maxLines = 3, modifier = Modifier.fillMaxWidth(0.75f))
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HeroCtaChip(R.drawable.ic_player_play, "Details & Play") {
                                vm.dispatch(StreamIntent.SelectMedia(media, ZoneIds.HOME_HERO))
                            }
                            HeroCtaChip(R.drawable.ic_nav_mylist, if (inMyList) "In My List" else "My List") {
                                vm.dispatch(StreamIntent.ToggleMediaMyList(media))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCtaChip(iconRes: Int, label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val tokens = NobuzeroTheme.tokens
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) tokens.surfaceFocus else tokens.surface.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
            .border(1.dp, if (focused) tokens.borderFocus else tokens.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Image(painter = painterResource(iconRes), contentDescription = label, modifier = Modifier.size(16.dp))
        Text(label, color = tokens.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
