package com.salman.herbalencyclopedia.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import com.salman.herbalencyclopedia.ui.theme.AppMotion
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode

@Composable
fun AmbientBackground(modifier: Modifier = Modifier) {
    val highQuality = LocalPerformanceMode.current.isHighQuality
    val smoothMotionAllowed = rememberSmoothMotionAllowed()
    val scheme = MaterialTheme.colorScheme
    val primary = scheme.primary
    val tertiary = scheme.tertiary

    val glowAlpha = if (smoothMotionAllowed) {
        val transition = rememberInfiniteTransition(label = "ambientGlow")
        val animated by transition.animateFloat(
            initialValue = 0.20f,
            targetValue = 0.32f,
            animationSpec = infiniteRepeatable(tween(4200, easing = AppMotion.Smooth), RepeatMode.Reverse),
            label = "ambientGlowAlpha"
        )
        animated
    } else 0.16f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.backgroundBrush)
    ) {

        BlurredBlob(
            color = primary,
            alpha = glowAlpha,
            size = 260.dp,
            highQuality = highQuality,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 90.dp, y = (-90).dp)
        )

        BlurredBlob(
            color = tertiary,
            alpha = glowAlpha * 0.85f,
            size = 300.dp,
            highQuality = highQuality,
            modifier = Modifier.align(Alignment.BottomStart).offset(x = (-80).dp, y = (-30).dp)
        )

        BlurredBlob(
            color = primary,
            alpha = glowAlpha * 0.9f,
            size = 220.dp,
            highQuality = highQuality,
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 40.dp, y = (-10).dp)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, scheme.background.copy(alpha = 0.55f))
                    )
                )
        )

        Icon(
            imageVector = Icons.Filled.Spa,
            contentDescription = null,
            tint = scheme.onBackground.copy(alpha = 0.03f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 34.dp, y = 40.dp)
                .size(190.dp)
                .rotate(154f)
        )
    }
}

@Composable
private fun BlurredBlob(
    color: Color,
    alpha: Float,
    size: Dp,
    highQuality: Boolean,
    modifier: Modifier = Modifier
) {

    val peak = if (highQuality) alpha else alpha * 0.5f
    Box(
        modifier = modifier
            .size(size)
            .background(
                Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to color.copy(alpha = peak),
                        0.45f to color.copy(alpha = peak * 0.55f),
                        1.0f to Color.Transparent
                    )
                ),
                CircleShape
            )
    )
}
