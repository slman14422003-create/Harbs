package com.salman.herbalencyclopedia.ui.screens.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salman.herbalencyclopedia.ui.SyncProgress
import com.salman.herbalencyclopedia.ui.theme.AppMotion
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed
import com.salman.herbalencyclopedia.ui.util.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val SPLASH_MIN_STAGE2_MS = 900L
private const val SPLASH_MAX_EXTRA_WAIT_MS = 3500L
private const val SPLASH_AUTO_RETRY_MS = 6000L
private const val SPLASH_FIRST_RUN_MAX_WAIT_MS = 120_000L
private const val SPLASH_FIRST_RUN_STALL_MS = 25_000L
private const val SPLASH_COMPLETE_HOLD_MS = 500L
private const val SPLASH_FIRST_RUN_MIN_SHOW_MS = 9000L

@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    isDataReady: Boolean = true,
    hasData: Boolean = true,
    syncProgress: SyncProgress = SyncProgress(),
    onRetry: () -> Unit = {},
    onImportFile: ((String, (Boolean, String?) -> Unit) -> Unit)? = null
) {
    var stage by remember { mutableStateOf(0) }
    var waitingForData by remember { mutableStateOf(false) }
    val smoothMotionAllowed = rememberSmoothMotionAllowed()
    val dataReadyState = rememberUpdatedState(isDataReady && (hasData || !syncProgress.firstRun) && !syncProgress.failed)
    val progressState = rememberUpdatedState(syncProgress)
    val retryState = rememberUpdatedState(onRetry)

    LaunchedEffect(Unit) {
        val startedAt = System.currentTimeMillis()
        var sawFirstRun = false
        stage = 1
        delay(250)
        stage = 2
        kotlinx.coroutines.withTimeoutOrNull(SPLASH_MIN_STAGE2_MS) {
            androidx.compose.runtime.snapshotFlow { dataReadyState.value }.first { it }
        }
        if (!dataReadyState.value) {
            waitingForData = true
        }
        val deadline = System.currentTimeMillis() + SPLASH_MAX_EXTRA_WAIT_MS
        val firstRunDeadline = System.currentTimeMillis() + SPLASH_FIRST_RUN_MAX_WAIT_MS
        var failedSince = 0L
        var lastFraction = -1f
        var lastProgressAt = System.currentTimeMillis()
        while (!dataReadyState.value) {
            val progress = progressState.value
            if (progress.firstRun) sawFirstRun = true
            val nowMs = System.currentTimeMillis()
            if (progress.fraction != lastFraction) {
                lastFraction = progress.fraction
                lastProgressAt = nowMs
            }
            if (progress.firstRun && nowMs - lastProgressAt >= SPLASH_FIRST_RUN_STALL_MS) break
            if (!progress.firstRun && System.currentTimeMillis() >= deadline) break
            if (progress.firstRun && System.currentTimeMillis() >= firstRunDeadline) break
            if (progress.failed) {
                if (failedSince == 0L) failedSince = System.currentTimeMillis()
                if (System.currentTimeMillis() - failedSince >= SPLASH_AUTO_RETRY_MS) {
                    failedSince = 0L
                    retryState.value()
                }
            } else {
                failedSince = 0L
            }
            delay(100)
        }
        if (progressState.value.firstRun || sawFirstRun) {
            delay(SPLASH_COMPLETE_HOLD_MS)
            if (!dataReadyState.value) {
                val remaining = SPLASH_FIRST_RUN_MIN_SHOW_MS - (System.currentTimeMillis() - startedAt)
                if (remaining > 0L) delay(remaining)
            }
        }
        onFinished()
    }

    val scheme = MaterialTheme.colorScheme
    val top = lerp(scheme.primary, Color.Black, 0.28f)
    val bottom = lerp(scheme.primary, Color.Black, 0.72f)
    val glowColor = scheme.inversePrimary

    val glow = if (smoothMotionAllowed) {
        val transition = rememberInfiniteTransition(label = "splashGlow")
        val animated by transition.animateFloat(
            initialValue = 0.22f,
            targetValue = 0.36f,
            animationSpec = infiniteRepeatable(tween(2600, easing = AppMotion.Smooth), RepeatMode.Reverse),
            label = "splashGlowAlpha"
        )
        animated
    } else 0.28f

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .drawBehind {
                val center = Offset(size.width * 0.5f, size.height * 0.34f)
                val radius = size.maxDimension * 0.55f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(glowColor.copy(alpha = glow), Color.Transparent),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.04f),
                    radius = size.minDimension * 0.42f,
                    center = Offset(size.width * 0.95f, size.height * 0.05f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.035f),
                    radius = size.minDimension * 0.5f,
                    center = Offset(size.width * 0.02f, size.height * 0.97f)
                )
            }
    ) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val wide = screenWidth >= 720.dp || screenWidth > screenHeight
        val firstRun = syncProgress.firstRun
        val tall = screenHeight >= 760.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (firstRun) {
                FirstRunLayout(
                    stage = stage,
                    wide = wide,
                    screenWidth = screenWidth,
                    screenHeight = screenHeight,
                    smoothMotionAllowed = smoothMotionAllowed,
                    syncProgress = syncProgress,
                    onRetry = onRetry,
                    onImportFile = onImportFile
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    BrandBadge(stage = stage, size = if (tall) 132.dp else 108.dp)
                    Spacer(Modifier.height(if (tall) 32.dp else 22.dp))
                    BrandTitle(stage = stage, large = tall, showTagline = true)
                    Spacer(Modifier.height(if (tall) 44.dp else 30.dp))
                    AnimatedVisibility(
                        visible = stage >= 2,
                        enter = fadeIn(tween(600, delayMillis = 200, easing = AppMotion.Smooth))
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .width(112.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.18f)
                            )
                            if (waitingForData) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = tr("جاري تحميل البيانات..."),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = stage >= 2 && !firstRun,
                enter = fadeIn(tween(700, delayMillis = 250, easing = AppMotion.Smooth)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp)
            ) {
                Text(
                    text = "HERBAL ENCYCLOPEDIA",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 2.4.sp,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
private fun BrandBadge(stage: Int, size: Dp) {
    val scale by animateFloatAsState(
        targetValue = if (stage >= 1) 1f else 0.7f,
        animationSpec = tween(700, easing = AppMotion.Smooth),
        label = "badgeScale"
    )
    val scheme = MaterialTheme.colorScheme
    AnimatedVisibility(
        visible = stage >= 1,
        enter = fadeIn(tween(550, easing = AppMotion.Smooth)) + scaleIn(tween(700, easing = AppMotion.Smooth), initialScale = 0.7f)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size * 1.5f)) {
            Box(
                modifier = Modifier
                    .size(size * 1.5f * scale)
                    .background(Color.White.copy(alpha = 0.07f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(size * 1.22f * scale)
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color.White, lerp(Color.White, scheme.inversePrimary, 0.35f)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Spa,
                    contentDescription = null,
                    modifier = Modifier.size(size * 0.5f),
                    tint = scheme.primary
                )
            }
        }
    }
}

@Composable
private fun BrandTitle(stage: Int, large: Boolean, showTagline: Boolean) {
    AnimatedVisibility(
        visible = stage >= 2,
        enter = fadeIn(tween(600, easing = AppMotion.Smooth)) + slideInVertically(tween(600, easing = AppMotion.Smooth)) { it / 3 }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = tr("موسوعة الأعشاب"),
                style = if (large) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            if (showTagline) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = tr("دليلك الطبيعي للمعرفة بالأعشاب"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
            }
        }
    }
}

@Composable
private fun FirstRunLayout(
    stage: Int,
    wide: Boolean,
    screenWidth: Dp,
    screenHeight: Dp,
    smoothMotionAllowed: Boolean,
    syncProgress: SyncProgress,
    onRetry: () -> Unit,
    onImportFile: ((String, (Boolean, String?) -> Unit) -> Unit)?
) {
    val illustrationHeight = (screenHeight * if (wide) 0.34f else 0.22f).coerceIn(118.dp, 240.dp)
    val badgeSize = if (screenHeight < 640.dp) 64.dp else 84.dp

    if (wide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(40.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                BrandBadge(stage = stage, size = 96.dp)
                Spacer(Modifier.height(20.dp))
                BrandTitle(stage = stage, large = true, showTagline = true)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                FirstRunContent(
                    stage = stage,
                    smoothMotionAllowed = smoothMotionAllowed,
                    illustrationHeight = illustrationHeight,
                    syncProgress = syncProgress,
                    onRetry = onRetry,
                    onImportFile = onImportFile
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = screenHeight)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            BrandBadge(stage = stage, size = badgeSize)
            Spacer(Modifier.height(10.dp))
            BrandTitle(stage = stage, large = false, showTagline = screenHeight >= 700.dp)
            Spacer(Modifier.height(18.dp))
            FirstRunContent(
                stage = stage,
                smoothMotionAllowed = smoothMotionAllowed,
                illustrationHeight = illustrationHeight,
                syncProgress = syncProgress,
                onRetry = onRetry,
                onImportFile = onImportFile,
                modifier = Modifier.widthIn(max = screenWidth)
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun FirstRunContent(
    stage: Int,
    smoothMotionAllowed: Boolean,
    illustrationHeight: Dp,
    syncProgress: SyncProgress,
    onRetry: () -> Unit,
    onImportFile: ((String, (Boolean, String?) -> Unit) -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.widthIn(max = 460.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = stage >= 2,
            enter = fadeIn(tween(600, delayMillis = 150, easing = AppMotion.Smooth)) +
                slideInVertically(tween(600, delayMillis = 150, easing = AppMotion.Smooth)) { it / 5 }
        ) {
            SetupShowcase(
                smoothMotionAllowed = smoothMotionAllowed,
                illustrationHeight = illustrationHeight
            )
        }
        Spacer(Modifier.height(18.dp))
        AnimatedVisibility(
            visible = stage >= 2,
            enter = fadeIn(tween(600, delayMillis = 250, easing = AppMotion.Smooth))
        ) {
            FirstRunProgress(
                progress = syncProgress,
                smoothMotionAllowed = smoothMotionAllowed,
                onRetry = onRetry,
                onImportFile = onImportFile
            )
        }
    }
}

@Composable
private fun FirstRunProgress(
    progress: SyncProgress,
    smoothMotionAllowed: Boolean,
    onRetry: () -> Unit,
    onImportFile: ((String, (Boolean, String?) -> Unit) -> Unit)? = null
) {
    val animated by animateFloatAsState(
        targetValue = progress.fraction.coerceIn(0f, 1f),
        animationSpec = if (smoothMotionAllowed) tween(650, easing = AppMotion.Smooth) else tween(0),
        label = "syncFraction"
    )
    val status = when {
        progress.failed -> tr("تعذّر تحميل البيانات")
        animated < 0.15f -> tr("جاري الاتصال بالخادم...")
        animated < 0.8f -> tr("جاري تحميل الأعشاب والتصنيفات...")
        animated < 0.98f -> tr("جاري حفظ البيانات...")
        else -> tr("اكتمل التحميل")
    }
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.09f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = tr("نجهّز الموسوعة لأول مرة"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = tr("يحدث هذا مرة واحدة فقط"),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = status,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${(animated * 100).toInt()}%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animated)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.White.copy(alpha = if (progress.failed) 0.4f else 0.75f), Color.White.copy(alpha = if (progress.failed) 0.45f else 1f))
                        )
                    )
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StepDot(label = tr("الاتصال"), done = animated >= 0.15f)
            StepDot(label = tr("التحميل"), done = animated >= 0.8f)
            StepDot(label = tr("الحفظ"), done = animated >= 0.98f)
        }
        if (progress.failed) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = tr("تحقق من الإنترنت، وسنعيد المحاولة تلقائيًا"),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onRetry,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) {
                Text(tr("إعادة المحاولة"))
            }
            if (onImportFile != null) {
                Spacer(Modifier.height(8.dp))
                com.salman.herbalencyclopedia.ui.components.ManualCatalogImport(
                    onImport = onImportFile,
                    contentColor = Color.White
                )
            }
        }
    }
}

@Composable
private fun StepDot(label: String, done: Boolean) {
    val alpha by animateFloatAsState(
        targetValue = if (done) 1f else 0.45f,
        animationSpec = tween(350),
        label = "stepAlpha"
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (done) 0.95f else 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            if (done) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = alpha)
        )
    }
}
