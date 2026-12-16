package com.nobuzero.stream.features.mobile.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.HeroStyle
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.NavBarStyle
import com.nobuzero.stream.domain.RailStyle
import com.nobuzero.stream.domain.ThemeConfig
import com.nobuzero.stream.domain.WatchProgress
import com.nobuzero.stream.features.common.BoundedPosterTile
import com.nobuzero.stream.features.common.FixedHeroSkeleton
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.NewTvGenreShelfRail
import com.nobuzero.stream.features.common.NewTvProviderLogoStrip
import com.nobuzero.stream.features.common.NewTvTabSelectorRow
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.features.mobile.discover.MobileDiscoverZone
import com.nobuzero.stream.features.mobile.profile.MobileProfileZone
import com.nobuzero.stream.features.mobile.search.MobileSearchZone
import com.nobuzero.stream.features.mobile.settings.MobileSettingsZone
import com.nobuzero.stream.presentation.AppDestination
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState
import com.nobuzero.stream.rendering.AppImageLoader
import com.nobuzero.stream.ui.theme.AppTokens
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun MobileHomeZone(
    vm: StreamViewModel,
    modifier: Modifier = Modifier
) {
    val shell by vm.shell.collectAsStateWithLifecycle()
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()
    val theme = settingsSlice.settings.theme
    val tokens = NobuzeroTheme.tokens
    val tabs = listOf(AppDestination.HOME, AppDestination.DISCOVER, AppDestination.SEARCH, AppDestination.MY_LIST, AppDestination.PROFILE)
    val labels = listOf("Home", "Discover", "Search", "My List", "Profile")
    val icons = listOf(
        R.drawable.ic_nav_home,
        R.drawable.ic_nav_discover,
        R.drawable.ic_nav_search,
        R.drawable.ic_nav_mylist,
        R.drawable.ic_nav_profile
    )
    val selectedTab = tabs.indexOf(shell.destination).coerceAtLeast(0)

    Scaffold(
        modifier = modifier,
        containerColor = tokens.background,
        bottomBar = {
            MobileBottomBar(
                labels = labels,
                icons = icons,
                selectedIndex = selectedTab,
                style = theme.navBarStyle,
                labelsVisible = theme.navLabelsVisible,
                onSelect = { index, label ->
                    vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.NAV_MOBILE_BOTTOM, label))
                    vm.dispatch(StreamIntent.Navigate(tabs[index]))
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = tokens.horizontalPadding)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "NOBUZERO",
                    color = tokens.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.2.sp
                )
                Spacer(Modifier.weight(1f))
                HomeHeaderAction(R.drawable.ic_nav_search, "Search") {
                    vm.dispatch(StreamIntent.Navigate(AppDestination.SEARCH))
                }
                Spacer(Modifier.width(4.dp))
                HomeHeaderAction(R.drawable.ic_nav_settings, "Settings") {
                    vm.dispatch(StreamIntent.Navigate(AppDestination.SETTINGS))
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (shell.destination) {
                    AppDestination.SEARCH -> MobileSearchZone(vm)
                    AppDestination.MY_LIST -> MobileDiscoverZone("My List", ZoneIds.TAB_MY_LIST, vm.catalogController.myList, "Your list is empty", vm)
                    AppDestination.DISCOVER -> MobileDiscoverZone("Discover", ZoneIds.TAB_DISCOVER, vm.catalogController.discover, "No content available", vm)
                    AppDestination.MOVIES -> MobileDiscoverZone("Movies", ZoneIds.TAB_MOVIES, vm.catalogController.movies, "No movies available", vm)
                    AppDestination.SERIES -> MobileDiscoverZone("Series", ZoneIds.TAB_SERIES, vm.catalogController.series, "No series available", vm)
                    AppDestination.PROFILE -> MobileProfileZone(vm)
                    AppDestination.SETTINGS -> MobileSettingsZone(vm)
                    AppDestination.HOME -> MobileHomeContent(vm, theme, tokens)
                }
            }
        }
    }
}

@Composable
private fun MobileHomeContent(vm: StreamViewModel, theme: ThemeConfig, tokens: AppTokens) {
    val homeFilter by vm.homeController.homeFilter.collectAsStateWithLifecycle()
    val heroSlice by vm.homeController.hero.collectAsStateWithLifecycle()
    val shelvesSlice by vm.homeController.shelves.collectAsStateWithLifecycle()
    val cwSlice by vm.homeController.continueWatching.collectAsStateWithLifecycle()
    val cardWidth = if (theme.railStyle == RailStyle.THUMBNAIL) 176.dp else 132.dp

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "mob_hero", contentType = "hero") {
            when (val hz = heroSlice.state) {
                ZoneUiState.Loading -> FixedHeroSkeleton(height = if (theme.heroStyle == HeroStyle.COMPACT) 208.dp else 256.dp)
                ZoneUiState.Empty -> Text("No featured content available", color = tokens.textSecondary)
                is ZoneUiState.Error -> ZoneReloadFallback(hz.message) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.HOME_HERO)) }
                is ZoneUiState.Content -> heroSlice.featured?.let { media ->
                    HeroBanner(
                        media = media,
                        theme = theme,
                        onPlay = {
                            vm.dispatch(StreamIntent.PlayMedia(media, ZoneIds.HOME_HERO))
                        },
                        onDetails = {
                            vm.dispatch(StreamIntent.SelectMedia(media, ZoneIds.HOME_HERO))
                        }
                    )
                }
            }
        }
        if (theme.showContinueWatching && cwSlice.items.isNotEmpty()) {
            item(key = "mob_cw", contentType = "rail") {
                ContinueWatchingRail(
                    items = cwSlice.items,
                    cardWidth = cardWidth,
                    vm = vm
                )
            }
        }
        item(key = "mob_providers", contentType = "provider_strip") {
            NewTvProviderLogoStrip(
                selectedOttId = homeFilter.ottId,
                onSelect = { sp -> vm.dispatch(StreamIntent.SelectHomeOtt(sp.id)) }
            )
        }
        item(key = "mob_provider_tabs", contentType = "provider_tabs") {
            NewTvTabSelectorRow(
                selectedTab = homeFilter.tab,
                onSelect = { tab -> vm.dispatch(StreamIntent.SelectHomeTab(tab)) }
            )
        }
        when (val sz = shelvesSlice.state) {
            ZoneUiState.Loading -> {
                item(key = "mob_shelves_loading", contentType = "skeleton") {
                    FixedZoneRailSkeleton(cardWidth = cardWidth, cardHeight = 196.dp, count = 3)
                }
            }
            ZoneUiState.Empty -> {
                item(key = "mob_shelves_empty") {
                    Text("No genre shelves available", color = tokens.textSecondary)
                }
            }
            is ZoneUiState.Error -> {
                item(key = "mob_shelves_err") {
                    ZoneReloadFallback(sz.message) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.HOME_RAIL_TRENDING)) }
                }
            }
            is ZoneUiState.Content -> {
                items(
                    items = shelvesSlice.items,
                    key = { it.id },
                    contentType = { "genre_shelf_rail" }
                ) { shelf ->
                    NewTvGenreShelfRail(
                        shelf = shelf,
                        ottId = homeFilter.ottId,
                        zoneId = ZoneIds.HOME_RAIL_TRENDING,
                        vm = vm,
                        cardWidth = cardWidth
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroBanner(
    media: Media,
    theme: ThemeConfig,
    onPlay: () -> Unit,
    onDetails: () -> Unit
) {
    val tokens = NobuzeroTheme.tokens
    val compact = theme.heroStyle == HeroStyle.COMPACT
    val context = LocalContext.current
    val heroRequest = AppImageLoader.buildRequest(context, media.backdropUrl, crossfade = true)
    val meta = buildList {
        media.year?.let { add(it.toString()) }
        add(media.type.replaceFirstChar { it.uppercase() })
        media.rating?.let { add("★ %.1f".format(it)) }
    }.joinToString("   ·   ")

    Box(
        Modifier
            .fillMaxWidth()
            .height(if (compact) 208.dp else 256.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onDetails)
    ) {
        Image(
            painter = painterResource(R.drawable.bg_hero_fallback),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        if (heroRequest != null) {
            AsyncImage(
                model = heroRequest,
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.5f to tokens.background.copy(alpha = 0.32f),
                        1f to tokens.background
                    )
                )
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(if (compact) 16.dp else 20.dp)
        ) {
            Text(
                media.title,
                color = tokens.textPrimary,
                fontSize = if (compact) 22.sp else 27.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(meta, color = tokens.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            if (!compact && media.overview.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                Text(
                    media.overview,
                    color = tokens.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroActionButton("Play", filled = true, onClick = onPlay)
                HeroActionButton("Details", filled = false, onClick = onDetails)
            }
        }
    }
}

@Composable
private fun HeroActionButton(label: String, filled: Boolean, onClick: () -> Unit) {
    val tokens = NobuzeroTheme.tokens
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (filled) Color.White else Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            color = if (filled) Color.Black else tokens.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ContinueWatchingRail(
    items: List<WatchProgress>,
    cardWidth: Dp,
    vm: StreamViewModel
) {
    val tokens = NobuzeroTheme.tokens
    val zoneId = ZoneIds.HOME_RAIL_CONTINUE_WATCHING
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Continue watching", color = tokens.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.media.id }, contentType = { "mob_cw_card" }) { progress ->
                val ratio = if (progress.durationMs > 0L) {
                    (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0.02f, 1f)
                } else {
                    null
                }
                BoundedPosterTile(
                    media = progress.media,
                    zoneId = zoneId,
                    vm = vm,
                    cardWidth = cardWidth,
                    progressRatio = ratio
                ) {
                    vm.dispatch(StreamIntent.PlayMedia(progress.media, zoneId, progress.episodeId, progress.positionMs))
                }
            }
        }
    }
}

@Composable
private fun HomeHeaderAction(iconRes: Int, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = label,
            alpha = 0.9f,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun MobileRailSection(
    title: String,
    zoneId: ZoneId,
    zoneState: ZoneUiState,
    media: List<Media>,
    theme: ThemeConfig,
    vm: StreamViewModel
) {
    val tokens = NobuzeroTheme.tokens
    val cardWidth = if (theme.railStyle == RailStyle.THUMBNAIL) 176.dp else 132.dp
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = tokens.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        when (zoneState) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(
                cardWidth = cardWidth,
                cardHeight = if (theme.railStyle == RailStyle.THUMBNAIL) 176.dp else 220.dp,
                count = 3
            )
            ZoneUiState.Empty -> Text("No content available", color = tokens.textSecondary)
            is ZoneUiState.Error -> ZoneReloadFallback(zoneState.message) { vm.dispatch(StreamIntent.RetryZone(zoneId)) }
            is ZoneUiState.Content -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(media, key = { it.id }, contentType = { "mob_rail_card" }) { item ->
                    BoundedPosterTile(
                        media = item,
                        zoneId = zoneId,
                        vm = vm,
                        cardWidth = cardWidth
                    ) { vm.dispatch(StreamIntent.PlayMedia(item, zoneId)) }
                }
            }
        }
    }
}

@Composable
private fun MobileBottomBar(
    labels: List<String>,
    icons: List<Int>,
    selectedIndex: Int,
    style: NavBarStyle,
    labelsVisible: Boolean,
    onSelect: (Int, String) -> Unit
) {
    val tokens = NobuzeroTheme.tokens
    Column(
        Modifier
            .fillMaxWidth()
            .background(tokens.surface.copy(alpha = 0.96f))
            .navigationBarsPadding()
    ) {
        Box(Modifier.fillMaxWidth().height(0.75.dp).background(tokens.border.copy(alpha = 0.45f)))
        Row(
            Modifier
                .fillMaxWidth()
                .focusGroup()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val shape = RoundedCornerShape(if (style == NavBarStyle.PILL) 16.dp else 10.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(shape)
                        .background(
                            if (selected && style == NavBarStyle.PILL) tokens.primary.copy(alpha = 0.16f)
                            else if (selected) tokens.surfaceFocus.copy(alpha = 0.55f)
                            else Color.Transparent,
                            shape
                        )
                        .clickable { onSelect(index, label) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Image(
                        painter = painterResource(icons[index]),
                        contentDescription = label,
                        alpha = if (selected) 1f else 0.55f,
                        modifier = Modifier.size(20.dp)
                    )
                    if (labelsVisible && style != NavBarStyle.MINIMAL) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            label,
                            color = if (selected) tokens.textPrimary else tokens.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    if (selected && style != NavBarStyle.PILL) {
                        Box(
                            Modifier
                                .padding(top = 3.dp)
                                .width(16.dp)
                                .height(2.5.dp)
                                .background(tokens.primary, RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }
    }
}
