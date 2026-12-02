package com.nobuzero.stream.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nobuzero.stream.domain.CardShape
import com.nobuzero.stream.domain.HeroStyle
import com.nobuzero.stream.domain.HomeDensity
import com.nobuzero.stream.domain.PosterRatio
import com.nobuzero.stream.domain.ThemeConfig
import com.nobuzero.stream.domain.ThemePreset

@Immutable
data class AppTokens(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceFocus: Color,
    val border: Color,
    val borderFocus: Color,
    val primary: Color,
    val onPrimary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val danger: Color,
    val cardShape: RoundedCornerShape,
    val cardAspect: Float,
    val sectionSpacing: Dp,
    val horizontalPadding: Dp,
    val showCardMeta: Boolean,
    val showMaturityBadge: Boolean,
    val navLabelsVisible: Boolean,
    val heroStyle: HeroStyle
)

private data class ThemePalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val border: Color
)

private fun paletteFor(preset: ThemePreset): ThemePalette = when (preset) {
    ThemePreset.MIDNIGHT -> ThemePalette(
        background = Color(0xFF090B10),
        surface = Color(0xFF171C27),
        surfaceElevated = Color(0xFF1F2637),
        textPrimary = Color(0xFFF3F6FF),
        textSecondary = Color(0xFF9EACD0),
        textMuted = Color(0xFF6E7C9E),
        border = Color(0xFF26324A)
    )
    ThemePreset.AMOLED -> ThemePalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0B0B0D),
        surfaceElevated = Color(0xFF151518),
        textPrimary = Color(0xFFF5F5F7),
        textSecondary = Color(0xFFA0A0A6),
        textMuted = Color(0xFF6C6C74),
        border = Color(0xFF232327)
    )
    ThemePreset.OCEAN -> ThemePalette(
        background = Color(0xFF05101A),
        surface = Color(0xFF0C1B29),
        surfaceElevated = Color(0xFF132838),
        textPrimary = Color(0xFFF0F8FF),
        textSecondary = Color(0xFF9CC2DE),
        textMuted = Color(0xFF6B8BA3),
        border = Color(0xFF1E3A52)
    )
    ThemePreset.EMERALD -> ThemePalette(
        background = Color(0xFF07120E),
        surface = Color(0xFF0D1D17),
        surfaceElevated = Color(0xFF142C22),
        textPrimary = Color(0xFFEFFBF5),
        textSecondary = Color(0xFF9DD3BA),
        textMuted = Color(0xFF6E9C86),
        border = Color(0xFF1E4232)
    )
    ThemePreset.ROSE -> ThemePalette(
        background = Color(0xFF130A10),
        surface = Color(0xFF1E111A),
        surfaceElevated = Color(0xFF2C1824),
        textPrimary = Color(0xFFFFF2F7),
        textSecondary = Color(0xFFE3A9C4),
        textMuted = Color(0xFFA97B92),
        border = Color(0xFF46263A)
    )
    ThemePreset.SLATE -> ThemePalette(
        background = Color(0xFF0E1116),
        surface = Color(0xFF181D25),
        surfaceElevated = Color(0xFF222935),
        textPrimary = Color(0xFFF2F5FA),
        textSecondary = Color(0xFFAAB6C9),
        textMuted = Color(0xFF78859B),
        border = Color(0xFF2D3648)
    )
}

fun cardCornerRadius(shape: CardShape): Dp = when (shape) {
    CardShape.ROUND_8 -> 8.dp
    CardShape.ROUND_12 -> 12.dp
    CardShape.ROUND_16 -> 16.dp
    CardShape.PILL -> 22.dp
}

private fun posterAspect(ratio: PosterRatio): Float = when (ratio) {
    PosterRatio.PORTRAIT_2_3 -> 2f / 3f
    PosterRatio.POSTER_3_4 -> 3f / 4f
    PosterRatio.LANDSCAPE_16_9 -> 16f / 9f
}

fun buildAppTokens(theme: ThemeConfig): AppTokens {
    val palette = paletteFor(theme.preset)
    val accent = Color(theme.accentArgb)
    val background = if (theme.amoled) Color.Black else palette.background
    val surface = if (theme.amoled) Color(0xFF08080A) else palette.surface
    val elevated = if (theme.amoled) Color(0xFF101013) else palette.surfaceElevated
    return AppTokens(
        background = background,
        surface = surface,
        surfaceElevated = elevated,
        surfaceFocus = lerp(elevated, accent, 0.24f),
        border = palette.border,
        borderFocus = accent,
        primary = accent,
        onPrimary = Color(0xFF090B10),
        textPrimary = palette.textPrimary,
        textSecondary = palette.textSecondary,
        textMuted = palette.textMuted,
        danger = Color(0xFFFF8A8A),
        cardShape = RoundedCornerShape(cardCornerRadius(theme.cardShape)),
        cardAspect = posterAspect(theme.posterRatio),
        sectionSpacing = when (theme.homeDensity) {
            HomeDensity.COMPACT -> 12.dp
            HomeDensity.COMFORTABLE -> 18.dp
            HomeDensity.SPACIOUS -> 24.dp
        },
        horizontalPadding = when (theme.homeDensity) {
            HomeDensity.COMPACT -> 12.dp
            HomeDensity.COMFORTABLE -> 16.dp
            HomeDensity.SPACIOUS -> 20.dp
        },
        showCardMeta = theme.showCardMeta,
        showMaturityBadge = theme.showMaturityBadge,
        navLabelsVisible = theme.navLabelsVisible,
        heroStyle = theme.heroStyle
    )
}

fun defaultAppTokens(): AppTokens = buildAppTokens(ThemeConfig())
