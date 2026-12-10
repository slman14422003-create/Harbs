package com.salman.herbalencyclopedia.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import com.salman.herbalencyclopedia.ui.theme.LocalAppColors
import com.salman.herbalencyclopedia.ui.theme.OnImage
import kotlinx.coroutines.launch

@Composable
fun ImagePreviewDialog(imageUrl: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window
            window?.setDimAmount(0f)
            window?.setLayout(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val colors = LocalAppColors.current
        val scope = rememberCoroutineScope()
        var visible by remember { mutableStateOf(false) }
        var dismissing by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { visible = true }

        val entrance by animateFloatAsState(
            targetValue = if (visible && !dismissing) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "imageViewerEntrance",
            finishedListener = { if (it == 0f && dismissing) onDismiss() }
        )

        fun animateDismiss() {
            if (!dismissing) {
                dismissing = true
                visible = false
            }
        }

        var scale by remember { mutableFloatStateOf(1f) }
        var offsetX by remember { mutableFloatStateOf(0f) }
        var offsetY by remember { mutableFloatStateOf(0f) }
        var dragY by remember { mutableFloatStateOf(0f) }
        var box by remember { mutableStateOf(IntSize.Zero) }
        var imageState by remember { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
        val zoomAnim = remember { Animatable(1f) }

        fun clampOffsets() {
            val maxX = box.width * (scale - 1f) / 2f
            val maxY = box.height * (scale - 1f) / 2f
            offsetX = offsetX.coerceIn(-maxX, maxX)
            offsetY = offsetY.coerceIn(-maxY, maxY)
        }

        val dragFraction = (dragY / 600f).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.95f * entrance * (1f - dragFraction * 0.7f)))
                .onSizeChanged { box = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                        } while (event.changes.any { it.pressed })
                        if (scale <= 1.01f) {
                            if (dragY > 160f) {
                                animateDismiss()
                            } else if (dragY != 0f) {
                                val from = dragY
                                scope.launch { animate(from, 0f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f)) { v, _ -> dragY = v } }
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val center = Offset(box.width / 2f, box.height / 2f)
                        val newScale = (scale * zoom).coerceIn(1f, 6f)
                        if (newScale > 1.01f || zoom != 1f) {
                            val c = centroid - center
                            val ratio = newScale / scale
                            offsetX = c.x - (c.x - offsetX) * ratio + pan.x
                            offsetY = c.y - (c.y - offsetY) * ratio + pan.y
                            scale = newScale
                            if (scale <= 1.01f) {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            }
                            clampOffsets()
                            dragY = 0f
                        } else {
                            dragY = (dragY + pan.y).coerceAtLeast(0f)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { if (scale <= 1.01f) animateDismiss() },
                        onDoubleTap = { tap ->
                            if (scale > 1.01f) {
                                val fromScale = scale
                                val fromX = offsetX
                                val fromY = offsetY
                                scope.launch {
                                    animate(0f, 1f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 400f)) { t, _ ->
                                        scale = fromScale + (1f - fromScale) * t
                                        offsetX = fromX * (1f - t)
                                        offsetY = fromY * (1f - t)
                                    }
                                }
                            } else {
                                val target = 2.6f
                                val center = Offset(box.width / 2f, box.height / 2f)
                                val toX = (center.x - tap.x) * (target - 1f)
                                val toY = (center.y - tap.y) * (target - 1f)
                                scope.launch {
                                    animate(0f, 1f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 400f)) { t, _ ->
                                        scale = 1f + (target - 1f) * t
                                        offsetX = toX * t
                                        offsetY = toY * t
                                        clampOffsets()
                                    }
                                }
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = androidx.compose.ui.res.stringResource(com.salman.herbalencyclopedia.R.string.a11y_zoomable_image),
                contentScale = ContentScale.Fit,
                onState = { imageState = it },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val intro = 0.92f + 0.08f * entrance
                        scaleX = scale * intro * (1f - dragFraction * 0.15f)
                        scaleY = scale * intro * (1f - dragFraction * 0.15f)
                        translationX = offsetX
                        translationY = offsetY + dragY
                        alpha = entrance
                    }
            )
            if (imageState is AsyncImagePainter.State.Loading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = colors.accent
                )
            }
            IconButton(
                onClick = { animateDismiss() },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(16.dp)
                    .size(44.dp)
                    .graphicsLayer { alpha = entrance * (1f - dragFraction) }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(BorderStroke(1.dp, OnImage.copy(alpha = 0.25f)), CircleShape)
            ) {
                Icon(Icons.Filled.Close, contentDescription = "إغلاق المعاينة", tint = OnImage)
            }
        }
    }
}
