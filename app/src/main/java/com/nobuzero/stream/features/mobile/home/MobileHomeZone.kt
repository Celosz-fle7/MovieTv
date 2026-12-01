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
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.R
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.features.common.BoundedPosterTile
import com.nobuzero.stream.features.common.FixedHeroSkeleton
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.features.mobile.discover.MobileDiscoverZone
import com.nobuzero.stream.features.mobile.profile.MobileProfileZone
import com.nobuzero.stream.features.mobile.search.MobileSearchZone
import com.nobuzero.stream.features.mobile.settings.MobileSettingsZone
import com.nobuzero.stream.presentation.AppDestination
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState

@Composable
fun MobileHomeZone(
    vm: StreamViewModel,
    modifier: Modifier = Modifier
) {
    val shell by vm.shell.collectAsStateWithLifecycle()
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
        bottomBar = {
            NavigationBar(modifier = Modifier.focusGroup().border(1.dp, Color(0xFF1B2334))) {
                labels.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = {
                            vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.NAV_MOBILE_BOTTOM, label))
                            vm.dispatch(StreamIntent.Navigate(tabs[index]))
                        },
                        icon = {
                            Image(
                                painter = painterResource(icons[index]),
                                contentDescription = label,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
        },
        containerColor = Color(0xFF090B10)
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("NOBUZERO", color = Color(0xFFB8C7FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("STREAM", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                }
                Box(
                    Modifier
                        .background(Color(0xFF171C27), RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF2B3854), RoundedCornerShape(10.dp))
                        .clickable { vm.dispatch(StreamIntent.Navigate(AppDestination.SETTINGS)) }
                        .padding(10.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_nav_settings),
                        contentDescription = "Settings",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            when (shell.destination) {
                AppDestination.SEARCH -> MobileSearchZone(vm)
                AppDestination.MY_LIST -> MobileDiscoverZone("My List", ZoneIds.TAB_MY_LIST, vm.catalogController.myList, "Your list is empty", vm)
                AppDestination.DISCOVER -> MobileDiscoverZone("Discover", ZoneIds.TAB_DISCOVER, vm.catalogController.discover, "No content available", vm)
                AppDestination.MOVIES -> MobileDiscoverZone("Movies", ZoneIds.TAB_MOVIES, vm.catalogController.movies, "No movies available", vm)
                AppDestination.SERIES -> MobileDiscoverZone("Series", ZoneIds.TAB_SERIES, vm.catalogController.series, "No series available", vm)
                AppDestination.PROFILE -> MobileProfileZone(vm)
                AppDestination.SETTINGS -> MobileSettingsZone(vm)
                AppDestination.HOME -> {
                    val heroSlice by vm.homeController.hero.collectAsStateWithLifecycle()
                    val trendingSlice by vm.homeController.trending.collectAsStateWithLifecycle()
                    val cwSlice by vm.homeController.continueWatching.collectAsStateWithLifecycle()
                    val popularSlice by vm.homeController.recommended.collectAsStateWithLifecycle()

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                        item(key = "mob_pills", contentType = "pills") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    "All" to AppDestination.HOME,
                                    "Movies" to AppDestination.MOVIES,
                                    "Series" to AppDestination.SERIES
                                ).forEach { (label, dest) ->
                                    Text(
                                        label,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        modifier = Modifier
                                            .background(Color(0xFF171C27), RoundedCornerShape(20.dp))
                                            .border(1.dp, Color(0xFF2B3854), RoundedCornerShape(20.dp))
                                            .clickable { vm.dispatch(StreamIntent.Navigate(dest)) }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                        item(key = "mob_hero", contentType = "hero") {
                            when (val hz = heroSlice.state) {
                                ZoneUiState.Loading -> FixedHeroSkeleton(height = 185.dp)
                                ZoneUiState.Empty -> Text("No featured content available", color = Color.LightGray)
                                is ZoneUiState.Error -> ZoneReloadFallback(hz.message) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.HOME_HERO)) }
                                is ZoneUiState.Content -> heroSlice.featured?.let { media ->
                                    val shape = RoundedCornerShape(18.dp)
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 185.dp)
                                            .clip(shape)
                                            .border(1.dp, Color(0xFF2B3A59), shape)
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
                                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                            Text("FEATURED", color = Color(0xFFB8C7FF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text(media.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                            Text(media.overview, color = Color.LightGray, maxLines = 3)
                                            Spacer(Modifier.height(10.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Image(painter = painterResource(R.drawable.ic_player_play), contentDescription = null, modifier = Modifier.size(14.dp))
                                                Text("Explore & Play", color = Color(0xFFB8C7FF), fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "mob_trending", contentType = "rail") {
                            MobileRailSection("Trending now", ZoneIds.HOME_RAIL_TRENDING, trendingSlice.state, trendingSlice.items, vm)
                        }
                        if (cwSlice.items.isNotEmpty()) {
                            item(key = "mob_cw", contentType = "rail") {
                                MobileRailSection("Continue watching", ZoneIds.HOME_RAIL_CONTINUE_WATCHING, cwSlice.state, cwSlice.items.map { it.media }, vm)
                            }
                        }
                        item(key = "mob_popular", contentType = "rail") {
                            MobileRailSection("Popular", ZoneIds.HOME_RAIL_POPULAR, popularSlice.state, popularSlice.items, vm)
                        }
                    }
                }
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
    vm: StreamViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        when (zoneState) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 140.dp, cardHeight = 165.dp, count = 3)
            ZoneUiState.Empty -> Text("No content available", color = Color.LightGray)
            is ZoneUiState.Error -> ZoneReloadFallback(zoneState.message) { vm.dispatch(StreamIntent.RetryZone(zoneId)) }
            is ZoneUiState.Content -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(media, key = { it.id }, contentType = { "mob_rail_card" }) { item ->
                    BoundedPosterTile(
                        media = item,
                        zoneId = zoneId,
                        vm = vm,
                        cardWidth = 140.dp,
                        posterHeight = 110.dp
                    ) { vm.dispatch(StreamIntent.SelectMedia(item, zoneId)) }
                }
            }
        }
    }
}
