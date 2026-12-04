package com.nobuzero.stream.features.tv.settings.system

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.BuildConfig
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.data.AppReleaseInfo
import com.nobuzero.stream.data.AppUpdateCheckResult
import com.nobuzero.stream.data.AppUpdateManager
import com.nobuzero.stream.features.tv.settings.playback.SettingsRowItem
import com.nobuzero.stream.presentation.StreamViewModel
import kotlinx.coroutines.launch

@Composable
fun SystemInfoSubZone(deviceCodecSummary: String, vm: StreamViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updateStatus by remember { mutableStateOf("Tap to check GitHub Releases") }
    var pendingRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsRowItem(
            "Application Version",
            "NOBUZERO STREAM ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            ZoneIds.SETTINGS_SYSTEM,
            "set_ver",
            vm
        ) { }
        SettingsRowItem("Check for App Update", updateStatus, ZoneIds.SETTINGS_SYSTEM, "set_update", vm) {
            if (busy) return@SettingsRowItem
            val release = pendingRelease
            if (release != null) {
                busy = true
                updateStatus = "Downloading v${release.versionName}..."
                scope.launch {
                    val res = AppUpdateManager.downloadAndInstall(context, release.apkUrl)
                    updateStatus = res.fold(
                        onSuccess = { "Installer opened (v${release.versionName})" },
                        onFailure = { "Install failed: ${it.message}" }
                    )
                    busy = false
                }
            } else {
                busy = true
                updateStatus = "Checking..."
                scope.launch {
                    when (val res = AppUpdateManager.checkLatestRelease()) {
                        is AppUpdateCheckResult.UpdateAvailable -> {
                            pendingRelease = res.release
                            updateStatus = "v${res.release.versionName} available — Tap to install"
                        }
                        is AppUpdateCheckResult.UpToDate -> {
                            updateStatus = "Up to date (v${res.currentVersion})"
                        }
                        is AppUpdateCheckResult.Error -> {
                            updateStatus = "Error: ${res.message}"
                        }
                    }
                    busy = false
                }
            }
        }
        SettingsRowItem("Device Codec Diagnostics", deviceCodecSummary, ZoneIds.SETTINGS_SYSTEM, "set_diag", vm) { }
    }
}
