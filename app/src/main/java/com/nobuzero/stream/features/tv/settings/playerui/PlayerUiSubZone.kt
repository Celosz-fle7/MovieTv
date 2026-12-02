package com.nobuzero.stream.features.tv.settings.playerui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.AppSettings
import com.nobuzero.stream.domain.SubtitleBackground
import com.nobuzero.stream.domain.VideoFit
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.controllers.SettingsSelectorPopup

@Composable
fun PlayerUiSubZone(s: AppSettings, vm: StreamViewModel) {
    val ui = s.playerUi
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Double-Tap to Seek", if (ui.doubleTapSeek) "ON" else "OFF", ZoneIds.SETTINGS_PLAYBACK, "set_double_tap", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(playerUi = it.playerUi.copy(doubleTapSeek = !it.playerUi.doubleTapSeek)) })
        }
        SettingsRowItem("Tap to Play/Pause", if (ui.tapToPause) "ON" else "OFF", ZoneIds.SETTINGS_PLAYBACK, "set_tap_pause", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(playerUi = it.playerUi.copy(tapToPause = !it.playerUi.tapToPause)) })
        }
        SettingsRowItem("Brightness & Volume Gestures", if (ui.gestureBrightnessVolume) "ON" else "OFF", ZoneIds.SETTINGS_PLAYBACK, "set_gestures", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(playerUi = it.playerUi.copy(gestureBrightnessVolume = !it.playerUi.gestureBrightnessVolume)) })
        }
        SettingsRowItem("Gesture Sensitivity", "${(ui.gestureSensitivity * 100).toInt()}%", ZoneIds.SETTINGS_PLAYBACK, "set_gesture_sens", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Gesture Sensitivity",
                        triggerKey = "set_gesture_sens",
                        options = listOf("0.25" to "Low (25%)", "0.5" to "Medium (50%)", "0.75" to "High (75%)", "1.0" to "Max (100%)"),
                        selectedKey = ui.gestureSensitivity.toString(),
                        onSelected = { k ->
                            k.toFloatOrNull()?.let { v ->
                                vm.dispatch(StreamIntent.UpdateSettings { it.copy(playerUi = it.playerUi.copy(gestureSensitivity = v)) })
                            }
                        }
                    )
                )
            )
        }
        SettingsRowItem("Auto-Hide Controls", "${ui.autoHideControlsSeconds}s", ZoneIds.SETTINGS_PLAYBACK, "set_autohide", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Auto-Hide Controls",
                        triggerKey = "set_autohide",
                        options = listOf("2" to "2 seconds", "3" to "3 seconds", "4" to "4 seconds", "6" to "6 seconds", "8" to "8 seconds"),
                        selectedKey = ui.autoHideControlsSeconds.toString(),
                        onSelected = { k ->
                            k.toIntOrNull()?.let { v ->
                                vm.dispatch(StreamIntent.UpdateSettings { it.copy(playerUi = it.playerUi.copy(autoHideControlsSeconds = v)) })
                            }
                        }
                    )
                )
            )
        }
        SettingsRowItem("Show Remaining Time", if (ui.showRemainingTime) "ON" else "OFF", ZoneIds.SETTINGS_PLAYBACK, "set_remaining", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(playerUi = it.playerUi.copy(showRemainingTime = !it.playerUi.showRemainingTime)) })
        }
        SettingsRowItem("Resume on Relaunch", if (ui.resumeOnRelaunch) "ON" else "OFF", ZoneIds.SETTINGS_PLAYBACK, "set_resume", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(playerUi = it.playerUi.copy(resumeOnRelaunch = !it.playerUi.resumeOnRelaunch)) })
        }
        SettingsRowItem("Video Fit Mode", ui.videoFit.label, ZoneIds.SETTINGS_PLAYBACK, "set_video_fit", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Video Fit Mode",
                        triggerKey = "set_video_fit",
                        options = VideoFit.entries.map { it.name to it.label },
                        selectedKey = ui.videoFit.name,
                        onSelected = { k ->
                            val chosen = VideoFit.entries.firstOrNull { it.name == k } ?: VideoFit.FIT
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(playerUi = it.playerUi.copy(videoFit = chosen)) })
                        }
                    )
                )
            )
        }
        SettingsRowItem("Subtitle Background", ui.subtitleBackground.label, ZoneIds.SETTINGS_PLAYBACK, "set_sub_bg", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Subtitle Background",
                        triggerKey = "set_sub_bg",
                        options = SubtitleBackground.entries.map { it.name to it.label },
                        selectedKey = ui.subtitleBackground.name,
                        onSelected = { k ->
                            val chosen = SubtitleBackground.entries.firstOrNull { it.name == k } ?: SubtitleBackground.DIM
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(playerUi = it.playerUi.copy(subtitleBackground = chosen)) })
                        }
                    )
                )
            )
        }
    }
}
