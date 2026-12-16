package com.nobuzero.stream.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nobuzero.stream.features.common.NewTvGenreWindowOverlay
import com.nobuzero.stream.features.common.UpdatePopupDialog
import com.nobuzero.stream.features.mobile.detail.MobileDetailZone
import com.nobuzero.stream.features.mobile.home.MobileHomeZone
import com.nobuzero.stream.features.mobile.player.MobilePlayerZone
import com.nobuzero.stream.features.tv.detail.TvDetailZone
import com.nobuzero.stream.features.tv.player.TvPlayerZone
import com.nobuzero.stream.features.tv.shell.TvShellZone
import com.nobuzero.stream.player.PlayerController
import com.nobuzero.stream.ui.theme.NobuzeroTheme

@Composable
fun StreamingScreen(
    viewModel: StreamViewModel,
    isTv: Boolean,
    playerController: PlayerController,
    modifier: Modifier = Modifier
) {
    val shell by viewModel.shell.collectAsStateWithLifecycle()
    val detailSlice by viewModel.detailController.slice.collectAsStateWithLifecycle()
    val genreWindowSlice by viewModel.catalogController.genreWindow.collectAsStateWithLifecycle()
    val playerSlice by viewModel.playerControllerZone.slice.collectAsStateWithLifecycle()
    val playerState by playerController.runtimeState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val settingsSlice by viewModel.settingsController.slice.collectAsStateWithLifecycle()

    LaunchedEffect(
        settingsSlice.settings.defaultSubtitleLanguage,
        settingsSlice.settings.defaultAudioLanguage
    ) {
        playerController.updatePreferredLanguages(
            subtitleLang = settingsSlice.settings.defaultSubtitleLanguage,
            audioLang = settingsSlice.settings.defaultAudioLanguage
        )
    }

    LaunchedEffect(Unit) {
        viewModel.checkAppUpdate(openPopupIfUpToDate = false)
    }

    LaunchedEffect(playerSlice.streamSource, playerSlice.resumePositionMs) {
        playerSlice.streamSource?.let {
            playerController.play(it)
            if (playerSlice.resumePositionMs > 0L) {
                playerController.player.seekTo(playerSlice.resumePositionMs)
            }
        }
    }

    LaunchedEffect(playerSlice.visible) {
        if (!playerSlice.visible) {
            val (pos, dur) = playerController.pauseAndSnapshotPosition()
            viewModel.recordWatchProgress(pos, dur)
            playerController.stopPlayback()
        }
    }

    BackHandler(enabled = viewModel.hasActiveBackTarget()) {
        viewModel.dispatchBack()
    }

    Box(modifier.fillMaxSize().background(NobuzeroTheme.tokens.background)) {
        if (isTv) TvShellZone(viewModel, Modifier.fillMaxSize())
        else MobileHomeZone(viewModel, Modifier.fillMaxSize())

        if (genreWindowSlice.visible) {
            NewTvGenreWindowOverlay(slice = genreWindowSlice, isTv = isTv, vm = viewModel)
        }

        if (detailSlice.selected != null) {
            if (isTv) TvDetailZone(viewModel) { viewModel.dispatch(StreamIntent.CloseDetail) }
            else MobileDetailZone(viewModel) { viewModel.dispatch(StreamIntent.CloseDetail) }
        }

        if (playerSlice.visible) {
            if (isTv) TvPlayerZone(playerState, playerController, viewModel)
            else MobilePlayerZone(playerState, playerController, viewModel)
        }

        if (shell.error != null) {
            AlertDialog(
                onDismissRequest = { viewModel.dispatch(StreamIntent.ErrorDismissed) },
                confirmButton = { TextButton(onClick = { viewModel.dispatch(StreamIntent.ErrorDismissed) }) { Text("OK") } },
                title = { Text("Application message") },
                text = { Text(shell.error.orEmpty()) }
            )
        }

        if (updateState.popupVisible) {
            UpdatePopupDialog(state = updateState, vm = viewModel)
        }
    }
}
