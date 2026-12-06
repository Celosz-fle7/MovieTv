package com.nobuzero.stream.features.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.BuildConfig
import com.nobuzero.stream.presentation.AppUpdateUiState
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

/**
 * Automatic & manual GitHub Releases OTA Update popup dialog (touch + TV D-Pad friendly).
 */
@Composable
fun UpdatePopupDialog(
    state: AppUpdateUiState,
    vm: StreamViewModel
) {
    if (!state.popupVisible) return
    val tokens = NobuzeroTheme.tokens
    val context = LocalContext.current
    val release = state.availableRelease

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(enabled = !state.downloading) { vm.dispatch(StreamIntent.DismissAppUpdatePopup) }
            .padding(24.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(tokens.surfaceElevated)
                .border(1.dp, tokens.border, RoundedCornerShape(18.dp))
                .clickable(enabled = false) { }
                .padding(20.dp)
        ) {
            Text(
                text = when {
                    release != null -> "Update Tersedia · v${release.versionName}"
                    state.checking -> "Memeriksa Pembaruan..."
                    state.errorMessage != null -> "Gagal Cek Update"
                    else -> "Pembaruan Aplikasi"
                },
                color = tokens.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Versi terpasang: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                color = tokens.textMuted,
                fontSize = 12.sp
            )

            state.statusMessage?.let { msg ->
                Text(msg, color = tokens.textSecondary, fontSize = 13.sp)
            }

            state.errorMessage?.let { err ->
                Text(err, color = tokens.danger, fontSize = 12.sp)
            }

            if (release != null && release.releaseNotes.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tokens.surface)
                        .border(0.75.dp, tokens.border.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = release.releaseNotes.take(600),
                        color = tokens.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            if (state.downloading) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { (state.downloadProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                        color = tokens.primary,
                        trackColor = tokens.surface
                    )
                    Text(
                        text = "Mengunduh APK... ${state.downloadProgress}%",
                        color = tokens.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (state.checking) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                    color = tokens.primary,
                    trackColor = tokens.surface
                )
            }

            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!state.downloading) {
                    PopupActionButton(
                        label = if (release != null) "Nanti" else "Tutup",
                        primary = false,
                        onClick = { vm.dispatch(StreamIntent.DismissAppUpdatePopup) }
                    )
                    Spacer(Modifier.width(10.dp))
                }
                if (release != null && !state.downloading) {
                    PopupActionButton(
                        label = "Update Sekarang",
                        primary = true,
                        onClick = { vm.startUpdateDownload(context) }
                    )
                } else if (!state.checking && !state.downloading) {
                    PopupActionButton(
                        label = "Cek Ulang",
                        primary = true,
                        onClick = { vm.dispatch(StreamIntent.CheckAppUpdate(openPopupIfUpToDate = true)) }
                    )
                }
            }
        }
    }
}

/**
 * Dedicated Update menu panel used in Mobile Settings and TV Settings.
 */
@Composable
fun AppUpdateMenuPanel(vm: StreamViewModel) {
    val state by vm.updateState.collectAsStateWithLifecycle()
    val tokens = NobuzeroTheme.tokens
    val context = LocalContext.current
    val release = state.availableRelease

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surfaceElevated)
            .border(0.75.dp, tokens.border.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        Text("Update Aplikasi Otomatis", color = tokens.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(
            "Versi saat ini: NOBUZERO STREAM v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
            color = tokens.textSecondary,
            fontSize = 13.sp
        )
        Text(
            text = when {
                release != null -> "Tersedia versi baru v${release.versionName}. Klik tombol di bawah untuk mengunduh & memasang otomatis."
                state.statusMessage != null -> state.statusMessage.orEmpty()
                else -> "Cek rilis terbaru dari GitHub Releases (Celosz-fle7/MovieTv) dan pasang otomatis."
            },
            color = if (release != null) tokens.primary else tokens.textMuted,
            fontSize = 12.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PopupActionButton(
                label = if (state.checking) "Memeriksa..." else "Cek Update",
                primary = release == null,
                onClick = { vm.dispatch(StreamIntent.CheckAppUpdate(openPopupIfUpToDate = true)) }
            )
            if (release != null) {
                PopupActionButton(
                    label = if (state.downloading) "Mengunduh ${state.downloadProgress}%" else "Update ke v${release.versionName}",
                    primary = true,
                    onClick = { vm.startUpdateDownload(context) }
                )
            }
        }
    }
}

@Composable
private fun PopupActionButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    val tokens = NobuzeroTheme.tokens
    var focused by remember { mutableStateOf(false) }
    Text(
        text = label,
        color = if (primary) tokens.onPrimary else if (focused) tokens.textPrimary else tokens.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    primary -> tokens.primary
                    focused -> tokens.surfaceFocus
                    else -> tokens.surface
                }
            )
            .border(1.dp, if (focused) tokens.borderFocus else tokens.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 16.dp, vertical = 9.dp)
    )
}
