package com.nobuzero.stream.features.tv.continuewatching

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
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.ZoneUiState

@Composable
fun TvContinueWatchingZone(vm: StreamViewModel) {
    val slice by vm.homeController.continueWatching.collectAsStateWithLifecycle()
    if (slice.items.isEmpty()) return
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Continue watching", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            items(slice.items, key = { it.media.id }, contentType = { "tv_cw_card" }) { progress ->
                val ratio = if (progress.durationMs > 0L) {
                    progress.positionMs.toFloat() / progress.durationMs.toFloat()
                } else 0.1f
                BoundedPosterTile(
                    media = progress.media,
                    zoneId = ZoneIds.HOME_RAIL_CONTINUE_WATCHING,
                    vm = vm,
                    cardWidth = 190.dp,
                    progressRatio = ratio
                ) {
                    vm.dispatch(
                        StreamIntent.PlayMedia(
                            media = progress.media,
                            sourceZone = ZoneIds.HOME_RAIL_CONTINUE_WATCHING,
                            episodeId = progress.episodeId,
                            startPositionMs = progress.positionMs
                        )
                    )
                }
            }
        }
    }
}
