package com.nobuzero.stream.features.mobile.discover

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.data.flixvision.FlixVisionCatalogSpec
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.features.common.BoundedMediaGrid
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.NetworkTabRow
import com.nobuzero.stream.features.common.SubProviderFilterBar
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
    val filter by vm.catalogController.filter.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    val catalogCategory = when (zoneId) {
        ZoneIds.TAB_DISCOVER -> CatalogCategory.DISCOVER
        ZoneIds.TAB_MOVIES -> CatalogCategory.MOVIES
        ZoneIds.TAB_SERIES -> CatalogCategory.SERIES
        else -> null
    }
    val netName = FlixVisionCatalogSpec.findSubProvider(filter.networkId).name

    Column(Modifier.fillMaxSize()) {
        Text(title, color = tokens.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (catalogCategory != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                "$netName · ${filter.mediaType.label}",
                color = tokens.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(12.dp))
            NetworkTabRow(
                selectedNetworkId = filter.networkId,
                onSelect = { sp ->
                    vm.catalogController.selectSubProvider(
                        networkId = sp.id,
                        category = catalogCategory,
                        mediaType = filter.mediaType
                    )
                }
            )
            Spacer(Modifier.height(10.dp))
            SubProviderFilterBar(
                filter = filter,
                allowTypeSwitch = (catalogCategory == CatalogCategory.DISCOVER),
                onFilterChanged = { transform ->
                    vm.catalogController.updateFilter(catalogCategory, transform)
                }
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val z = slice.state) {
                ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 150.dp, cardHeight = 220.dp, count = 2)
                is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(zoneId)) }
                ZoneUiState.Empty -> Text(emptyLabel, color = tokens.textSecondary)
                is ZoneUiState.Content -> {
                    if (slice.items.isEmpty()) {
                        Text(emptyLabel, color = tokens.textSecondary)
                    } else {
                        BoundedMediaGrid(
                            media = slice.items.distinctBy { it.id },
                            zoneId = zoneId,
                            vm = vm,
                            columns = 2,
                            hasMore = slice.hasMore && catalogCategory != null,
                            onLoadMore = catalogCategory?.let { cat -> { vm.catalogController.loadNextPage(cat) } }
                        )
                    }
                }
            }
        }
    }
}
