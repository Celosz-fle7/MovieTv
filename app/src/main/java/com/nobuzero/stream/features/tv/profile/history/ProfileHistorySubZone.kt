package com.nobuzero.stream.features.tv.profile.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.WatchProgress
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun ProfileHistorySubZone(items: List<WatchProgress>, vm: StreamViewModel) {
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Continue Watching (${items.size} recent titles)", color = Color(0xFFB8C7FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (items.isEmpty()) {
            Text("No watch history yet", color = Color.LightGray, fontSize = 14.sp)
        } else {
            items.forEach { prog ->
                var focused by remember { mutableStateOf(false) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.PROFILE_HISTORY, prog.media.id))
                        }
                        .background(if (focused) Color(0xFF33456F) else Color(0xFF1B2334), RoundedCornerShape(10.dp))
                        .clickable { vm.dispatch(StreamIntent.SelectMedia(prog.media, ZoneIds.PROFILE_HISTORY)) }
                        .focusable()
                        .padding(14.dp)
                ) {
                    Text(prog.media.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Resume from ${prog.positionMs / 1000}s", color = Color.LightGray, fontSize = 12.sp)
                }
            }
        }
    }
}
