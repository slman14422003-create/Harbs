package com.salman.herbalencyclopedia.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

@Immutable
data class AppColors(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val cardLow: Color,
    val cardHigh: Color,
    val cardBorder: Color,
    val accent: Color,
    val accentSoft: Color,
    val simoStart: Color,
    val simoEnd: Color,
    val simoGlow: Color,
    val scrim: Color,
    val danger: Color,
    val dangerContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val success: Color,
    val isDark: Boolean
) {
    val simoBrush: Brush get() = Brush.linearGradient(listOf(simoStart, simoEnd))
    val backgroundBrush: Brush get() = Brush.verticalGradient(listOf(backgroundTop, backgroundBottom))
}

object Spacing {
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
}

object Radius {
    val sm = 12.dp
    val md = 20.dp
    val lg = 28.dp
}

val HerbalEmerald = Color(0xFF34D399)
val HerbalEmeraldSoft = Color(0xFF4ADE9A)
val SimoViolet = Color(0xFF7C6CFF)
val SimoBlue = Color(0xFF3B82F6)

val HerbalDarkScheme: ColorScheme = darkColorScheme(
    primary = HerbalEmerald,
    onPrimary = Color(0xFF04261A),
    primaryContainer = Color(0xFF12382C),
    onPrimaryContainer = Color(0xFFBFF5DC),
    secondary = HerbalEmeraldSoft,
    onSecondary = Color(0xFF04261A),
    secondaryContainer = Color(0xFF1E2842),
    onSecondaryContainer = Color(0xFFD7E2FF),
    tertiary = Color(0xFFE5C07B),
    onTertiary = Color(0xFF2B1D00),
    tertiaryContainer = Color(0xFF3A2D12),
    onTertiaryContainer = Color(0xFFFFE7B3),
    background = Color(0xFF0B1020),
    onBackground = Color(0xFFE8ECF6),
    surface = Color(0xFF0B1020),
    onSurface = Color(0xFFE8ECF6),
    surfaceVariant = Color(0xFF1E2842),
    onSurfaceVariant = Color(0xFFA9B4CC),
    surfaceTint = HerbalEmerald,
    inverseSurface = Color(0xFFE8ECF6),
    inverseOnSurface = Color(0xFF141B2E),
    inversePrimary = Color(0xFF0E7A55),
    error = Color(0xFFF2A0A0),
    onError = Color(0xFF3A0B0B),
    errorContainer = Color(0xFF4A1F24),
    onErrorContainer = Color(0xFFFFD9D9),
    outline = Color(0xFF7C88A3),
    outlineVariant = Color(0x14FFFFFF),
    scrim = Color.Black,
    surfaceBright = Color(0xFF263253),
    surfaceDim = Color(0xFF0B1020),
    surfaceContainerLowest = Color(0xFF0B1020),
    surfaceContainerLow = Color(0xFF131A2C),
    surfaceContainer = Color(0xFF171F33),
    surfaceContainerHigh = Color(0xFF1E2842),
    surfaceContainerHighest = Color(0xFF26324F)
)

val HerbalLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF4F6B2A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDE8C4),
    onPrimaryContainer = Color(0xFF1F2E0A),
    secondary = Color(0xFF6B7F45),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6ECD2),
    onSecondaryContainer = Color(0xFF212C0E),
    tertiary = Color(0xFFA9742A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF3DFB8),
    onTertiaryContainer = Color(0xFF3A2500),
    background = Color(0xFFF6F4EC),
    onBackground = Color(0xFF22261A),
    surface = Color(0xFFF6F4EC),
    onSurface = Color(0xFF22261A),
    surfaceVariant = Color(0xFFE7E4D3),
    onSurfaceVariant = Color(0xFF5A5E49),
    surfaceTint = Color(0xFF4F6B2A),
    inverseSurface = Color(0xFF2E3224),
    inverseOnSurface = Color(0xFFF6F4EC),
    inversePrimary = Color(0xFFB6D07F),
    error = Color(0xFFB3403A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFADBD6),
    onErrorContainer = Color(0xFF410E0B),
    outline = Color(0xFF8A8D75),
    outlineVariant = Color(0x1F3B4A1E),
    scrim = Color.Black,
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE4E1D2),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF9F2),
    surfaceContainer = Color(0xFFF1EEE1),
    surfaceContainerHigh = Color(0xFFEAE6D6),
    surfaceContainerHighest = Color(0xFFE2DECB)
)

fun appColorsFor(scheme: ColorScheme, designed: Boolean, amoled: Boolean = false): AppColors {
    val base = appColorsBase(scheme, designed)
    return if (amoled && base.isDark) {
        base.copy(
            backgroundTop = Color.Black,
            backgroundBottom = Color(0xFF05050A),
            cardLow = Color(0xFF0E0E13),
            cardHigh = Color(0xFF15151B)
        )
    } else base
}

private fun appColorsBase(scheme: ColorScheme, designed: Boolean): AppColors {
    val dark = scheme.background.luminance() < 0.5f
    return if (designed && dark) {
        AppColors(
            backgroundTop = Color(0xFF0B1020),
            backgroundBottom = Color(0xFF141B2E),
            cardLow = Color(0xFF171F33),
            cardHigh = Color(0xFF1E2842),
            cardBorder = Color.White.copy(alpha = 0.08f),
            accent = HerbalEmerald,
            accentSoft = HerbalEmeraldSoft,
            simoStart = SimoBlue,
            simoEnd = SimoViolet,
            simoGlow = SimoViolet.copy(alpha = 0.45f),
            scrim = Color(0xE6070B16),
            danger = Color(0xFFE08A8A),
            dangerContainer = Color(0xFF3A1D22),
            warning = Color(0xFFE5B567),
            warningContainer = Color(0xFF3A2D14),
            success = HerbalEmeraldSoft,
            isDark = true
        )
    } else if (designed) {
        AppColors(
            backgroundTop = Color(0xFFF6F4EC),
            backgroundBottom = Color(0xFFEFEBDB),
            cardLow = Color(0xFFFBF9F2),
            cardHigh = Color(0xFFF1EEE1),
            cardBorder = Color(0xFF3B4A1E).copy(alpha = 0.12f),
            accent = Color(0xFF4F6B2A),
            accentSoft = Color(0xFF6B8A3A),
            simoStart = Color(0xFF3B6FE0),
            simoEnd = Color(0xFF7459E8),
            simoGlow = Color(0xFF7459E8).copy(alpha = 0.30f),
            scrim = Color(0xE61A2210),
            danger = Color(0xFFB3403A),
            dangerContainer = Color(0xFFFADBD6),
            warning = Color(0xFF9A6410),
            warningContainer = Color(0xFFF7E6C4),
            success = Color(0xFF3E7A3A),
            isDark = false
        )
    } else {
        AppColors(
            backgroundTop = scheme.background,
            backgroundBottom = scheme.surfaceContainerLow,
            cardLow = scheme.surfaceContainer,
            cardHigh = scheme.surfaceContainerHigh,
            cardBorder = scheme.outlineVariant.copy(alpha = 0.5f),
            accent = scheme.primary,
            accentSoft = scheme.secondary,
            simoStart = SimoBlue,
            simoEnd = SimoViolet,
            simoGlow = SimoViolet.copy(alpha = if (dark) 0.45f else 0.30f),
            scrim = Color(0xE60F1A0B),
            danger = scheme.error,
            dangerContainer = scheme.errorContainer,
            warning = scheme.tertiary,
            warningContainer = scheme.tertiaryContainer,
            success = scheme.primary,
            isDark = dark
        )
    }
}

val LocalAppColors = staticCompositionLocalOf {
    appColorsFor(HerbalDarkScheme, designed = true)
}

val OnImage = Color.White
val OnImageMuted = Color(0xCCFFFFFF)
val ImageChipBackground = Color(0x8C05080F)

val TelegramBlue = Color(0xFF2AABEE)
val TelegramBlueDeep = Color(0xFF1B7FC4)
