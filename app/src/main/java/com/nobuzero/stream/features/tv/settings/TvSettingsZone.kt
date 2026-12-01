package com.nobuzero.stream.features.tv.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.features.tv.settings.appearance.AppearanceSubZone
import com.nobuzero.stream.features.tv.settings.codec.CodecDecoderSubZone
import com.nobuzero.stream.features.tv.settings.network.NetworkMirrorsSubZone
import com.nobuzero.stream.features.tv.settings.playback.PlaybackSubZone
import com.nobuzero.stream.features.tv.settings.popup.SettingsSelectorPopupSubZone
import com.nobuzero.stream.features.tv.settings.storage.StorageCacheSubZone
import com.nobuzero.stream.features.tv.settings.subtitleaudio.SubtitleAudioSubZone
import com.nobuzero.stream.features.tv.settings.system.SystemInfoSubZone
import com.nobuzero.stream.presentation.StreamViewModel

private enum class TvSettingsSubZone(val label: String) {
    PLAYBACK("Playback Engine"),
    CODEC("Codec & RAM Buffer"),
    SUBTITLE_AUDIO("Subtitle & Audio"),
    NETWORK("Network & Mirrors"),
    STORAGE("Storage & Cache"),
    APPEARANCE("Language & UI"),
    SYSTEM("System & Updates")
}

@Composable
fun TvSettingsZone(vm: StreamViewModel) {
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()
    var activeSubZone by remember { mutableStateOf(TvSettingsSubZone.PLAYBACK) }

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(30.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(230.dp).fillMaxHeight().focusGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Settings", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                TvSettingsSubZone.entries.forEach { sub ->
                    var focused by remember { mutableStateOf(false) }
                    val selected = activeSubZone == sub
                    Text(
                        sub.label,
                        color = if (focused || selected) Color.White else Color.LightGray,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged {
                                focused = it.isFocused
                                if (it.isFocused) activeSubZone = sub
                            }
                            .background(if (focused || selected) Color(0xFF33456F) else Color(0xFF171C27), RoundedCornerShape(10.dp))
                            .clickable { activeSubZone = sub }
                            .focusable()
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                    )
                }
            }

            LazyColumn(Modifier.weight(1f).fillMaxHeight().focusGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    when (activeSubZone) {
                        TvSettingsSubZone.PLAYBACK -> PlaybackSubZone(settingsSlice.settings, vm)
                        TvSettingsSubZone.CODEC -> CodecDecoderSubZone(settingsSlice.settings, vm)
                        TvSettingsSubZone.SUBTITLE_AUDIO -> SubtitleAudioSubZone(settingsSlice.settings, vm)
                        TvSettingsSubZone.NETWORK -> NetworkMirrorsSubZone(settingsSlice.settings, vm)
                        TvSettingsSubZone.STORAGE -> StorageCacheSubZone(vm)
                        TvSettingsSubZone.APPEARANCE -> AppearanceSubZone(settingsSlice.settings, vm)
                        TvSettingsSubZone.SYSTEM -> SystemInfoSubZone(settingsSlice.deviceCodecSummary, vm)
                    }
                }
            }
        }

        settingsSlice.activeSelectorPopup?.let { popup ->
            SettingsSelectorPopupSubZone(popup = popup, vm = vm)
        }
    }
}
