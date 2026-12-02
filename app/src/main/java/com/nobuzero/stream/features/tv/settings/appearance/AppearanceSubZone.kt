package com.nobuzero.stream.features.tv.settings.appearance

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.AppSettings
import com.nobuzero.stream.domain.CardShape
import com.nobuzero.stream.domain.PosterRatio
import com.nobuzero.stream.domain.ThemePreset
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.controllers.SettingsSelectorPopup

private val accentOptions = listOf(
    0xFFB8C7FF to "Periwinkle",
    0xFF8AB4FF to "Sky",
    0xFF7FE3C0 to "Mint",
    0xFFFFB4C8 to "Blush",
    0xFFFFD37A to "Amber",
    0xFFC4A7FF to "Lilac"
)

@Composable
fun AppearanceSubZone(s: AppSettings, vm: StreamViewModel) {
    val theme = s.theme
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Theme Preset", theme.preset.label, ZoneIds.SETTINGS_APPEARANCE, "set_theme", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Theme Preset",
                        triggerKey = "set_theme",
                        options = ThemePreset.entries.map { it.name to it.label },
                        selectedKey = theme.preset.name,
                        onSelected = { k ->
                            val chosen = ThemePreset.entries.firstOrNull { it.name == k } ?: ThemePreset.MIDNIGHT
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(preset = chosen)) })
                        }
                    )
                )
            )
        }
        SettingsRowItem("Accent Color", accentLabel(theme.accentArgb), ZoneIds.SETTINGS_APPEARANCE, "set_accent", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Accent Color",
                        triggerKey = "set_accent",
                        options = accentOptions.map { (hex, name) -> hex.toString() to name },
                        selectedKey = theme.accentArgb.toString(),
                        onSelected = { k ->
                            k.toLongOrNull()?.let { hex ->
                                vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(accentArgb = hex)) })
                            }
                        }
                    )
                )
            )
        }
        SettingsRowItem("AMOLED True Black", if (theme.amoled) "ON" else "OFF", ZoneIds.SETTINGS_APPEARANCE, "set_amoled", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(amoled = !it.theme.amoled)) })
        }
        SettingsRowItem("Card Corner Shape", theme.cardShape.label, ZoneIds.SETTINGS_APPEARANCE, "set_card_shape", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Card Corner Shape",
                        triggerKey = "set_card_shape",
                        options = CardShape.entries.map { it.name to it.label },
                        selectedKey = theme.cardShape.name,
                        onSelected = { k ->
                            val chosen = CardShape.entries.firstOrNull { it.name == k } ?: CardShape.ROUND_12
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(cardShape = chosen)) })
                        }
                    )
                )
            )
        }
        SettingsRowItem("Poster Aspect Ratio", theme.posterRatio.label, ZoneIds.SETTINGS_APPEARANCE, "set_poster_ratio", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Poster Aspect Ratio",
                        triggerKey = "set_poster_ratio",
                        options = PosterRatio.entries.map { it.name to it.label },
                        selectedKey = theme.posterRatio.name,
                        onSelected = { k ->
                            val chosen = PosterRatio.entries.firstOrNull { it.name == k } ?: PosterRatio.PORTRAIT_2_3
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(posterRatio = chosen)) })
                        }
                    )
                )
            )
        }
        SettingsRowItem("Show Card Metadata", if (theme.showCardMeta) "ON" else "OFF", ZoneIds.SETTINGS_APPEARANCE, "set_card_meta", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(showCardMeta = !it.theme.showCardMeta)) })
        }
        SettingsRowItem("Show Maturity Badge", if (theme.showMaturityBadge) "ON" else "OFF", ZoneIds.SETTINGS_APPEARANCE, "set_badge", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(showMaturityBadge = !it.theme.showMaturityBadge)) })
        }
        SettingsRowItem("Application Language", s.appLanguage.uppercase(), ZoneIds.SETTINGS_APPEARANCE, "set_app_lang", vm) {
            val next = if (s.appLanguage == "id") "en" else "id"
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(appLanguage = next) })
        }
        SettingsRowItem("Hero Auto-Preview", if (s.heroAutoPreview) "ON" else "OFF (Low-RAM TV Safe)", ZoneIds.SETTINGS_APPEARANCE, "set_hero_prev", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(heroAutoPreview = !it.heroAutoPreview) })
        }
    }
}

private fun accentLabel(hex: Long): String =
    accentOptions.firstOrNull { it.first == hex }?.second ?: "Custom"
