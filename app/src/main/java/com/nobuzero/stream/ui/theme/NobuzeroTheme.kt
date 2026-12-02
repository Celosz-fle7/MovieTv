package com.nobuzero.stream.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.domain.ThemeConfig

val LocalAppTokens = staticCompositionLocalOf { defaultAppTokens() }

object NobuzeroTheme {
    val tokens: AppTokens
        @Composable get() = LocalAppTokens.current
}

@Composable
fun NobuzeroTheme(theme: ThemeConfig, content: @Composable () -> Unit) {
    val tokens = remember(theme) { buildAppTokens(theme) }
    val scheme = remember(tokens) {
        darkColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.onPrimary,
            background = tokens.background,
            onBackground = tokens.textPrimary,
            surface = tokens.surface,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.surfaceElevated,
            onSurfaceVariant = tokens.textSecondary,
            outline = tokens.border,
            error = tokens.danger
        )
    }
    val shapes = remember(tokens.cardShape) {
        Shapes(
            extraSmall = RoundedCornerShape(6.dp),
            small = RoundedCornerShape(8.dp),
            medium = tokens.cardShape,
            large = RoundedCornerShape(18.dp),
            extraLarge = RoundedCornerShape(24.dp)
        )
    }
    CompositionLocalProvider(LocalAppTokens provides tokens) {
        MaterialTheme(colorScheme = scheme, shapes = shapes, typography = Typography(), content = content)
    }
}
