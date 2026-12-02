package com.nobuzero.stream.features.tv.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.common.BoundedMediaGrid
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.features.tv.continuewatching.TvContinueWatchingZone
import com.nobuzero.stream.features.tv.hero.TvHeroZone
import com.nobuzero.stream.features.tv.profile.TvProfileZone
import com.nobuzero.stream.features.tv.recommended.TvRecommendedZone
import com.nobuzero.stream.features.tv.settings.TvSettingsZone
import com.nobuzero.stream.features.tv.sidebar.TvSidebarZone
import com.nobuzero.stream.features.tv.trending.TvTrendingZone
import com.nobuzero.stream.presentation.AppDestination
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState
import com.nobuzero.stream.presentation.controllers.RailZoneSlice
import com.nobuzero.stream.ui.theme.NobuzeroTheme
import kotlinx.coroutines.flow.StateFlow
import com.nobuzero.stream.domain.Media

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
                AppDestination.MOVIES -> TvGridDestination("Movies", ZoneIds.TAB_MOVIES, vm.catalogController.movies, "No movies available", vm)
                AppDestination.SERIES -> TvGridDestination("Series", ZoneIds.TAB_SERIES, vm.catalogController.series, "No series available", vm)
                AppDestination.PROFILE -> TvProfileZone(vm)
                AppDestination.SETTINGS -> TvSettingsZone(vm)
                else -> LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    item(key = "tv_hero", contentType = "hero") { TvHeroZone(vm) }
                    item(key = "tv_trending", contentType = "rail") { TvTrendingZone(vm) }
                    item(key = "tv_continue_watching", contentType = "rail") { TvContinueWatchingZone(vm) }
                    item(key = "tv_recommended", contentType = "rail") { TvRecommendedZone(vm) }
                }
            }
        }
    }
}

@Composable
private fun TvSearchDestination(vm: StreamViewModel) {
    val searchSlice by vm.catalogController.search.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(30.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Search", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = searchSlice.query,
            onValueChange = { vm.dispatch(StreamIntent.SearchChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search movies and series") },
            singleLine = true
        )
        when (val z = searchSlice.state) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 180.dp, cardHeight = 160.dp)
            is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.TAB_SEARCH)) }
            ZoneUiState.Empty -> Text(
                if (searchSlice.query.isBlank()) "Search for movies and series" else "No results found",
                color = Color.LightGray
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
    Column(Modifier.fillMaxSize().padding(30.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        when (val z = slice.state) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 180.dp, cardHeight = 160.dp)
            is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(zoneId)) }
            ZoneUiState.Empty -> Text(emptyLabel, color = Color.LightGray)
            is ZoneUiState.Content -> {
                if (slice.items.isEmpty()) Text(emptyLabel, color = Color.LightGray)
                else BoundedMediaGrid(slice.items.distinctBy { it.id }, zoneId, vm, columns = 4)
            }
        }
    }
}
