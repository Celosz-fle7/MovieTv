package com.nobuzero.stream.features.tv.settings.system

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.BuildConfig
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun SystemInfoSubZone(deviceCodecSummary: String, vm: StreamViewModel) {
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val updateStatus = when {
        updateState.checking -> "Memeriksa GitHub Releases..."
        updateState.availableRelease != null -> "v${updateState.availableRelease?.versionName} tersedia — Klik untuk update"
        updateState.statusMessage != null -> updateState.statusMessage.orEmpty()
        else -> "Klik untuk cek pembaruan otomatis"
    }

    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem(
            "Application Version",
            "NOBUZERO STREAM ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            ZoneIds.SETTINGS_SYSTEM,
            "set_ver",
            vm
        ) { }
        SettingsRowItem("Check for App Update", updateStatus, ZoneIds.SETTINGS_SYSTEM, "set_update", vm) {
            vm.dispatch(StreamIntent.CheckAppUpdate(openPopupIfUpToDate = true))
        }
        SettingsRowItem("Device Codec Diagnostics", deviceCodecSummary, ZoneIds.SETTINGS_SYSTEM, "set_diag", vm) { }
    }
}
