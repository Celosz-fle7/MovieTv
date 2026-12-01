package com.nobuzero.stream.features.tv.settings.codec

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.AppSettings
import com.nobuzero.stream.domain.BufferProfile
import com.nobuzero.stream.domain.CodecPreference
import com.nobuzero.stream.domain.DecoderPreference
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.controllers.SettingsSelectorPopup

@Composable
fun CodecDecoderSubZone(s: AppSettings, vm: StreamViewModel) {
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Decoder Mode", s.decoderPreference.name, ZoneIds.SETTINGS_CODEC, "set_dec_mode", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Decoder Mode",
                        triggerKey = "set_dec_mode",
                        options = DecoderPreference.entries.map { it.name to it.name },
                        selectedKey = s.decoderPreference.name,
                        onSelected = { k -> vm.dispatch(StreamIntent.UpdateSettings { it.copy(decoderPreference = DecoderPreference.valueOf(k)) }) }
                    )
                )
            )
        }
        SettingsRowItem("Preferred Video Codec", s.codecPreference.name, ZoneIds.SETTINGS_CODEC, "set_codec", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Preferred Video Codec",
                        triggerKey = "set_codec",
                        options = CodecPreference.entries.map { it.name to it.name },
                        selectedKey = s.codecPreference.name,
                        onSelected = { k -> vm.dispatch(StreamIntent.UpdateSettings { it.copy(codecPreference = CodecPreference.valueOf(k)) }) }
                    )
                )
            )
        }
        SettingsRowItem("TV RAM Buffer Profile", s.bufferProfile.name, ZoneIds.SETTINGS_CODEC, "set_buf", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "TV RAM Buffer Profile",
                        triggerKey = "set_buf",
                        options = BufferProfile.entries.map { it.name to it.name },
                        selectedKey = s.bufferProfile.name,
                        onSelected = { k -> vm.dispatch(StreamIntent.UpdateSettings { it.copy(bufferProfile = BufferProfile.valueOf(k)) }) }
                    )
                )
            )
        }
    }
}
