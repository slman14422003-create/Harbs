package com.salman.herbalencyclopedia.ui.components

import androidx.compose.runtime.compositionLocalOf

val LocalGlassLevel = compositionLocalOf { GlassLevels.DEFAULT }

object GlassLevels {
    const val DEFAULT = 3
    const val MAX = 4

    fun blurDp(level: Int): Int = when (level.coerceIn(0, MAX)) {
        0 -> 0
        1 -> 14
        2 -> 22
        3 -> 30
        else -> 42
    }

    fun tintFactor(level: Int): Float = when (level.coerceIn(0, MAX)) {
        0 -> 1.25f
        1 -> 1.0f
        2 -> 0.82f
        3 -> 0.64f
        else -> 0.5f
    }

    fun surfaceAlpha(level: Int): Float = when (level.coerceIn(0, MAX)) {
        0 -> 0.99f
        1 -> 0.95f
        2 -> 0.88f
        3 -> 0.80f
        else -> 0.70f
    }

    fun barUnderlayAlpha(level: Int): Float = when (level.coerceIn(0, MAX)) {
        0 -> 0.97f
        1 -> 0.80f
        2 -> 0.64f
        3 -> 0.50f
        else -> 0.38f
    }
}
