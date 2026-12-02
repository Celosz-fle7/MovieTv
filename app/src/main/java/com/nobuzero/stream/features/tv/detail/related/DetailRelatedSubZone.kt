package com.nobuzero.stream.features.tv.detail.related

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.features.common.BoundedPosterTile
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

/**
 * Isolated Related / More Like This rail micro-zone (ZoneIds.DETAIL_RELATED).
 */
@Composable
fun DetailRelatedSubZone(
    related: List<Media>,
    vm: StreamViewModel,
    cardWidth: Dp = 170.dp
) {
    if (related.isEmpty()) return
    val tokens = NobuzeroTheme.tokens
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("More Like This", color = tokens.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(related, key = { it.id }, contentType = { "detail_related_card" }) { item ->
                BoundedPosterTile(
                    media = item,
                    zoneId = ZoneIds.DETAIL_RELATED,
                    vm = vm,
                    cardWidth = cardWidth
                ) { vm.dispatch(StreamIntent.SelectMedia(item, ZoneIds.DETAIL_RELATED)) }
            }
        }
    }
}
