package com.nobuzero.stream.features.tv.player.popup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun PlayerTrackPopupSubZone(
    title: String,
    zoneId: ZoneId,
    options: List<Pair<String, String>>,
    selectedId: String,
    vm: StreamViewModel,
    onSelect: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val firstOptionRequester = remember { FocusRequester() }
    val tokens = NobuzeroTheme.tokens
    LaunchedEffect(zoneId) { runCatching { firstOptionRequester.requestFocus() } }

    Column(
        modifier = modifier
            .widthIn(min = 240.dp, max = 320.dp)
            .background(tokens.surfaceElevated, RoundedCornerShape(14.dp))
            .padding(16.dp)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = tokens.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("✕", color = tokens.textSecondary, modifier = Modifier.clickable(onClick = onClose).focusable().padding(6.dp))
        }
        options.forEachIndexed { idx, (id, label) ->
            var focused by remember { mutableStateOf(false) }
            val active = id == selectedId
            val reqMod = if (idx == 0) Modifier.focusRequester(firstOptionRequester) else Modifier
            Text(
                text = if (active) "●  $label" else label,
                color = if (focused || active) tokens.textPrimary else tokens.textSecondary,
                fontSize = 14.sp,
                modifier = reqMod
                    .fillMaxWidth()
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(zoneId, id))
                    }
                    .background(if (focused) tokens.surfaceFocus else tokens.surface, RoundedCornerShape(8.dp))
                    .clickable { onSelect(id) }
                    .focusable()
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            )
        }
    }
}
