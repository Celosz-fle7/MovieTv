package com.nobuzero.stream.features.mobile.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.features.common.BoundedMediaGrid
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState
import com.nobuzero.stream.presentation.controllers.RailZoneSlice
import com.nobuzero.stream.ui.theme.NobuzeroTheme
import kotlinx.coroutines.flow.StateFlow

@Composable
fun MobileDiscoverZone(
    title: String,
    zoneId: ZoneId,
    sliceFlow: StateFlow<RailZoneSlice<Media>>,
    emptyLabel: String,
    vm: StreamViewModel
) {
    val slice by sliceFlow.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    val catalogCategory = when (zoneId) {
        ZoneIds.TAB_DISCOVER -> CatalogCategory.DISCOVER
        ZoneIds.TAB_MOVIES -> CatalogCategory.MOVIES
        ZoneIds.TAB_SERIES -> CatalogCategory.SERIES
        else -> null
    }
    val genres = remember(catalogCategory) {
        if (catalogCategory == CatalogCategory.SERIES) {
            listOf(
                null to "All",
                "10759" to "Action & Adventure",
                "16" to "Animation",
                "35" to "Comedy",
                "80" to "Crime",
                "99" to "Documentary",
                "18" to "Drama",
                "10751" to "Family",
                "10762" to "Kids",
                "9648" to "Mystery",
                "10765" to "Sci-Fi & Fantasy",
                "10768" to "War & Politics",
                "37" to "Western"
            )
        } else {
            listOf(
                null to "All",
                "28" to "Action",
                "12" to "Adventure",
                "16" to "Animation",
                "35" to "Comedy",
                "80" to "Crime",
                "99" to "Documentary",
                "18" to "Drama",
                "10751" to "Family",
                "14" to "Fantasy",
                "27" to "Horror",
                "9648" to "Mystery",
                "10749" to "Romance",
                "878" to "Sci-Fi",
                "53" to "Thriller",
                "10752" to "War",
                "37" to "Western"
            )
        }
    }
    var selectedGenreId by remember(zoneId) { mutableStateOf<String?>(null) }

    Column {
        Text(title, color = tokens.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (catalogCategory != null) {
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(genres, key = { it.first ?: "all" }) { (id, label) ->
                    val selected = selectedGenreId == id
                    Text(
                        label,
                        color = if (selected) tokens.onPrimary else tokens.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) tokens.primary else tokens.surfaceElevated)
                            .border(
                                0.75.dp,
                                if (selected) tokens.primary else tokens.border.copy(alpha = 0.5f),
                                RoundedCornerShape(20.dp)
                            )
                            .clickable {
                                selectedGenreId = id
                                val cursor = id?.let { "genre:$it" }
                                vm.catalogController.loadCategory(catalogCategory, cursor)
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        when (val z = slice.state) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 150.dp, cardHeight = 220.dp, count = 2)
            is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(zoneId)) }
            ZoneUiState.Empty -> Text(emptyLabel, color = tokens.textSecondary)
            is ZoneUiState.Content -> {
                if (slice.items.isEmpty()) Text(emptyLabel, color = tokens.textSecondary)
                else BoundedMediaGrid(slice.items.distinctBy { it.id }, zoneId, vm, columns = 2)
            }
        }
    }
}
