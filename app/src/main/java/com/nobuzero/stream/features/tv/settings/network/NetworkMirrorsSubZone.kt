package com.nobuzero.stream.features.tv.settings.network

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.AppSettings
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.controllers.SettingsSelectorPopup

import com.nobuzero.stream.data.newtv.NewTvCatalogSpec

@Composable
fun NetworkMirrorsSubZone(s: AppSettings, vm: StreamViewModel) {
    val providerOptions = NewTvCatalogSpec.providers.map { it.id to it.name }
    val activeLabel = providerOptions.firstOrNull { it.first == s.activeProviderId }?.second ?: "Netflix"
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Active Streaming Provider", activeLabel, ZoneIds.SETTINGS_NETWORK, "set_provider", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Active Streaming Provider",
                        triggerKey = "set_provider",
                        options = providerOptions,
                        selectedKey = s.activeProviderId,
                        onSelected = { chosen ->
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(activeProviderId = chosen) })
                            vm.dispatch(StreamIntent.SelectHomeOtt(chosen))
                        }
                    )
                )
            )
        }
        SettingsRowItem("Auto-Select Fastest Mirror", if (s.preferFastestMirror) "ON" else "OFF", ZoneIds.SETTINGS_NETWORK, "set_mirror", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(preferFastestMirror = !it.preferFastestMirror) })
        }
        SettingsRowItem("Circuit Breaker & Cache", "Active (Single-Flight + Stale Fallback)", ZoneIds.SETTINGS_NETWORK, "set_cb", vm) { }
    }
}
