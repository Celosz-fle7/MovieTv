package com.nobuzero.stream.features.tv.settings.popup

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.controllers.SettingsSelectorPopup

/**
 * Isolated Settings Selector Popup Sub-Zone (BackManager.Layer.SETTINGS_POPUP).
 * Traps D-pad focus inside the option list and returns focus to the triggering settings row on close.
 */
@Composable
fun SettingsSelectorPopupSubZone(
    popup: SettingsSelectorPopup,
    vm: StreamViewModel,
    modifier: Modifier = Modifier
) {
    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(popup.triggerKey) { runCatching { firstRequester.requestFocus() } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable { vm.dispatch(StreamIntent.CloseSettingsSelector) }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(32.dp)
                .widthIn(min = 260.dp, max = 340.dp)
                .background(Color(0xF5171C27), RoundedCornerShape(14.dp))
                .padding(18.dp)
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(popup.title, color = Color(0xFFB8C7FF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    "✕",
                    color = Color.LightGray,
                    modifier = Modifier
                        .clickable { vm.dispatch(StreamIntent.CloseSettingsSelector) }
                        .focusable()
                        .padding(6.dp)
                )
            }
            popup.options.forEachIndexed { idx, (key, label) ->
                var focused by remember { mutableStateOf(false) }
                val active = key == popup.selectedKey
                val reqMod = if (idx == 0) Modifier.focusRequester(firstRequester) else Modifier
                Text(
                    text = if (active) "●  $label" else label,
                    color = if (focused || active) Color.White else Color.LightGray,
                    fontSize = 14.sp,
                    modifier = reqMod
                        .fillMaxWidth()
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.SETTINGS_POPUP_SELECTOR, key))
                        }
                        .background(if (focused) Color(0xFF33456F) else Color(0xFF1B2334), RoundedCornerShape(8.dp))
                        .clickable {
                            popup.onSelected(key)
                            vm.dispatch(StreamIntent.CloseSettingsSelector)
                        }
                        .focusable()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}
