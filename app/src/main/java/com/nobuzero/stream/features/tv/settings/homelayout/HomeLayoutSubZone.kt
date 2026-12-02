package com.nobuzero.stream.features.tv.settings.homelayout

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.AppSettings
import com.nobuzero.stream.domain.HeroStyle
import com.nobuzero.stream.domain.HomeDensity
import com.nobuzero.stream.domain.NavBarStyle
import com.nobuzero.stream.domain.RailStyle
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.presentation.controllers.SettingsSelectorPopup

@Composable
fun HomeLayoutSubZone(s: AppSettings, vm: StreamViewModel) {
    val theme = s.theme
    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem("Navigation Bar Style", theme.navBarStyle.label, ZoneIds.SETTINGS_APPEARANCE, "set_nav_style", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Navigation Bar Style",
                        triggerKey = "set_nav_style",
                        options = NavBarStyle.entries.map { it.name to it.label },
                        selectedKey = theme.navBarStyle.name,
                        onSelected = { k ->
                            val chosen = NavBarStyle.entries.firstOrNull { it.name == k } ?: NavBarStyle.PILL
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(navBarStyle = chosen)) })
                        }
                    )
                )
            )
        }
        SettingsRowItem("Show Navigation Labels", if (theme.navLabelsVisible) "ON" else "OFF", ZoneIds.SETTINGS_APPEARANCE, "set_nav_labels", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(navLabelsVisible = !it.theme.navLabelsVisible)) })
        }
        SettingsRowItem("Banner / Hero Style", theme.heroStyle.label, ZoneIds.SETTINGS_APPEARANCE, "set_hero_style", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Banner / Hero Style",
                        triggerKey = "set_hero_style",
                        options = HeroStyle.entries.map { it.name to it.label },
                        selectedKey = theme.heroStyle.name,
                        onSelected = { k ->
                            val chosen = HeroStyle.entries.firstOrNull { it.name == k } ?: HeroStyle.BACKDROP
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(heroStyle = chosen)) })
                        }
                    )
                )
            )
        }
        SettingsRowItem("Card Rail Style", theme.railStyle.label, ZoneIds.SETTINGS_APPEARANCE, "set_rail_style", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Card Rail Style",
                        triggerKey = "set_rail_style",
                        options = RailStyle.entries.map { it.name to it.label },
                        selectedKey = theme.railStyle.name,
                        onSelected = { k ->
                            val chosen = RailStyle.entries.firstOrNull { it.name == k } ?: RailStyle.POSTER
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(railStyle = chosen)) })
                        }
                    )
                )
            )
        }
        SettingsRowItem("Home Density", theme.homeDensity.label, ZoneIds.SETTINGS_APPEARANCE, "set_density", vm) {
            vm.dispatch(
                StreamIntent.OpenSettingsSelector(
                    SettingsSelectorPopup(
                        title = "Home Density",
                        triggerKey = "set_density",
                        options = HomeDensity.entries.map { it.name to it.label },
                        selectedKey = theme.homeDensity.name,
                        onSelected = { k ->
                            val chosen = HomeDensity.entries.firstOrNull { it.name == k } ?: HomeDensity.COMFORTABLE
                            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(homeDensity = chosen)) })
                        }
                    )
                )
            )
        }
        SettingsRowItem("Show Trending Rail", if (theme.showTrending) "ON" else "OFF", ZoneIds.SETTINGS_APPEARANCE, "set_show_trending", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(showTrending = !it.theme.showTrending)) })
        }
        SettingsRowItem("Show Continue Watching", if (theme.showContinueWatching) "ON" else "OFF", ZoneIds.SETTINGS_APPEARANCE, "set_show_cw", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(showContinueWatching = !it.theme.showContinueWatching)) })
        }
        SettingsRowItem("Show Popular Rail", if (theme.showPopular) "ON" else "OFF", ZoneIds.SETTINGS_APPEARANCE, "set_show_popular", vm) {
            vm.dispatch(StreamIntent.UpdateSettings { it.copy(theme = it.theme.copy(showPopular = !it.theme.showPopular)) })
        }
    }
}
