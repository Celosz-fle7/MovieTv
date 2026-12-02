package com.nobuzero.stream.features.tv.hero

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import com.nobuzero.stream.features.common.formatDurationBadge
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState
import com.nobuzero.stream.ui.theme.NobuzeroTheme
import kotlinx.coroutines.delay

@Composable
fun TvHeroZone(vm: StreamViewModel) {
    val heroSlice by vm.homeController.hero.collectAsStateWithLifecycle()
    val myListIds by vm.catalogController.myListIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val tokens = NobuzeroTheme.tokens

    val slides = remember(heroSlice.carousel, heroSlice.featured) {
        heroSlice.carousel.ifEmpty { listOfNotNull(heroSlice.featured) }
    }
    var activeIndex by remember(slides.size) { mutableIntStateOf(0) }
    var heroHasFocus by remember { mutableStateOf(false) }

    LaunchedEffect(slides.size, heroHasFocus) {
        if (slides.size > 1 && !heroHasFocus) {
            while (true) {
                delay(7_000L)
                activeIndex = (activeIndex + 1) % slides.size
            }
        }
    }

    Column(
        Modifier
            .onFocusChanged { heroHasFocus = it.hasFocus }
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (val heroZoneState = heroSlice.state) {
            ZoneUiState.Loading -> FixedHeroSkeleton(height = 250.dp)
            ZoneUiState.Empty -> Text("No featured content available", color = tokens.textSecondary)
            is ZoneUiState.Error -> ZoneReloadFallback(heroZoneState.message) {
                vm.dispatch(StreamIntent.RetryZone(ZoneIds.HOME_HERO))
            }
            is ZoneUiState.Content -> {
                val media = slides.getOrNull(activeIndex) ?: slides.firstOrNull() ?: return@Column
                val inMyList = media.id in myListIds
                val backdropReq = remember(media.backdropUrl) {
                    media.backdropUrl?.takeIf(String::isNotBlank)?.let { url ->
                        ImageRequest.Builder(context)
                            .data(url)
                            .size(960, 540)
                            .precision(Precision.INEXACT)
                            .build()
                    }
                }
                val shape = RoundedCornerShape(20.dp)

                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 250.dp)
                        .clip(shape)
                        .border(
                            width = if (heroHasFocus) 2.dp else 1.dp,
                            color = if (heroHasFocus) tokens.borderFocus else tokens.border.copy(alpha = 0.6f),
                            shape = shape
                        )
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
                        Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HeroMetaPill(media.type.uppercase(), tokens.primary, tokens.onPrimary)
                            media.year?.let { HeroMetaPill(it.toString(), tokens.surfaceElevated, tokens.textPrimary) }
                            media.maturityRating?.let { HeroMetaPill(it, tokens.surfaceElevated, tokens.textSecondary) }
                            media.rating?.let { HeroMetaPill("★ %.1f".format(it), tokens.surfaceElevated, tokens.primary) }
                            formatDurationBadge(media.durationSeconds)?.let {
                                HeroMetaPill(it, tokens.surfaceElevated, tokens.textSecondary)
                            }
                        }

                        Text(
                            media.title,
                            color = tokens.textPrimary,
                            style = MaterialTheme.typography.displaySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            media.overview,
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(0.72f)
                        )
                        Spacer(Modifier.height(4.dp))

                        Row(
                            Modifier.fillMaxWidth().focusGroup(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                HeroCtaChip(
                                    iconRes = R.drawable.ic_player_play,
                                    label = "Details & Play",
                                    primary = true,
                                    onFocus = { vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.HOME_HERO_CTA, "play_${media.id}")) }
                                ) {
                                    vm.dispatch(StreamIntent.SelectMedia(media, ZoneIds.HOME_HERO))
                                }
                                HeroCtaChip(
                                    iconRes = R.drawable.ic_nav_mylist,
                                    label = if (inMyList) "In My List" else "My List",
                                    primary = false,
                                    onFocus = { vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.HOME_HERO_CTA, "list_${media.id}")) }
                                ) {
                                    vm.dispatch(StreamIntent.ToggleMediaMyList(media))
                                }
                            }

                            if (slides.size > 1) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    slides.forEachIndexed { idx, _ ->
                                        val isSelected = idx == activeIndex
                                        val dotWidth by animateDpAsState(
                                            targetValue = if (isSelected) 22.dp else 7.dp,
                                            animationSpec = tween(180),
                                            label = "heroDotWidth"
                                        )
                                        Box(
                                            Modifier
                                                .height(7.dp)
                                                .width(dotWidth)
                                                .clip(CircleShape)
                                                .background(if (isSelected) tokens.primary else tokens.textMuted.copy(alpha = 0.5f))
                                                .clickable { activeIndex = idx }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetaPill(text: String, bg: Color, fg: Color) {
    Text(
        text = text,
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
private fun HeroCtaChip(
    iconRes: Int,
    label: String,
    primary: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.04f else 1.0f,
        animationSpec = tween(130),
        label = "heroCtaScale"
    )
    val tokens = NobuzeroTheme.tokens
    val bgColor = when {
        primary && focused -> tokens.primary
        primary -> tokens.primary.copy(alpha = 0.9f)
        focused -> tokens.surfaceFocus
        else -> tokens.surface.copy(alpha = 0.85f)
    }
    val fgColor = if (primary) tokens.onPrimary else tokens.textPrimary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) tokens.borderFocus else tokens.border,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Image(painter = painterResource(iconRes), contentDescription = label, modifier = Modifier.size(16.dp))
        Text(label, color = fgColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
