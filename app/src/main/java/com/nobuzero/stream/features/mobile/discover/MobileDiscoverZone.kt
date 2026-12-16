package com.nobuzero.stream.features.mobile.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.nobuzero.stream.data.newtv.NewTvCatalogSpec
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.features.common.BoundedMediaGrid
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.NewTvGenreShelfRail
import com.nobuzero.stream.features.common.NewTvProviderLogoStrip
import com.nobuzero.stream.features.common.NewTvTabSelectorRow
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
    val discoverShelves by vm.catalogController.discoverShelves.collectAsStateWithLifecycle()
    val filter by vm.catalogController.filter.collectAsStateWithLifecycle()
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    val isTop10Discover = (zoneId == ZoneIds.TAB_DISCOVER)
    val catalogCategory = when (zoneId) {
        ZoneIds.TAB_DISCOVER -> CatalogCategory.DISCOVER
        ZoneIds.TAB_MOVIES -> CatalogCategory.MOVIES
        ZoneIds.TAB_SERIES -> CatalogCategory.SERIES
        else -> null
    }
    val providerName = NewTvCatalogSpec.findProvider(filter.ottId).name
    val cardWidth = if (settingsSlice.settings.theme.railStyle == com.nobuzero.stream.domain.RailStyle.THUMBNAIL) 168.dp else 128.dp

    Column(Modifier.fillMaxSize()) {
        Text(
            text = if (isTop10Discover) "Top 10 · $providerName" else title,
            color = tokens.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        if (catalogCategory != null) {
            Spacer(Modifier.height(10.dp))
            NewTvProviderLogoStrip(
                selectedOttId = filter.ottId,
                onSelect = { sp ->
                    vm.catalogController.selectSubProvider(
                        networkId = sp.id,
                        category = catalogCategory,
                        tab = filter.tab
                    )
                },
                cardHeight = 62.dp
            )
            if (isTop10Discover) {
                Spacer(Modifier.height(10.dp))
                NewTvTabSelectorRow(
                    selectedTab = filter.tab,
                    onSelect = { tab -> vm.dispatch(StreamIntent.SelectDiscoverTab(tab)) }
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (isTop10Discover) {
                when (val z = discoverShelves.state) {
                    ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = cardWidth, cardHeight = 192.dp, count = 3)
                    is ZoneUiState.Error -> ZoneReloadFallback(z.message) { vm.dispatch(StreamIntent.RetryZone(zoneId)) }
                    ZoneUiState.Empty -> Text(emptyLabel, color = tokens.textSecondary)
                    is ZoneUiState.Content -> {
                        if (discoverShelves.items.isEmpty()) {
                            Text(emptyLabel, color = tokens.textSecondary)
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(18.dp),
                                contentPadding = PaddingValues(bottom = 20.dp)
                            ) {
                                items(
                                    items = discoverShelves.items,
                                    key = { it.id },
                                    contentType = { "discover_top10_shelf" }
                                ) { shelf ->
                                    NewTvGenreShelfRail(
                                        shelf = shelf,
                                        ottId = filter.ottId,
                                        zoneId = zoneId,
                                        vm = vm,
                                        cardWidth = cardWidth,
                                        showRankBadges = true
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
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
}
