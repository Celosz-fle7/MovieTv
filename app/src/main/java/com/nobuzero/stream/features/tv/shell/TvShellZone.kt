package com.nobuzero.stream.features.tv.shell

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.data.newtv.NewTvCatalogSpec
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.features.common.BoundedMediaGrid
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.NewTvGenreShelfRail
import com.nobuzero.stream.features.common.NewTvProviderLogoStrip
import com.nobuzero.stream.features.common.NewTvTabSelectorRow
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.features.tv.continuewatching.TvContinueWatchingZone
import com.nobuzero.stream.features.tv.hero.TvHeroZone
import com.nobuzero.stream.features.tv.profile.TvProfileZone
import com.nobuzero.stream.features.tv.settings.TvSettingsZone
import com.nobuzero.stream.features.tv.sidebar.TvSidebarZone
import com.nobuzero.stream.presentation.AppDestination
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState
import com.nobuzero.stream.presentation.controllers.RailZoneSlice
import com.nobuzero.stream.ui.theme.NobuzeroTheme
import kotlinx.coroutines.flow.StateFlow

@Composable
fun TvShellZone(
    vm: StreamViewModel,
    modifier: Modifier = Modifier
) {
    val shell by vm.shell.collectAsStateWithLifecycle()
    val profileSlice by vm.profileController.slice.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens

    Row(modifier.fillMaxSize().background(tokens.background)) {
        TvSidebarZone(
            selectedDestination = shell.destination,
            session = profileSlice.session,
            vm = vm
        )

        Box(Modifier.weight(1f).fillMaxHeight()) {
            when (shell.destination) {
                AppDestination.SEARCH -> TvSearchDestination(vm)
                AppDestination.MY_LIST -> TvGridDestination("My List", ZoneIds.TAB_MY_LIST, vm.catalogController.myList, "Your list is empty", vm)
                AppDestination.DISCOVER -> TvGridDestination("Discover", ZoneIds.TAB_DISCOVER, vm.catalogController.discover, "No content available", vm)
                AppDestination.MOVIES -> TvGridDestination("Movies", ZoneIds.TAB_MOVIES, vm.catalogController.movies, "No movies available", vm)
                AppDestination.SERIES -> TvGridDestination("Series", ZoneIds.TAB_SERIES, vm.catalogController.series, "No series available", vm)
                AppDestination.PROFILE -> TvProfileZone(vm)
                AppDestination.SETTINGS -> TvSettingsZone(vm)
                else -> {
                    val homeFilter by vm.homeController.homeFilter.collectAsStateWithLifecycle()
                    val shelvesSlice by vm.homeController.shelves.collectAsStateWithLifecycle()
                    LazyColumn(
                        Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        item(key = "tv_hero", contentType = "hero") { TvHeroZone(vm) }
                        item(key = "tv_continue_watching", contentType = "rail") { TvContinueWatchingZone(vm) }
                        item(key = "tv_providers", contentType = "provider_strip") {
                            NewTvProviderLogoStrip(
                                selectedOttId = homeFilter.ottId,
                                onSelect = { sp -> vm.dispatch(StreamIntent.SelectHomeOtt(sp.id)) },
                                cardHeight = 76.dp
                            )
                        }
                        item(key = "tv_provider_tabs", contentType = "provider_tabs") {
                            NewTvTabSelectorRow(
                                selectedTab = homeFilter.tab,
                                onSelect = { tab -> vm.dispatch(StreamIntent.SelectHomeTab(tab)) }
                            )
                        }
                        when (val sz = shelvesSlice.state) {
                            ZoneUiState.Loading -> item(key = "tv_shelves_loading") {
                                FixedZoneRailSkeleton(cardWidth = 190.dp, cardHeight = 175.dp)
                            }
                            ZoneUiState.Empty -> item(key = "tv_shelves_empty") {
                                Text("No genre shelves available", color = tokens.textSecondary)
                            }
                            is ZoneUiState.Error -> item(key = "tv_shelves_err") {
                                ZoneReloadFallback(sz.message) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.HOME_RAIL_TRENDING)) }
                            }
                            is ZoneUiState.Content -> items(
                                items = shelvesSlice.items,
                                key = { it.id },
                                contentType = { "tv_genre_shelf" }
                            ) { shelf ->
                                NewTvGenreShelfRail(
                                    shelf = shelf,
                                    ottId = homeFilter.ottId,
                                    zoneId = ZoneIds.HOME_RAIL_TRENDING,
                                    vm = vm,
                                    cardWidth = 190.dp,
                                    horizontalSpacing = 18.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSearchDestination(vm: StreamViewModel) {
    val searchSlice by vm.catalogController.search.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    var voiceStatus by remember { mutableStateOf<String?>(null) }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                voiceStatus = null
                vm.dispatch(StreamIntent.SearchChanged(spoken))
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(30.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Search", color = tokens.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Row(
            Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchSlice.query,
                onValueChange = { vm.dispatch(StreamIntent.SearchChanged(it)) },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Search movies, series, or genres") },
                singleLine = true
            )
            var voiceFocused by remember { mutableStateOf(false) }
            Text(
                text = "Voice",
                color = if (voiceFocused) tokens.onPrimary else tokens.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .onFocusChanged { voiceFocused = it.isFocused }
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (voiceFocused) tokens.primary else tokens.surface)
                    .border(1.dp, if (voiceFocused) tokens.borderFocus else tokens.border, RoundedCornerShape(10.dp))
                    .clickable {
                        runCatching {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a movie or series title")
                            }
                            voiceLauncher.launch(intent)
                        }.onFailure {
                            voiceStatus = "Voice input not available on this device"
                        }
                    }
                    .focusable()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            )
        }
        voiceStatus?.let { Text(it, color = tokens.textMuted, fontSize = 12.sp) }

        // Quick Genre Filter Chips micro-zone
        LazyRow(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(searchSlice.genreChips, key = { it }) { chip ->
                var focused by remember { mutableStateOf(false) }
                val active = searchSlice.selectedGenre == chip
                Text(
                    text = chip,
                    color = if (active) tokens.onPrimary else if (focused) tokens.textPrimary else tokens.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (active || focused) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.SEARCH_GENRE_CHIPS, chip))
                        }
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (active) tokens.primary else if (focused) tokens.surfaceFocus else tokens.surface)
                        .border(1.dp, if (focused) tokens.borderFocus else tokens.border, RoundedCornerShape(20.dp))
                        .clickable { vm.dispatch(StreamIntent.SelectSearchGenre(chip)) }
                        .focusable()
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        // Recent Searches micro-zone
        if (searchSlice.recentSearches.isNotEmpty() && searchSlice.query.isBlank()) {
            Row(
                Modifier.fillMaxWidth().focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Recent:", color = tokens.textMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(searchSlice.recentSearches, key = { it }) { recent ->
                        var focused by remember { mutableStateOf(false) }
                        Text(
                            text = recent,
                            color = if (focused) tokens.textPrimary else tokens.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .onFocusChanged {
                                    focused = it.isFocused
                                    if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.SEARCH_RECENT, recent))
                                }
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (focused) tokens.surfaceFocus else tokens.surface)
                                .border(1.dp, if (focused) tokens.borderFocus else tokens.border, RoundedCornerShape(8.dp))
                                .clickable { vm.dispatch(StreamIntent.SearchChanged(recent)) }
                                .focusable()
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Text(
                    "Clear",
                    color = tokens.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { vm.dispatch(StreamIntent.ClearRecentSearches) }.focusable().padding(6.dp)
                )
            }
        }

        when (val z = searchSlice.state) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 180.dp, cardHeight = 160.dp)
            is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.TAB_SEARCH)) }
            ZoneUiState.Empty -> Text(
                if (searchSlice.query.isBlank()) "Pick a genre chip or search for movies and series" else "No results found",
                color = tokens.textSecondary
            )
            is ZoneUiState.Content -> BoundedMediaGrid(searchSlice.results, ZoneIds.TAB_SEARCH, vm, columns = 4)
        }
    }
}

@Composable
private fun TvGridDestination(
    title: String,
    zoneId: ZoneId,
    sliceFlow: StateFlow<RailZoneSlice<Media>>,
    emptyLabel: String,
    vm: StreamViewModel
) {
    val slice by sliceFlow.collectAsStateWithLifecycle()
    val discoverShelves by vm.catalogController.discoverShelves.collectAsStateWithLifecycle()
    val filter by vm.catalogController.filter.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    val isTop10Discover = (zoneId == ZoneIds.TAB_DISCOVER)
    val catalogCategory = when (zoneId) {
        ZoneIds.TAB_DISCOVER -> CatalogCategory.DISCOVER
        ZoneIds.TAB_MOVIES -> CatalogCategory.MOVIES
        ZoneIds.TAB_SERIES -> CatalogCategory.SERIES
        else -> null
    }
    val headerTitle = if (catalogCategory != null) {
        val prov = NewTvCatalogSpec.findProvider(filter.ottId).name
        if (isTop10Discover) "Top 10 · $prov" else "$title · $prov"
    } else title

    Column(Modifier.fillMaxSize().padding(30.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(headerTitle, color = tokens.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (catalogCategory != null) {
            NewTvProviderLogoStrip(
                selectedOttId = filter.ottId,
                onSelect = { sp ->
                    vm.catalogController.selectSubProvider(
                        networkId = sp.id,
                        category = catalogCategory,
                        tab = filter.tab
                    )
                },
                cardHeight = 72.dp
            )
            if (isTop10Discover) {
                NewTvTabSelectorRow(
                    selectedTab = filter.tab,
                    onSelect = { tab -> vm.dispatch(StreamIntent.SelectDiscoverTab(tab)) }
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (isTop10Discover) {
                when (val z = discoverShelves.state) {
                    ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 190.dp, cardHeight = 175.dp)
                    is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(zoneId)) }
                    ZoneUiState.Empty -> Text(emptyLabel, color = tokens.textSecondary)
                    is ZoneUiState.Content -> {
                        if (discoverShelves.items.isEmpty()) Text(emptyLabel, color = tokens.textSecondary)
                        else LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(
                                items = discoverShelves.items,
                                key = { it.id },
                                contentType = { "tv_discover_top10" }
                            ) { shelf ->
                                NewTvGenreShelfRail(
                                    shelf = shelf,
                                    ottId = filter.ottId,
                                    zoneId = zoneId,
                                    vm = vm,
                                    cardWidth = 190.dp,
                                    showRankBadges = true,
                                    horizontalSpacing = 18.dp
                                )
                            }
                        }
                    }
                }
            } else {
                when (val z = slice.state) {
                    ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 180.dp, cardHeight = 160.dp)
                    is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(zoneId)) }
                    ZoneUiState.Empty -> Text(emptyLabel, color = tokens.textSecondary)
                    is ZoneUiState.Content -> {
                        if (slice.items.isEmpty()) Text(emptyLabel, color = tokens.textSecondary)
                        else BoundedMediaGrid(
                            media = slice.items.distinctBy { it.id },
                            zoneId = zoneId,
                            vm = vm,
                            columns = 4,
                            hasMore = slice.hasMore && catalogCategory != null,
                            onLoadMore = catalogCategory?.let { cat -> { vm.catalogController.loadNextPage(cat) } }
                        )
                    }
                }
            }
        }
    }
}
