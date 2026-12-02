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
import com.nobuzero.stream.domain.Media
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
    val tokens = NobuzeroTheme.tokens
    Column(Modifier.fillMaxSize().padding(30.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, color = tokens.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        when (val z = slice.state) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 180.dp, cardHeight = 160.dp)
            is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(zoneId)) }
            ZoneUiState.Empty -> Text(emptyLabel, color = tokens.textSecondary)
            is ZoneUiState.Content -> {
                if (slice.items.isEmpty()) Text(emptyLabel, color = tokens.textSecondary)
                else BoundedMediaGrid(slice.items.distinctBy { it.id }, zoneId, vm, columns = 4)
            }
        }
    }
}
