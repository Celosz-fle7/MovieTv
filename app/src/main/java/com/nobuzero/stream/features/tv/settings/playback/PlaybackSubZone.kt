package com.nobuzero.stream.features.tv.settings.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.core.zone.ZoneId
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.AppSettings
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.controllers.SettingsSelectorPopup
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun PlaybackSubZone(s: AppSettings, vm: StreamViewModel) {
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Default Video Quality", s.defaultQuality, ZoneIds.SETTINGS_PLAYBACK, "set_quality", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Default Video Quality",
                        triggerKey = "set_quality",
                        options = listOf("Auto", "2160p", "1080p", "720p", "480p").map { it to it },
                        selectedKey = s.defaultQuality,
                        onSelected = { chosen -> vm.dispatch(StreamIntent.UpdateSettings { it.copy(defaultQuality = chosen) }) }
                    )
                )
            )
        }
        SettingsRowItem("Autoplay Next Episode", if (s.autoplayNextEpisode) "ON" else "OFF", ZoneIds.SETTINGS_PLAYBACK, "set_autoplay", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(autoplayNextEpisode = !it.autoplayNextEpisode) })
        }
        SettingsRowItem("Auto-Skip Intro", if (s.autoSkipIntro) "ON" else "OFF", ZoneIds.SETTINGS_PLAYBACK, "set_skip_intro", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(autoSkipIntro = !it.autoSkipIntro) })
        }
        SettingsRowItem("Seek Step Duration", "${s.seekStepSeconds} seconds", ZoneIds.SETTINGS_PLAYBACK, "set_seek", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Seek Step Duration",
                        triggerKey = "set_seek",
                        options = listOf("5" to "5 seconds", "10" to "10 seconds", "15" to "15 seconds", "30" to "30 seconds"),
                        selectedKey = s.seekStepSeconds.toString(),
                        onSelected = { chosen -> vm.dispatch(StreamIntent.UpdateSettings { it.copy(seekStepSeconds = chosen.toIntOrNull() ?: 10) }) }
                    )
                )
            )
        }
    }
}

@Composable
fun SettingsRowItem(title: String, value: String, zoneId: ZoneId, key: String, vm: StreamViewModel, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val tokens = NobuzeroTheme.tokens
    Row(
        Modifier
            .fillMaxWidth()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(zoneId, key))
            }
            .background(if (focused) tokens.surfaceFocus else tokens.surface, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = tokens.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = tokens.primary, fontSize = 14.sp)
    }
}
