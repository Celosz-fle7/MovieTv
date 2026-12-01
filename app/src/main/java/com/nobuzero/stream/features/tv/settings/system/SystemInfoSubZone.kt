package com.nobuzero.stream.features.tv.settings.system

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun SystemInfoSubZone(deviceCodecSummary: String, vm: StreamViewModel) {
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Application Version", "NOBUZERO STREAM 1.0.0", ZoneIds.SETTINGS_SYSTEM, "set_ver", vm) { }
        SettingsRowItem("Device Codec Diagnostics", deviceCodecSummary, ZoneIds.SETTINGS_SYSTEM, "set_diag", vm) { }
    }
}
