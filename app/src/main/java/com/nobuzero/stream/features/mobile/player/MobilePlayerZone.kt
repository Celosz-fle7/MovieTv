package com.nobuzero.stream.features.mobile.player

import androidx.compose.runtime.Composable
import com.nobuzero.stream.features.tv.player.TvPlayerZone
import com.nobuzero.stream.player.PlayerController
import com.nobuzero.stream.player.PlayerRuntimeState
import com.nobuzero.stream.presentation.StreamViewModel

@Composable
fun MobilePlayerZone(
    playerState: PlayerRuntimeState,
    playerController: PlayerController,
    vm: StreamViewModel
) {
    TvPlayerZone(playerState = playerState, playerController = playerController, vm = vm)
}
