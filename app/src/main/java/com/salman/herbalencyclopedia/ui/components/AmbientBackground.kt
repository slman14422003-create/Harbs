package com.salman.herbalencyclopedia.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.ui.theme.AppMotion
import com.salman.herbalencyclopedia.ui.theme.LocalAppColors
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed

@Composable
fun AmbientBackground(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val highQuality = LocalPerformanceMode.current.isHighQuality
    val smooth = rememberSmoothMotionAllowed()
    val strength = if (highQuality) 1f else 0.55f
    val glow: State<Float>? = if (smooth) {
        rememberInfiniteTransition(label = "ambientGlow").animateFloat(
            initialValue = 0.16f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(tween(6000, easing = AppMotion.Smooth), RepeatMode.Reverse),
            label = "ambientGlowAlpha"
        )
    } else null
    val primary = colors.accent
    val secondary = if (colors.isDark) colors.simoEnd else colors.warning
    val leafTint = scheme.onBackground.copy(alpha = 0.03f)
    val lightMultiplier = if (colors.isDark) 1f else 0.7f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundBrush)
            .drawBehind {
                val a = (glow?.value ?: 0.18f) * strength * lightMultiplier
                val reach = size.maxDimension
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(primary.copy(alpha = a), Color.Transparent),
                        center = Offset(size.width * 0.92f, size.height * 0.02f),
                        radius = reach * 0.55f
                    ),
                    radius = reach * 0.55f,
                    center = Offset(size.width * 0.92f, size.height * 0.02f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(secondary.copy(alpha = a * 0.8f), Color.Transparent),
                        center = Offset(size.width * 0.05f, size.height * 0.95f),
                        radius = reach * 0.5f
                    ),
                    radius = reach * 0.5f,
                    center = Offset(size.width * 0.05f, size.height * 0.95f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(primary.copy(alpha = a * 0.6f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.88f),
                        radius = reach * 0.35f
                    ),
                    radius = reach * 0.35f,
                    center = Offset(size.width * 0.85f, size.height * 0.88f)
                )
            }
    ) {
        Icon(
            imageVector = Icons.Filled.Spa,
            contentDescription = null,
            tint = leafTint,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 34.dp, y = 40.dp)
                .size(190.dp)
                .rotate(154f)
        )
    }
}
