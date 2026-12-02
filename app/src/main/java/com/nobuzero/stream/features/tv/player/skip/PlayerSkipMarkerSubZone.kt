package com.nobuzero.stream.features.tv.player.skip

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nobuzero.stream.core.zone.ZoneIds
import com.nobuzero.stream.domain.IntroMarker
import com.nobuzero.stream.presentation.StreamIntent
import com.nobuzero.stream.presentation.StreamViewModel
import com.nobuzero.stream.ui.theme.NobuzeroTheme

/**
 * Isolated Skip Intro / Recap micro-zone (ZoneIds.PLAYER_SKIP_MARKER).
 * Automatically activates when the contracted API populates StreamSource.introMarker.
 */
@Composable
fun PlayerSkipMarkerSubZone(
    marker: IntroMarker?,
    positionMs: Long,
    alreadySkipped: Boolean,
    autoSkipEnabled: Boolean,
    vm: StreamViewModel,
    onSkipTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (marker == null || alreadySkipped) return
    val inWindow = positionMs in marker.startMs..marker.endMs
    if (!inWindow) return

    LaunchedEffect(marker, autoSkipEnabled, inWindow) {
        if (autoSkipEnabled && inWindow) {
            onSkipTo(marker.endMs)
            vm.dispatch(StreamIntent.MarkIntroSkipped)
        }
    }

    val tokens = NobuzeroTheme.tokens
    var focused by remember { mutableStateOf(false) }

    Text(
        text = "${marker.label} ›",
        color = if (focused) tokens.onPrimary else tokens.textPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) vm.dispatch(StreamIntent.OnZoneItemFocused(ZoneIds.PLAYER_SKIP_MARKER, "skip_intro"))
            }
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) tokens.primary else tokens.surfaceElevated.copy(alpha = 0.92f))
            .border(1.5.dp, if (focused) tokens.borderFocus else tokens.primary, RoundedCornerShape(10.dp))
            .clickable {
                onSkipTo(marker.endMs)
                vm.dispatch(StreamIntent.MarkIntroSkipped)
            }
            .focusable()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}
