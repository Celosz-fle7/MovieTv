package com.nobuzero.stream.features.tv.settings.subtitleaudio

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.AppSettings
import com.nobuzero.stream.domain.SubtitleSize
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.controllers.SettingsSelectorPopup

@Composable
fun SubtitleAudioSubZone(s: AppSettings, vm: StreamViewModel) {
    val langs = listOf("id" to "Indonesian (ID)", "en" to "English (EN)", "ms" to "Malay (MS)", "ja" to "Japanese (JA)", "ko" to "Korean (KO)")
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Default Subtitle Language", s.defaultSubtitleLanguage.uppercase(), ZoneIds.SETTINGS_SUBTITLE_AUDIO, "set_sub_lang", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Default Subtitle Language",
                        triggerKey = "set_sub_lang",
                        options = langs,
                        selectedKey = s.defaultSubtitleLanguage,
                        onSelected = { k -> vm.dispatch(StreamIntent.UpdateSettings { it.copy(defaultSubtitleLanguage = k) }) }
                    )
                )
            )
        }
        SettingsRowItem("Adopt System Captions", if (s.followSystemCaptions) "ON" else "OFF", ZoneIds.SETTINGS_SUBTITLE_AUDIO, "set_sys_cap", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(followSystemCaptions = !it.followSystemCaptions) })
        }
        SettingsRowItem("Subtitle Size", s.subtitleSize.name, ZoneIds.SETTINGS_SUBTITLE_AUDIO, "set_sub_size", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Subtitle Size",
                        triggerKey = "set_sub_size",
                        options = SubtitleSize.entries.map { it.name to it.name },
                        selectedKey = s.subtitleSize.name,
                        onSelected = { k -> vm.dispatch(StreamIntent.UpdateSettings { it.copy(subtitleSize = SubtitleSize.valueOf(k)) }) }
                    )
                )
            )
        }
        SettingsRowItem("Default Audio Language", s.defaultAudioLanguage.uppercase(), ZoneIds.SETTINGS_SUBTITLE_AUDIO, "set_aud_lang", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Default Audio Language",
                        triggerKey = "set_aud_lang",
                        options = langs,
                        selectedKey = s.defaultAudioLanguage,
                        onSelected = { k -> vm.dispatch(StreamIntent.UpdateSettings { it.copy(defaultAudioLanguage = k) }) }
                    )
                )
            )
        }
        SettingsRowItem("HDMI Audio Passthrough", if (s.audioPassthrough) "ON" else "OFF", ZoneIds.SETTINGS_SUBTITLE_AUDIO, "set_passthrough", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(audioPassthrough = !it.audioPassthrough) })
        }
    }
}
