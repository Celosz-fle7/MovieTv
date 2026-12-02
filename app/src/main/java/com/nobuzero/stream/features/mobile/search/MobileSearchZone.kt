package com.nobuzero.stream.features.mobile.search

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.common.BoundedMediaGrid
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun MobileSearchZone(vm: StreamViewModel) {
    val searchSlice by vm.catalogController.search.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) vm.dispatch(StreamIntent.SearchChanged(spoken))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = searchSlice.query,
                onValueChange = { vm.dispatch(StreamIntent.SearchChanged(it)) },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Search movies, series, or genres") },
                singleLine = true
            )
            Text(
                text = "Voice",
                color = tokens.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.surface)
                    .border(1.dp, tokens.border, RoundedCornerShape(10.dp))
                    .clickable {
                        runCatching {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            }
                            voiceLauncher.launch(intent)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(searchSlice.genreChips, key = { it }) { chip ->
                val active = searchSlice.selectedGenre == chip
                Text(
                    text = chip,
                    color = if (active) tokens.onPrimary else tokens.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (active) tokens.primary else tokens.surface)
                        .border(1.dp, tokens.border, RoundedCornerShape(18.dp))
                        .clickable { vm.dispatch(StreamIntent.SelectSearchGenre(chip)) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        if (searchSlice.recentSearches.isNotEmpty() && searchSlice.query.isBlank()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Recent:", color = tokens.textMuted, fontSize = 12.sp)
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(searchSlice.recentSearches, key = { it }) { recent ->
                        Text(
                            text = recent,
                            color = tokens.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(tokens.surface)
                                .clickable { vm.dispatch(StreamIntent.SearchChanged(recent)) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Text(
                    "Clear",
                    color = tokens.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { vm.dispatch(StreamIntent.ClearRecentSearches) }.padding(4.dp)
                )
            }
        }

        when (val z = searchSlice.state) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 150.dp, cardHeight = 220.dp, count = 2)
            is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.TAB_SEARCH)) }
            ZoneUiState.Empty -> Text(
                if (searchSlice.query.isBlank()) "Pick a genre chip or search for movies and series" else "No results found",
                color = tokens.textSecondary
            )
            is ZoneUiState.Content -> BoundedMediaGrid(searchSlice.results, ZoneIds.TAB_SEARCH, vm, columns = 2)
        }
    }
}
