package com.nobuzero.stream.features.mobile.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.features.common.AppUpdateMenuPanel
import com.nobuzero.stream.features.tv.settings.appearance.AppearanceSubZone
import com.nobuzero.stream.features.tv.settings.codec.CodecDecoderSubZone
import com.nobuzero.stream.features.tv.settings.homelayout.HomeLayoutSubZone
import com.nobuzero.stream.features.tv.settings.network.NetworkMirrorsSubZone
import com.nobuzero.stream.features.tv.settings.playback.PlaybackSubZone
import com.nobuzero.stream.features.tv.settings.playerui.PlayerUiSubZone
import com.nobuzero.stream.features.tv.settings.popup.SettingsSelectorPopupSubZone
import com.nobuzero.stream.features.tv.settings.storage.StorageCacheSubZone
import com.nobuzero.stream.features.tv.settings.subtitleaudio.SubtitleAudioSubZone
import com.nobuzero.stream.features.tv.settings.system.SystemInfoSubZone
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

private enum class MobileSettingsGroup(val label: String) {
    APPEARANCE("Theme"),
    HOME("Home Layout"),
    PLAYER("Player"),
    PLAYBACK("Playback"),
    CODEC("Codec"),
    SUBTITLE_AUDIO("Subtitle / Audio"),
    NETWORK("Network"),
    STORAGE("Storage"),
    UPDATE("Update"),
    SYSTEM("System")
}

@Composable
fun MobileSettingsZone(vm: StreamViewModel) {
    val settingsSlice by vm.settingsController.slice.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    var activeGroup by remember { mutableStateOf(MobileSettingsGroup.APPEARANCE) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Column {
                    Text("Settings", color = tokens.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Personalize theme, home layout, and the player.",
                        color = tokens.textSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MobileSettingsGroup.entries.forEach { group ->
                            val selected = group == activeGroup
                            Text(
                                group.label,
                                color = if (selected) tokens.onPrimary else tokens.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (selected) tokens.primary else tokens.surfaceElevated)
                                    .clickable { activeGroup = group }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (activeGroup) {
                        MobileSettingsGroup.APPEARANCE -> AppearanceSubZone(settingsSlice.settings, vm)
                        MobileSettingsGroup.HOME -> HomeLayoutSubZone(settingsSlice.settings, vm)
                        MobileSettingsGroup.PLAYER -> PlayerUiSubZone(settingsSlice.settings, vm)
                        MobileSettingsGroup.PLAYBACK -> PlaybackSubZone(settingsSlice.settings, vm)
                        MobileSettingsGroup.CODEC -> CodecDecoderSubZone(settingsSlice.settings, vm)
                        MobileSettingsGroup.SUBTITLE_AUDIO -> SubtitleAudioSubZone(settingsSlice.settings, vm)
                        MobileSettingsGroup.NETWORK -> NetworkMirrorsSubZone(settingsSlice.settings, vm)
                        MobileSettingsGroup.STORAGE -> StorageCacheSubZone(vm)
                        MobileSettingsGroup.UPDATE -> AppUpdateMenuPanel(vm)
                        MobileSettingsGroup.SYSTEM -> SystemInfoSubZone(settingsSlice.deviceCodecSummary, vm)
                    }
                }
            }
        }

        settingsSlice.activeSelectorPopup?.let { popup ->
            SettingsSelectorPopupSubZone(popup = popup, vm = vm)
        }
    }
}
