package com.salman.herbalencyclopedia.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.ui.theme.HerbNameStyle
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode
import com.salman.herbalencyclopedia.ui.theme.ScientificNameStyle
import com.salman.herbalencyclopedia.ui.theme.rememberPressScale

private val CardShape = RoundedCornerShape(24.dp)

/** زر القلب بحركة نبض ولمسة اهتزاز خفيفة. */
@Composable
private fun FavoriteButton(isFavorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, onImage: Boolean = false) {
    val haptic = LocalHapticFeedback.current
    val heartScale = remember { Animatable(1f) }
    LaunchedEffect(isFavorite) {
        if (isFavorite) {
            heartScale.snapTo(0.7f)
            heartScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium))
        } else heartScale.snapTo(1f)
    }
    GlassIconButton(
        onClick = {
            haptic.performHapticFeedback(if (isFavorite) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
            onToggle()
        },
        modifier = modifier,
        size = 40.dp
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = null,
            tint = if (isFavorite) MaterialTheme.colorScheme.error else if (onImage) Color.White else MaterialTheme.colorScheme.outline,
            modifier = Modifier.scale(heartScale.value)
        )
    }
}

/** بطاقة صف: صورة، اسم عريض بخط Amiri، اسم علمي مائل، وشارة التصنيف الملوّنة. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HerbCard(
    herb: Herb,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
    sharedImage: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale by rememberPressScale(interactionSource, pressedScale = 0.97f)
    val eco = !LocalPerformanceMode.current.isHighQuality

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .scale(pressScale)
            .fillMaxWidth()
            .then(if (eco) Modifier else Modifier.shadow(3.dp, CardShape, ambientColor = badgeColor.copy(alpha = 0.25f), spotColor = badgeColor.copy(alpha = 0.25f))),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HerbThumbnail(
                imageUrl = herb.imageUrl, size = 80.dp,
                modifier = if (sharedImage) Modifier.herbSharedImage(herb.id) else Modifier
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = herb.name,
                    style = HerbNameStyle.copy(fontSize = 22.sp, lineHeight = 30.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (herb.scientificName.isNotBlank()) {
                    Text(
                        text = herb.scientificName,
                        style = ScientificNameStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val summary = remember(herb.benefits) { summarizeBenefits(herb.benefits) }
                val label = badge ?: summary.headline
                if (label != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (summary.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = summary.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            FavoriteButton(isFavorite, onToggleFavorite)
        }
    }
}

/** بطاقة صورة كبيرة بتدرّج سفلي يحمل الاسم — للشبكات والصفوف الأفقية. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HerbImageCard(
    herb: Herb,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    sharedImage: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale by rememberPressScale(interactionSource, pressedScale = 0.97f)
    val eco = !LocalPerformanceMode.current.isHighQuality
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .scale(pressScale)
            .then(if (eco) Modifier else Modifier.shadow(4.dp, CardShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Box(Modifier.fillMaxSize()) {
            HerbImageFill(herb.imageUrl, accent, if (sharedImage) Modifier.herbSharedImage(herb.id) else Modifier)
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0.45f to Color.Transparent,
                        1f to Color(0xE60F1A0B)
                    )
                )
            )
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                Text(
                    herb.name,
                    style = HerbNameStyle.copy(fontSize = 20.sp, lineHeight = 28.sp),
                    color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (herb.scientificName.isNotBlank()) {
                    Text(
                        herb.scientificName, style = ScientificNameStyle, color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onToggleFavorite != null) {
                FavoriteButton(isFavorite, onToggleFavorite, Modifier.align(Alignment.TopEnd).padding(8.dp), onImage = true)
            }
        }
    }
}

/** صورة تملأ الحاوية، أو خلفية نباتية ملوّنة بالتصنيف إن لم توجد صورة. */
@Composable
fun HerbImageFill(imageUrl: String?, accent: Color, modifier: Modifier = Modifier) {
    if (imageUrl.isNullOrBlank()) {
        Box(
            modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.25f)))
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Spa, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(48.dp))
        }
    } else {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = if (MaterialTheme.colorScheme.background.luminance() < 0.5f)
                androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                    androidx.compose.ui.graphics.ColorMatrix().apply { setToScale(0.86f, 0.86f, 0.86f, 1f) }
                ) else null,
            modifier = modifier.fillMaxSize()
        )
    }
}

/** يدمج الأسطر بمسافة (وفاصلة نقطة عند الحاجة) بدل رمز "•" الغريب. */
private fun joinSentences(parts: List<String>): String =
    parts.filter { it.isNotEmpty() }.reduceOrNull { acc, next ->
        val end = acc.last()
        if (end in ".،؛!؟:…") "$acc $next" else "$acc. $next"
    } ?: ""

private class BenefitsSummary(val headline: String?, val description: String)

/** يزيل رموز التعداد (○ • · - ...) ويفصل العنوان (قبل أول ":") عن الوصف. */
private fun summarizeBenefits(raw: String): BenefitsSummary {
    val bulletChars = "○●•·▪◦■□-–—*✓✔►▶ \t"
    val lines = raw.lineSequence()
        .map { it.trim().trimStart { c -> c in bulletChars }.trim() }
        .filter { it.isNotEmpty() }
        .toList()
    if (lines.isEmpty()) return BenefitsSummary(null, "")
    val first = lines.first()
    val colon = first.indexOf(':')
    return if (colon in 3..30) {
        val rest = joinSentences(listOf(first.substring(colon + 1).trim()) + lines.drop(1))
        BenefitsSummary(first.substring(0, colon).trim(), rest)
    } else {
        BenefitsSummary(null, joinSentences(lines))
    }
}

/**
 * @param previewOnClick إذا كانت true وتوجد صورة فعلية، يفتح الضغط على
 * الصورة معاينة بحجم كامل الشاشة (انظر [ImagePreviewDialog]) بدل تجاهل
 * الضغطة أو تفعيل نقرة الصف كاملاً (مفيد تحديداً في شاشة تفاصيل العشبة،
 * حيث الصورة ليست جزءاً من صف قابل للنقر أصلاً). في بطاقة القائمة
 * (HerbCard) تبقى false افتراضياً لأن نقرة الصف بالكامل تفتح التفاصيل.
 */
@Composable
fun HerbThumbnail(
    imageUrl: String?,
    size: androidx.compose.ui.unit.Dp = 56.dp,
    previewOnClick: Boolean = false,
    modifier: Modifier = Modifier
) {
    // مربّع بزوايا مدوّرة وقصّ موحّد (Crop) بدل دائرة بإطار أبيض تختلف
    // خلفيات صورها؛ نصف القطر يتناسب مع الحجم ليبدو متناسقاً في كل مكان.
    val shape = RoundedCornerShape(size * 0.30f)
    var showPreview by remember { mutableStateOf(false) }

    if (imageUrl.isNullOrBlank()) {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Spa,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    } else {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // تعتيم خفيف للصور في الوضع الداكن كي لا تتنافر خلفياتها البيضاء
            // مع الثيم، وإطار رفيع يحدّد حافة الصورة.
            colorFilter = if (MaterialTheme.colorScheme.background.luminance() < 0.5f)
                androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                    androidx.compose.ui.graphics.ColorMatrix().apply { setToScale(0.86f, 0.86f, 0.86f, 1f) }
                ) else null,
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .then(
                    if (previewOnClick) Modifier.clickable { showPreview = true } else Modifier
                )
        )
    }

    if (showPreview && !imageUrl.isNullOrBlank()) {
        ImagePreviewDialog(imageUrl = imageUrl, onDismiss = { showPreview = false })
    }
}
