package com.nobuzero.stream.features.mobile.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    Column {
        OutlinedTextField(
            value = searchSlice.query,
            onValueChange = { vm.dispatch(StreamIntent.SearchChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search movies and series") },
            singleLine = true
        )
        Spacer(Modifier.height(12.dp))
        when (val z = searchSlice.state) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 150.dp, cardHeight = 220.dp, count = 2)
            is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(ZoneIds.TAB_SEARCH)) }
            ZoneUiState.Empty -> Text(
                if (searchSlice.query.isBlank()) "Search for movies and series" else "No results found",
                color = tokens.textSecondary
            )
            is ZoneUiState.Content -> BoundedMediaGrid(searchSlice.results, ZoneIds.TAB_SEARCH, vm, columns = 2)
        }
    }
}
