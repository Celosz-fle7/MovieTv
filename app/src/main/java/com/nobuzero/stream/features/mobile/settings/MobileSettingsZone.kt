package com.nobuzero.stream.features.mobile.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.domain.CodecPreference
import com.nobuzero.stream.domain.DecoderPreference
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun MobileSettingsZone(vm: StreamViewModel) {
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()
    val s = settingsSlice.settings
    val qualities = listOf("Auto", "1080p", "720p", "480p")

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Text("Settings", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item {
            MobileSettingItem("Playback · Default Quality", s.defaultQuality) {
                val next = qualities[(qualities.indexOf(s.defaultQuality) + 1) % qualities.size]
                vm.dispatch(StreamIntent.UpdateSettings { it.copy(defaultQuality = next) })
            }
            MobileSettingItem("Playback · Autoplay Next", if (s.autoplayNextEpisode) "ON" else "OFF") {
                vm.dispatch(StreamIntent.UpdateSettings { it.copy(autoplayNextEpisode = !it.autoplayNextEpisode) })
            }
            MobileSettingItem("Codec · Decoder Mode", s.decoderPreference.name) {
                val all = DecoderPreference.entries
                vm.dispatch(StreamIntent.UpdateSettings { it.copy(decoderPreference = all[(it.decoderPreference.ordinal + 1) % all.size]) })
            }
            MobileSettingItem("Codec · Preferred Codec", s.codecPreference.name) {
                val all = CodecPreference.entries
                vm.dispatch(StreamIntent.UpdateSettings { it.copy(codecPreference = all[(it.codecPreference.ordinal + 1) % all.size]) })
            }
            MobileSettingItem("Subtitles · Default Language", s.defaultSubtitleLanguage.uppercase()) {
                val next = if (s.defaultSubtitleLanguage == "id") "en" else "id"
                vm.dispatch(StreamIntent.UpdateSettings { it.copy(defaultSubtitleLanguage = next) })
            }
            MobileSettingItem("Network · Cellular Data Saver", if (s.cellularDataSaver) "ON" else "OFF") {
                vm.dispatch(StreamIntent.UpdateSettings { it.copy(cellularDataSaver = !it.cellularDataSaver) })
            }
            MobileSettingItem("Player · Gesture Brightness/Volume", if (s.mobileGestureControls) "ON" else "OFF") {
                vm.dispatch(StreamIntent.UpdateSettings { it.copy(mobileGestureControls = !it.mobileGestureControls) })
            }
            MobileSettingItem("Storage · Clear Catalog Cache", "Flush all micro-zone caches") {
                vm.dispatch(StreamIntent.ClearAppCache)
            }
            MobileSettingItem("System · Device Codecs", settingsSlice.deviceCodecSummary) { }
        }
    }
}

@Composable
private fun MobileSettingItem(title: String, value: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .background(Color(0xFF171C27), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = Color(0xFFB8C7FF), fontSize = 12.sp)
    }
}
