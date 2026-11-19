package com.salman.herbalencyclopedia.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode
import kotlin.math.sqrt

/** مستطيل هيكلي بلمعان خفيف؛ ثابت بلا حركة في الوضع الاقتصادي. */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp)) {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    val phase = if (LocalPerformanceMode.current.isHighQuality) {
        val t = rememberInfiniteTransition(label = "shimmer")
        val v by t.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
            label = "shimmerPhase"
        )
        v
    } else -1f
    Box(
        modifier
            .clip(shape)
            .drawBehind {
                if (phase < 0f) {
                    drawRect(base)
                } else {
                    val w = size.width
                    val start = (phase * 3f - 1f) * w
                    drawRect(Brush.horizontalGradient(listOf(base, highlight, base), startX = start, endX = start + w))
                }
            }
    )
}

@Composable
fun HerbListSkeleton(modifier: Modifier = Modifier, count: Int = 6) {
    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(count) {
            Row(
                Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                ShimmerBox(Modifier.padding(12.dp).size(76.dp), RoundedCornerShape(20.dp))
                Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShimmerBox(Modifier.fillMaxWidth(0.5f).height(16.dp), RoundedCornerShape(8.dp))
                    ShimmerBox(Modifier.fillMaxWidth(0.9f).height(12.dp), RoundedCornerShape(6.dp))
                    ShimmerBox(Modifier.fillMaxWidth(0.7f).height(12.dp), RoundedCornerShape(6.dp))
                }
            }
        }
    }
}

@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ShimmerBox(Modifier.fillMaxWidth().height(220.dp), RoundedCornerShape(24.dp))
        ShimmerBox(Modifier.fillMaxWidth(0.4f).height(18.dp), RoundedCornerShape(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) { ShimmerBox(Modifier.weight(1f).height(140.dp), RoundedCornerShape(24.dp)) }
        }
    }
}

private fun DrawScope.leaf(base: Offset, tip: Offset, bulge: Float, color: Color) {
    val mid = Offset((base.x + tip.x) / 2f, (base.y + tip.y) / 2f)
    val nx = -(tip.y - base.y)
    val ny = tip.x - base.x
    val len = sqrt(nx * nx + ny * ny).coerceAtLeast(1f)
    val ux = nx / len * bulge
    val uy = ny / len * bulge
    val p = Path().apply {
        moveTo(base.x, base.y)
        quadraticTo(mid.x + ux, mid.y + uy, tip.x, tip.y)
        quadraticTo(mid.x - ux, mid.y - uy, base.x, base.y)
        close()
    }
    drawPath(p, color)
}

/** رسم نبتة بسيطة (ساق وأوراق) للحالات الفارغة. */
@Composable
fun PlantIllustration(modifier: Modifier = Modifier, size: Dp = 120.dp, color: Color = MaterialTheme.colorScheme.primary) {
    val soft = color.copy(alpha = 0.45f)
    val accent = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val bottom = Offset(w * 0.5f, h * 0.92f)
        drawCircle(color.copy(alpha = 0.10f), radius = w * 0.46f, center = Offset(w * 0.5f, h * 0.55f))
        drawLine(color, bottom, Offset(w * 0.5f, h * 0.22f), strokeWidth = w * 0.025f, cap = StrokeCap.Round)
        leaf(Offset(w * 0.5f, h * 0.70f), Offset(w * 0.24f, h * 0.50f), w * 0.10f, soft)
        leaf(Offset(w * 0.5f, h * 0.60f), Offset(w * 0.78f, h * 0.40f), w * 0.10f, color)
        leaf(Offset(w * 0.5f, h * 0.45f), Offset(w * 0.28f, h * 0.28f), w * 0.09f, color)
        leaf(Offset(w * 0.5f, h * 0.35f), Offset(w * 0.70f, h * 0.20f), w * 0.08f, accent)
        leaf(Offset(w * 0.5f, h * 0.22f), Offset(w * 0.5f, h * 0.06f), w * 0.06f, color)
        drawLine(color.copy(alpha = 0.4f), Offset(w * 0.30f, h * 0.92f), Offset(w * 0.70f, h * 0.92f), strokeWidth = w * 0.02f, cap = StrokeCap.Round)
    }
}
