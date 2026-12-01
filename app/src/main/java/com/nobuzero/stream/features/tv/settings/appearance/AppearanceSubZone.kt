package com.nobuzero.stream.features.tv.settings.appearance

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

@Composable
fun AppearanceSubZone(s: AppSettings, vm: StreamViewModel) {
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Application Language", s.appLanguage.uppercase(), ZoneIds.SETTINGS_APPEARANCE, "set_app_lang", vm) {
            val next = if (s.appLanguage == "id") "en" else "id"
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(appLanguage = next) })
        }
        SettingsRowItem("Hero Auto-Preview", if (s.heroAutoPreview) "ON" else "OFF (Low-RAM TV Safe)", ZoneIds.SETTINGS_APPEARANCE, "set_hero_prev", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(heroAutoPreview = !it.heroAutoPreview) })
        }
    }
}
