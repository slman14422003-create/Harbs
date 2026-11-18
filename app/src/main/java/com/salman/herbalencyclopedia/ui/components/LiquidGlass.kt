package com.salman.herbalencyclopedia.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed

@Composable
fun LiquidGlassSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    glowColor: Color = tint,
    borderAlpha: Float = 0.22f,

    sheen: Boolean = false,

    compact: Boolean = false,

    blurBubbles: Boolean = true,

    backdrop: GlassBackdropState? = null,

    backdropTintAlphaTop: Float = 0.46f,
    backdropTintAlphaBottom: Float = 0.30f,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val highQuality = LocalPerformanceMode.current.isHighQuality
    val showBlurBubbles = highQuality && blurBubbles
    val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()

    val glassLevel = LocalGlassLevel.current
    val useBackdrop = backdrop != null && highQuality && glassLevel > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val levelTop = (backdropTintAlphaTop * GlassLevels.tintFactor(glassLevel)).coerceIn(0.04f, 0.98f)
    val levelBottom = (backdropTintAlphaBottom * GlassLevels.tintFactor(glassLevel)).coerceIn(0.04f, 0.98f)

    val edgeColor = if (darkTheme) Color.White else Color.Black

    val edgeAlphaScale = if (darkTheme) 1f else 0.68f

    val primaryBubbleAlpha = if (darkTheme) 0.65f else 0.14f
    val secondaryBubbleAlpha = if (darkTheme) 0.55f else 0.20f
    val bubbleBlurRadius = if (compact) 22f else 46f
    val primaryBubbleSize = if (compact) 30.dp else 64.dp
    val secondaryBubbleSize = if (compact) 26.dp else 58.dp
    val primaryBubbleOffset = if (compact) (-7).dp to (-8).dp else (-16).dp to (-18).dp
    val secondaryBubbleOffset = if (compact) 8.dp to 7.dp else 18.dp to 16.dp

    Box(
        modifier = modifier
            .clip(shape)
            .let { if (useBackdrop) it.glassBackdropBlur(backdrop!!, blurRadius = GlassLevels.blurDp(glassLevel).dp, tint = tint, tintAlpha = 0f) else it }
    ) {
        if (showBlurBubbles && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {

            val blurEffect = remember(bubbleBlurRadius) {
                RenderEffect
                    .createBlurEffect(bubbleBlurRadius, bubbleBlurRadius, Shader.TileMode.CLAMP)
                    .asComposeRenderEffect()
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { renderEffect = blurEffect }
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset(primaryBubbleOffset.first, primaryBubbleOffset.second)
                        .size(primaryBubbleSize)
                        .background(Color.White.copy(alpha = primaryBubbleAlpha), CircleShape)
                )
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(secondaryBubbleOffset.first, secondaryBubbleOffset.second)
                        .size(secondaryBubbleSize)
                        .background(glowColor.copy(alpha = secondaryBubbleAlpha), CircleShape)
                )
            }
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (highQuality) {

                        Modifier.background(
                            Brush.verticalGradient(

                                if (useBackdrop) listOf(tint.copy(alpha = levelTop), tint.copy(alpha = levelBottom))
                                else if (darkTheme) listOf(tint.copy(alpha = 0.92f), tint.copy(alpha = 0.74f))
                                else listOf(tint.copy(alpha = 0.97f), tint.copy(alpha = 0.88f))
                            )
                        )
                    } else {
                        Modifier.background(tint.copy(alpha = if (darkTheme) 0.83f else 0.925f))
                    }
                )
        )

        if (sheen && rememberSmoothMotionAllowed()) {
            GlassSheen(modifier = Modifier.matchParentSize())
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .let {
                    if (highQuality) {
                        it.border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(
                                    edgeColor.copy(alpha = (borderAlpha + 0.14f) * edgeAlphaScale),
                                    edgeColor.copy(alpha = (borderAlpha * 0.35f) * edgeAlphaScale)
                                )
                            ),
                            shape = shape
                        )
                    } else {

                        it.border(
                            width = 1.dp,
                            color = edgeColor.copy(alpha = (borderAlpha + 0.07f) * edgeAlphaScale),
                            shape = shape
                        )
                    }
                }
        )

        content()
    }
}

@Composable
private fun GlassSheen(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "glassSheen")
    val progress by transition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "glassSheenProgress"
    )
    Canvas(modifier = modifier) {
        val bandWidth = size.width * 0.30f
        val x = progress * size.width
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent),
                start = Offset(x - bandWidth, 0f),
                end = Offset(x + bandWidth, size.height)
            )
        )
    }
}
