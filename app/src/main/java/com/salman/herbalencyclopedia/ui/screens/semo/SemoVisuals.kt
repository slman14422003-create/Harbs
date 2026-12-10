package com.salman.herbalencyclopedia.ui.screens.semo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateDraw
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.ui.theme.AppMotion
import com.salman.herbalencyclopedia.ui.theme.rememberPressScale
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

private fun fract(x: Float): Float = x - floor(x)

@Composable
internal fun SemoBackdrop(thinking: Boolean, modifier: Modifier = Modifier) {
    val smooth = rememberSmoothMotionAllowed()
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val secondary = MaterialTheme.colorScheme.secondary
    val energy by animateFloatAsState(
        targetValue = if (thinking) 1f else 0.55f,
        animationSpec = tween(900),
        label = "backdropEnergy"
    )

    // Phase is a plain state read only inside the draw block, so a tick redraws the canvas
    // without recomposing anything. It ticks at a low fixed rate (25 fps idle, 15 fps while the
    // model is thinking) instead of every vsync, and stops when the window is not focused.
    var phase by remember { mutableStateOf(0.15f) }
    LaunchedEffect(smooth, windowFocused, thinking) {
        if (!smooth || !windowFocused) return@LaunchedEffect
        val periodNs = 24_000_000_000L
        val stepMs = if (thinking) 66L else 40L
        val origin = System.nanoTime() - (phase * periodNs).toLong()
        while (true) {
            delay(stepMs)
            phase = ((System.nanoTime() - origin) % periodNs).toFloat() / periodNs
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val twoPi = (2.0 * PI).toFloat()
                val dotShift = 14.dp.toPx()
                val density = this.density

                // Gradient brushes are built once per size/theme; motion is a cheap translate.
                val r1 = w * 0.8f
                val r2 = w * 0.85f
                val r3 = w * 0.75f
                val c1 = Offset(w * 0.2f, h * 0.18f)
                val c2 = Offset(w * 0.85f, h * 0.55f)
                val c3 = Offset(w * 0.3f, h * 0.98f)
                val b1 = Brush.radialGradient(listOf(primary, Color.Transparent), c1, r1)
                val b2 = Brush.radialGradient(listOf(tertiary, Color.Transparent), c2, r2)
                val b3 = Brush.radialGradient(listOf(secondary, Color.Transparent), c3, r3)

                onDrawBehind {
                    val t = phase
                    val e = energy
                    val ang = t * twoPi

                    translate(w * 0.12f * sin(ang), h * 0.06f * cos(ang)) {
                        drawCircle(b1, radius = r1, center = c1, alpha = (0.2f * e + 0.07f).coerceIn(0f, 1f))
                    }
                    translate(w * 0.1f * cos(ang), h * 0.1f * sin(ang)) {
                        drawCircle(b2, radius = r2, center = c2, alpha = (0.16f * e + 0.05f).coerceIn(0f, 1f))
                    }
                    translate(w * 0.15f * sin(ang + 2f), 0f) {
                        drawCircle(b3, radius = r3, center = c3, alpha = (0.14f * e + 0.04f).coerceIn(0f, 1f))
                    }

                    if (smooth) {
                        repeat(9) { i ->
                            val seed = fract(i * 0.618034f)
                            val k = 1 + (i % 3)
                            val life = fract(t * k + seed)
                            val x = w * fract(seed * 7.3f + 0.05f) + sin(ang * k + i) * dotShift
                            val y = h * (1f - life)
                            val fade = sin(PI.toFloat() * life)
                            drawCircle(
                                color = primary.copy(alpha = (0.10f + 0.22f * e) * fade),
                                radius = (1.5f + (i % 4)) * density,
                                center = Offset(x, y)
                            )
                        }
                    }
                }
            }
    )
}

@Composable
internal fun SemoOrb(
    diameter: Dp,
    modifier: Modifier = Modifier,
    thinking: Boolean = false,
    animated: Boolean = true
) {
    val smooth = rememberSmoothMotionAllowed() && animated
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val intensity by animateFloatAsState(
        targetValue = if (thinking) 1f else 0f,
        animationSpec = tween(500),
        label = "orbIntensity"
    )
    val transition = if (smooth) rememberInfiniteTransition(label = "orb") else null
    val spin = transition?.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing)),
        label = "orbSpin"
    )
    val ripple = transition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "orbRipple"
    )
    val breath = transition?.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(2200, easing = AppMotion.Smooth), RepeatMode.Reverse),
        label = "orbBreath"
    )

    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val rr = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.22f + 0.2f * intensity), Color.Transparent),
                    center = c,
                    radius = rr
                ),
                radius = rr,
                center = c
            )
            val rippleValue = ripple?.value
            if (rippleValue != null && intensity > 0.01f) {
                repeat(2) { i ->
                    val p = fract(rippleValue + i * 0.5f)
                    drawCircle(
                        color = primary.copy(alpha = (1f - p) * 0.4f * intensity),
                        radius = rr * (0.55f + 0.45f * p),
                        center = c,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
            val core = rr * 0.6f * (breath?.value ?: 1f)
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(primary, tertiary),
                    start = Offset(c.x - core, c.y - core),
                    end = Offset(c.x + core, c.y + core)
                ),
                radius = core,
                center = c
            )
            val ringRadius = core * 1.14f
            rotateDraw(spin?.value ?: 0f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(Color.Transparent, primary, Color.Transparent), center = c),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(c.x - ringRadius, c.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    alpha = 0.35f + 0.55f * intensity,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
        Icon(
            Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = onPrimary,
            modifier = Modifier.size(diameter * 0.34f)
        )
    }
}

@Composable
internal fun ShimmerText(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    val smooth = rememberSmoothMotionAllowed()
    val base = MaterialTheme.colorScheme.onSurfaceVariant
    val highlight = MaterialTheme.colorScheme.primary
    val shift = if (smooth) {
        val t = rememberInfiniteTransition(label = "shimmer")
        val v by t.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing)),
            label = "shimmerShift"
        )
        v
    } else 0.4f
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(shift * 1000f - 320f, 0f),
        end = Offset(shift * 1000f, 0f),
        tileMode = TileMode.Clamp
    )
    Text(text, modifier = modifier, style = style.copy(brush = brush))
}

@Composable
internal fun WaveDots(modifier: Modifier = Modifier) {
    val smooth = rememberSmoothMotionAllowed()
    val primary = MaterialTheme.colorScheme.primary
    val transition = if (smooth) rememberInfiniteTransition(label = "wave") else null
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val lift = if (transition != null) {
                val v by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        tween(640, easing = AppMotion.Smooth),
                        RepeatMode.Reverse,
                        initialStartOffset = StartOffset(i * 150)
                    ),
                    label = "waveDot$i"
                )
                v
            } else 0.5f
            Box(
                Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        translationY = -lift * 6.dp.toPx()
                        val s = 0.8f + 0.4f * lift
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.45f + 0.55f * lift))
            )
        }
    }
}

@Composable
internal fun Modifier.bubbleEntrance(key: Any, fromEnd: Boolean): Modifier {
    var entered by rememberSaveable(key) { mutableStateOf(false) }
    LaunchedEffect(key) { entered = true }
    val p by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(460, easing = AppMotion.Silky),
        label = "bubbleEnter"
    )
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val originX = if (fromEnd != rtl) 1f else 0f
    return this.graphicsLayer {
        alpha = p
        translationY = (1f - p) * 24.dp.toPx()
        val s = 0.9f + 0.1f * p
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin(originX, 1f)
    }
}

@Composable
internal fun rememberRevealedLength(key: Any, target: Int, enabled: Boolean): Int {
    var shown by rememberSaveable(key, enabled) { mutableStateOf(if (enabled) 0 else target) }
    LaunchedEffect(key, enabled, target) {
        if (!enabled) {
            shown = target
        } else {
            // Long answers re-layout the whole text on every step: fewer, larger steps keep the same
            // reveal duration with about a quarter of the layout passes.
            val step = maxOf(3, target / 40)
            while (shown < target) {
                delay(32)
                shown = min(target, shown + step)
            }
            if (shown > target) shown = target
        }
    }
    return shown
}

@Composable
internal fun RevealIn(delayMs: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var show by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        show = true
    }
    val p by animateFloatAsState(
        targetValue = if (show) 1f else 0f,
        animationSpec = tween(560, easing = AppMotion.Silky),
        label = "revealIn"
    )
    Box(
        modifier.graphicsLayer {
            alpha = p
            translationY = (1f - p) * 28.dp.toPx()
        }
    ) { content() }
}

@Composable
internal fun AppearOnce(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = state,
        modifier = modifier,
        enter = fadeIn(tween(320)) + scaleIn(animationSpec = AppMotion.bouncy<Float>(), initialScale = 0.85f) + expandVertically(),
        exit = ExitTransition.None
    ) { content() }
}

@Composable
internal fun SemoInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    canSend: Boolean,
    thinking: Boolean,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0.3f,
        animationSpec = tween(320),
        label = "inputBorder"
    )
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        border = BorderStroke(
            1.5.dp,
            Brush.linearGradient(listOf(primary.copy(alpha = borderAlpha), tertiary.copy(alpha = borderAlpha * 0.6f)))
        ),
        shadowElevation = 6.dp
    ) {
        Row(
            Modifier.padding(start = 6.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text(placeholder, maxLines = 1) },
                maxLines = 4,
                interactionSource = interaction,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    errorContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    errorIndicatorColor = Color.Transparent
                )
            )
            val sendSource = remember { MutableInteractionSource() }
            val press by rememberPressScale(sendSource, 0.86f)
            val ready by animateFloatAsState(
                targetValue = if (canSend) 1f else 0f,
                animationSpec = AppMotion.bouncy<Float>(),
                label = "sendReady"
            )
            val colorA by animateColorAsState(
                if (canSend) primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                animationSpec = tween(300),
                label = "sendColorA"
            )
            val colorB by animateColorAsState(
                if (canSend) tertiary else MaterialTheme.colorScheme.surfaceContainerHighest,
                animationSpec = tween(300),
                label = "sendColorB"
            )
            Box(
                Modifier
                    .size(46.dp)
                    .scale(press * (0.9f + 0.1f * ready))
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(colorA, colorB)))
                    .clickable(interactionSource = sendSource, indication = null, enabled = canSend, onClick = onSend),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = thinking,
                    transitionSpec = { (fadeIn(tween(200)) + scaleIn(initialScale = 0.6f)) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.6f)) },
                    label = "sendContent"
                ) { busy ->
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = primary
                        )
                    } else {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = androidx.compose.ui.res.stringResource(com.salman.herbalencyclopedia.R.string.a11y_send),
                            tint = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
