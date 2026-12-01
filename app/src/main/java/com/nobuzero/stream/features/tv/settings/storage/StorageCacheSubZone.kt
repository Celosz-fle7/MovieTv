package com.nobuzero.stream.features.tv.settings.storage

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun StorageCacheSubZone(vm: StreamViewModel) {
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Clear In-Memory Catalog Cache", "Flush all micro-zone caches", ZoneIds.SETTINGS_STORAGE, "set_clear_cache", vm) {
            vm.dispatch(StreamIntent.ClearAppCache)
        }
        SettingsRowItem("Reset All Settings to Default", "Restore factory config", ZoneIds.SETTINGS_STORAGE, "set_reset", vm) {
            vm.dispatch(StreamIntent.ResetSettings)
        }
    }
}
