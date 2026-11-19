package com.salman.herbalencyclopedia.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

private fun tone(hue: Color, saturation: Float, value: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(hue.toArgb(), hsv)
    hsv[1] = saturation.coerceIn(0f, 1f)
    hsv[2] = value.coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun lightSchemeFor(hue: Color, sec: Color, ter: Color, neutral: Boolean, paper: Boolean = false): androidx.compose.material3.ColorScheme {

    fun t(hueColor: Color, saturation: Float, value: Float) =
        tone(hueColor, if (neutral) 0f else saturation, value)
    return lightColorScheme(
        primary = t(hue, 0.62f, 0.55f), onPrimary = Color.White,
        primaryContainer = t(hue, 0.30f, 0.94f),
        onPrimaryContainer = t(hue, 0.55f, 0.30f),
        secondary = t(sec, 0.35f, 0.50f), onSecondary = Color.White,
        secondaryContainer = t(sec, 0.20f, 0.94f),
        onSecondaryContainer = t(sec, 0.35f, 0.32f),
        tertiary = t(ter, 0.45f, 0.50f), onTertiary = Color.White,
        tertiaryContainer = t(ter, 0.25f, 0.94f),
        onTertiaryContainer = t(ter, 0.40f, 0.32f),

        background = t(hue, if (paper) 0.17f else 0.10f, if (paper) 0.96f else 0.97f),
        onBackground = t(hue, 0.20f, 0.16f),
        surface = t(hue, if (paper) 0.17f else 0.10f, if (paper) 0.96f else 0.97f),
        onSurface = t(hue, 0.20f, 0.16f),
        surfaceVariant = t(hue, 0.20f, 0.88f),

        onSurfaceVariant = t(hue, 0.20f, 0.28f),
        surfaceDim = t(hue, 0.18f, 0.80f),
        surfaceBright = t(hue, 0.10f, 0.98f),
        surfaceContainerLowest = t(hue, 0.08f, 0.99f),
        surfaceContainerLow = t(hue, 0.16f, 0.93f),
        surfaceContainer = t(hue, 0.22f, 0.87f),

        surfaceContainerHigh = t(hue, 0.34f, 0.79f),
        surfaceContainerHighest = t(hue, 0.40f, 0.72f),
        outline = t(hue, 0.18f, 0.44f),
        outlineVariant = t(hue, 0.18f, 0.72f),
        inverseSurface = t(hue, 0.15f, 0.20f),
        inverseOnSurface = t(hue, 0.06f, 0.97f),
        inversePrimary = t(hue, 0.45f, 0.80f),
        scrim = Color.Black
    )
}

private fun darkSchemeFor(hue: Color, sec: Color, ter: Color, neutral: Boolean): androidx.compose.material3.ColorScheme {

    fun t(hueColor: Color, saturation: Float, value: Float) =
        tone(hueColor, if (neutral) 0f else saturation, value)
    return darkColorScheme(
        primary = t(hue, 0.45f, 0.82f), onPrimary = t(hue, 0.55f, 0.16f),
        primaryContainer = t(hue, 0.45f, 0.32f),
        onPrimaryContainer = t(hue, 0.30f, 0.92f),
        secondary = t(sec, 0.28f, 0.78f), onSecondary = t(sec, 0.35f, 0.16f),
        secondaryContainer = t(sec, 0.28f, 0.30f),
        onSecondaryContainer = t(sec, 0.20f, 0.90f),
        tertiary = t(ter, 0.35f, 0.78f), onTertiary = t(ter, 0.40f, 0.16f),
        tertiaryContainer = t(ter, 0.32f, 0.30f),
        onTertiaryContainer = t(ter, 0.25f, 0.90f),

        background = t(hue, 0.34f, 0.13f),
        onBackground = t(hue, 0.08f, 0.94f),
        surface = t(hue, 0.34f, 0.13f),
        onSurface = t(hue, 0.08f, 0.94f),
        surfaceVariant = t(hue, 0.32f, 0.28f),

        onSurfaceVariant = t(hue, 0.10f, 0.88f),
        surfaceDim = t(hue, 0.34f, 0.13f),
        surfaceBright = t(hue, 0.24f, 0.42f),
        surfaceContainerLowest = t(hue, 0.36f, 0.09f),
        surfaceContainerLow = t(hue, 0.30f, 0.17f),
        surfaceContainer = t(hue, 0.30f, 0.24f),

        surfaceContainerHigh = t(hue, 0.36f, 0.31f),
        surfaceContainerHighest = t(hue, 0.40f, 0.37f),
        outline = t(hue, 0.20f, 0.70f),
        outlineVariant = t(hue, 0.24f, 0.34f),
        inverseSurface = t(hue, 0.08f, 0.94f),
        inverseOnSurface = t(hue, 0.16f, 0.18f),
        inversePrimary = t(hue, 0.60f, 0.45f),
        scrim = Color.Black
    )
}

@Composable
private fun ColorScheme.animated(): ColorScheme {
    val spec = AppMotion.smooth<Color>()
    return ColorScheme(
        primary = animateColorAsState(primary, spec, label = "primary").value,
        onPrimary = animateColorAsState(onPrimary, spec, label = "onPrimary").value,
        primaryContainer = animateColorAsState(primaryContainer, spec, label = "primaryContainer").value,
        onPrimaryContainer = animateColorAsState(onPrimaryContainer, spec, label = "onPrimaryContainer").value,
        inversePrimary = animateColorAsState(inversePrimary, spec, label = "inversePrimary").value,
        secondary = animateColorAsState(secondary, spec, label = "secondary").value,
        onSecondary = animateColorAsState(onSecondary, spec, label = "onSecondary").value,
        secondaryContainer = animateColorAsState(secondaryContainer, spec, label = "secondaryContainer").value,
        onSecondaryContainer = animateColorAsState(onSecondaryContainer, spec, label = "onSecondaryContainer").value,
        tertiary = animateColorAsState(tertiary, spec, label = "tertiary").value,
        onTertiary = animateColorAsState(onTertiary, spec, label = "onTertiary").value,
        tertiaryContainer = animateColorAsState(tertiaryContainer, spec, label = "tertiaryContainer").value,
        onTertiaryContainer = animateColorAsState(onTertiaryContainer, spec, label = "onTertiaryContainer").value,
        background = animateColorAsState(background, spec, label = "background").value,
        onBackground = animateColorAsState(onBackground, spec, label = "onBackground").value,
        surface = animateColorAsState(surface, spec, label = "surface").value,
        onSurface = animateColorAsState(onSurface, spec, label = "onSurface").value,
        surfaceVariant = animateColorAsState(surfaceVariant, spec, label = "surfaceVariant").value,
        onSurfaceVariant = animateColorAsState(onSurfaceVariant, spec, label = "onSurfaceVariant").value,
        surfaceTint = animateColorAsState(surfaceTint, spec, label = "surfaceTint").value,
        inverseSurface = animateColorAsState(inverseSurface, spec, label = "inverseSurface").value,
        inverseOnSurface = animateColorAsState(inverseOnSurface, spec, label = "inverseOnSurface").value,
        error = animateColorAsState(error, spec, label = "error").value,
        onError = animateColorAsState(onError, spec, label = "onError").value,
        errorContainer = animateColorAsState(errorContainer, spec, label = "errorContainer").value,
        onErrorContainer = animateColorAsState(onErrorContainer, spec, label = "onErrorContainer").value,
        outline = animateColorAsState(outline, spec, label = "outline").value,
        outlineVariant = animateColorAsState(outlineVariant, spec, label = "outlineVariant").value,
        scrim = animateColorAsState(scrim, spec, label = "scrim").value,
        surfaceBright = animateColorAsState(surfaceBright, spec, label = "surfaceBright").value,
        surfaceDim = animateColorAsState(surfaceDim, spec, label = "surfaceDim").value,
        surfaceContainer = animateColorAsState(surfaceContainer, spec, label = "surfaceContainer").value,
        surfaceContainerHigh = animateColorAsState(surfaceContainerHigh, spec, label = "surfaceContainerHigh").value,
        surfaceContainerHighest = animateColorAsState(surfaceContainerHighest, spec, label = "surfaceContainerHighest").value,
        surfaceContainerLow = animateColorAsState(surfaceContainerLow, spec, label = "surfaceContainerLow").value,
        surfaceContainerLowest = animateColorAsState(surfaceContainerLowest, spec, label = "surfaceContainerLowest").value
    )
}

@Composable
fun HerbalEncyclopediaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    palette: ThemePalette = ThemePalette.HERBAL,
    fontScale: Int = 0,
    amoled: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {

            val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (darkTheme) {
                darkSchemeFor(dynamic.primary, dynamic.secondary, dynamic.tertiary, neutral = false)
            } else {
                lightSchemeFor(dynamic.primary, dynamic.secondary, dynamic.tertiary, neutral = false)
            }
        }
        palette == ThemePalette.HERBAL && darkTheme -> HerbalDarkScheme
        palette == ThemePalette.HERBAL -> HerbalLightScheme
        darkTheme -> darkSchemeFor(palette.light40, palette.secondary40, palette.tertiary40, neutral = palette == ThemePalette.NONE)
        else -> lightSchemeFor(palette.light40, palette.secondary40, palette.tertiary40, neutral = palette == ThemePalette.NONE, paper = palette == ThemePalette.PAPER)
    }.animated()

    val colorScheme = if (amoled && darkTheme) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF08080C),
            surfaceContainer = Color(0xFF0E0E13),
            surfaceContainerHigh = Color(0xFF15151B),
            surfaceContainerHighest = Color(0xFF1C1C24)
        )
    } else baseScheme

    val designed = !(dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) && palette == ThemePalette.HERBAL
    val appColors = remember(colorScheme.background, colorScheme.primary, colorScheme.surfaceContainerHigh, designed, amoled) {
        appColorsFor(colorScheme, designed, amoled)
    }

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HerbalTypography.scaled(fontScale),
            shapes = Shapes(
                extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                large = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
            ),
            content = content
        )
    }
}
