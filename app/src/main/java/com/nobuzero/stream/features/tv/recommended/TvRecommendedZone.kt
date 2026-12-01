package com.nobuzero.stream.features.tv.recommended

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.common.BoundedPosterTile
import com.nobuzero.stream.features.common.FixedZoneRailSkeleton
import com.nobuzero.stream.features.common.ZoneReloadFallback
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState

@Composable
fun TvRecommendedZone(vm: StreamViewModel) {
    val slice by vm.homeController.recommended.collectAsStateWithLifecycle()
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Popular / Recommended", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        when (val z = slice.state) {
            ZoneUiState.Loading -> FixedZoneRailSkeleton(cardWidth = 190.dp, cardHeight = 175.dp)
            ZoneUiState.Empty -> Text("No recommendations available", color = Color.LightGray)
            is ZoneUiState.Error -> ZoneReloadFallback(z.message) {
                vm.dispatch(StreamIntent.RetryZone(ZoneIds.HOME_RAIL_POPULAR))
            }
            is ZoneUiState.Content -> LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                items(slice.items, key = { it.id }, contentType = { "tv_rail_card" }) { media ->
                    BoundedPosterTile(
                        media = media,
                        zoneId = ZoneIds.HOME_RAIL_POPULAR,
                        vm = vm,
                        cardWidth = 190.dp,
                        posterHeight = 115.dp
                    ) { vm.dispatch(StreamIntent.SelectMedia(media, ZoneIds.HOME_RAIL_POPULAR)) }
                }
            }
        }
    }
}
