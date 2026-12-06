package com.nobuzero.stream.features.mobile.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.HeroStyle
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.NavBarStyle
import com.nobuzero.stream.domain.RailStyle
import com.nobuzero.stream.domain.ThemeConfig
import com.nobuzero.stream.features.common.BoundedPosterTile
import com.nobuzero.stream.features.common.FixedHeroSkeleton
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.SubProviderLogoRail
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.features.mobile.discover.MobileDiscoverZone
import com.nobuzero.stream.features.mobile.profile.MobileProfileZone
import com.nobuzero.stream.features.mobile.search.MobileSearchZone
import com.nobuzero.stream.features.mobile.settings.MobileSettingsZone
import com.nobuzero.stream.presentation.AppDestination
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState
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
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "NOBUZERO",
                        color = tokens.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        "STREAM",
                        color = tokens.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier
                            .background(tokens.primary.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .border(0.75.dp, tokens.primary.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val updateState by vm.updateState.collectAsStateWithLifecycle()
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.surfaceElevated)
                            .border(
                                0.75.dp,
                                if (updateState.availableRelease != null) tokens.primary else tokens.border.copy(alpha = 0.5f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { vm.dispatch(StreamIntent.CheckAppUpdate(openPopupIfUpToDate = true)) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            if (updateState.availableRelease != null) "Update!" else "Update",
                            color = if (updateState.availableRelease != null) tokens.primary else tokens.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.75.dp, tokens.border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable { vm.dispatch(StreamIntent.Navigate(AppDestination.DISCOVER)) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            "Networks",
                            color = tokens.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.75.dp, tokens.border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable { vm.dispatch(StreamIntent.Navigate(AppDestination.SETTINGS)) }
                            .padding(9.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_nav_settings),
                            contentDescription = "Settings",
                            modifier = Modifier.size(18.dp)
                        )
                    }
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
    val heroSlice by vm.homeController.hero.collectAsStateWithLifecycle()
    val trendingSlice by vm.homeController.trending.collectAsStateWithLifecycle()
    val cwSlice by vm.homeController.continueWatching.collectAsStateWithLifecycle()
    val popularSlice by vm.homeController.recommended.collectAsStateWithLifecycle()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item(key = "mob_pills", contentType = "pills") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "All" to AppDestination.HOME,
                    "Movies" to AppDestination.MOVIES,
                    "Series" to AppDestination.SERIES
                ).forEach { (label, dest) ->
                    val isHome = dest == AppDestination.HOME
                    Text(
                        label,
                        color = if (isHome) tokens.onPrimary else tokens.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isHome) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isHome) tokens.primary else tokens.surfaceElevated)
                            .border(
                                0.75.dp,
                                if (isHome) tokens.primary else tokens.border.copy(alpha = 0.45f),
                                RoundedCornerShape(20.dp)
                            )
                            .clickable { vm.dispatch(StreamIntent.Navigate(dest)) }
                            .padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }
        }
        item(key = "mob_sub_providers", contentType = "sub_providers") {
            val activeFilter by vm.catalogController.filter.collectAsStateWithLifecycle()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Streaming Networks",
                    color = tokens.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                SubProviderLogoRail(
                    selectedNetworkId = activeFilter.networkId,
                    onSelect = { sp -> vm.dispatch(StreamIntent.SelectSubProvider(sp.id)) }
                )
            }
        }
        item(key = "mob_hero", contentType = "hero") {
            when (val hz = heroSlice.state) {
                ZoneUiState.Loading -> FixedHeroSkeleton(height = if (theme.heroStyle == HeroStyle.BACKDROP) 200.dp else 150.dp)
                ZoneUiState.Empty -> Text("No featured content available", color = tokens.textSecondary)
                is ZoneUiState.Error -> ZoneReloadFallback(hz.message) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.HOME_HERO)) }
                is ZoneUiState.Content -> heroSlice.featured?.let { media ->
                    HeroBanner(media = media, theme = theme, vm = vm)
                }
            }
        }
        if (theme.showTrending) {
            item(key = "mob_trending", contentType = "rail") {
                MobileRailSection("Trending now", ZoneIds.HOME_RAIL_TRENDING, trendingSlice.state, trendingSlice.items, theme, vm)
            }
        }
        if (theme.showContinueWatching && cwSlice.items.isNotEmpty()) {
            item(key = "mob_cw", contentType = "rail") {
                MobileRailSection("Continue watching", ZoneIds.HOME_RAIL_CONTINUE_WATCHING, cwSlice.state, cwSlice.items.map { it.media }, theme, vm)
            }
        }
        if (theme.showPopular) {
            item(key = "mob_popular", contentType = "rail") {
                MobileRailSection("Popular", ZoneIds.HOME_RAIL_POPULAR, popularSlice.state, popularSlice.items, theme, vm)
            }
        }
    }
}

@Composable
private fun HeroBanner(media: Media, theme: ThemeConfig, vm: StreamViewModel) {
    val tokens = NobuzeroTheme.tokens
    val compact = theme.heroStyle == HeroStyle.COMPACT
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 156.dp else 210.dp)
            .clip(shape)
            .border(0.75.dp, tokens.border.copy(alpha = 0.45f), shape)
            .clickable { vm.dispatch(StreamIntent.SelectMedia(media, ZoneIds.HOME_HERO)) }
    ) {
        Image(
            painter = painterResource(R.drawable.bg_hero_fallback),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        Image(
            painter = painterResource(R.drawable.bg_hero_scrim),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize()
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(if (compact) 14.dp else 20.dp)
        ) {
            Text("FEATURED", color = tokens.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(
                media.title,
                color = tokens.textPrimary,
                fontSize = if (compact) 20.sp else 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!compact) {
                Text(media.overview, color = tokens.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(painter = painterResource(R.drawable.ic_player_play), contentDescription = null, modifier = Modifier.size(14.dp))
                Text("Explore & Play", color = tokens.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = tokens.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
                    ) { vm.dispatch(StreamIntent.SelectMedia(item, zoneId)) }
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
