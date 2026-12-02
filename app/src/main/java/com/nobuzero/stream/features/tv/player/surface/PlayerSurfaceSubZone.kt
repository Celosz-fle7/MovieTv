package com.nobuzero.stream.features.tv.player.surface

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.nobuzero.stream.player.PlayerController

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun PlayerSurfaceSubZone(
    playerController: PlayerController,
    isBuffering: Boolean,
    onSurfaceTap: () -> Unit,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT
) {
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = playerController.player
                    useController = false
                    keepScreenOn = true
                    this.resizeMode = resizeMode
                }
            },
            update = {
                it.player = playerController.player
                it.keepScreenOn = true
                it.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize().clickable(onClick = onSurfaceTap)
        )
        if (isBuffering) {
            CircularProgressIndicator(
                color = Color(0xFFB8C7FF),
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}
