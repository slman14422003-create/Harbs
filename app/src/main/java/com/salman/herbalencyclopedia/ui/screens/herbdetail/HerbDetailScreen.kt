package com.salman.herbalencyclopedia.ui.screens.herbdetail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.ui.components.GlassIconButton
import com.salman.herbalencyclopedia.ui.components.HerbImageFill
import com.salman.herbalencyclopedia.ui.components.ImagePreviewDialog
import com.salman.herbalencyclopedia.ui.components.herbSharedImage
import com.salman.herbalencyclopedia.ui.theme.HerbNameStyle
import com.salman.herbalencyclopedia.ui.theme.ScientificNameStyle
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed
import com.salman.herbalencyclopedia.ui.util.ResponsiveScreenContent
import com.salman.herbalencyclopedia.ui.util.rememberWindowSizeInfo
import com.salman.herbalencyclopedia.ui.util.tr

private data class InfoSection(
    val id: String,
    val title: String,
    val content: String,
    val icon: ImageVector,
    val tint: Color,
    val expandedByDefault: Boolean
)

private data class WarningBadge(val label: String, val icon: ImageVector, val color: Color)

private val pregnancyWords = setOf("حامل", "الحامل", "حوامل", "الحوامل", "حمل", "الحمل", "رضاع", "الرضاع", "الرضاعة", "مرضع", "المرضع", "المرضعات", "pregnancy", "pregnant", "breastfeeding")
private val childrenWords = setOf("طفل", "الطفل", "أطفال", "الأطفال", "اطفال", "الاطفال", "رضع", "الرضع", "child", "children")
private val drugWords = setOf("دواء", "الدواء", "أدوية", "الأدوية", "ادوية", "مميعات", "المميعات", "تداخل", "تداخلات", "التداخل", "تفاعل", "تفاعلات", "التفاعل", "drug", "drugs", "medication", "medications")

private fun tokensOf(text: String): Set<String> {
    val out = HashSet<String>()
    Regex("[\\p{L}]+").findAll(text.lowercase()).forEach { m ->
        val t = m.value
        out += t
        if (t.length > 3 && t[0] in "وبلكف") out += t.substring(1)
    }
    return out
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HerbDetailScreen(
    herb: Herb,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onReportIssue: () -> Unit
) {
    val sections = listOf(
        InfoSection("benefits", tr("الفوائد"), herb.benefits, Icons.Filled.Favorite, Color(0xFF5B7A2B), true),
        InfoSection("usage", tr("طريقة الاستخدام"), herb.usage, Icons.Filled.LocalPharmacy, Color(0xFF3E7CB1), false),
        InfoSection("warnings", tr("التحذيرات"), herb.warnings, Icons.Filled.WarningAmber, Color(0xFFC96A12), true),
        InfoSection("harms", tr("الأضرار المحتملة"), herb.harms, Icons.Filled.ReportProblem, Color(0xFFB0413E), false),
        InfoSection("notes", tr("ملاحظات إضافية"), herb.notes, Icons.Filled.StickyNote2, Color(0xFF7E6BA8), false)
    ).filter { it.content.isNotBlank() && it.content != "—" }

    val pregnancyLabel = tr("الحمل والرضاعة")
    val childrenLabel = tr("الأطفال")
    val drugLabel = tr("تداخل دوائي")
    val badges = remember(herb.warnings, herb.harms, pregnancyLabel, childrenLabel, drugLabel) {
        val tokens = tokensOf(herb.warnings + " " + herb.harms)
        buildList {
            if (tokens.any { it in pregnancyWords }) add(WarningBadge(pregnancyLabel, Icons.Filled.PregnantWoman, Color(0xFFB5527A)))
            if (tokens.any { it in childrenWords }) add(WarningBadge(childrenLabel, Icons.Filled.ChildCare, Color(0xFFC96A12)))
            if (tokens.any { it in drugWords }) add(WarningBadge(drugLabel, Icons.Filled.Medication, Color(0xFFB0413E)))
        }
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val headerHeight = 320.dp
    val collapsePx = with(density) { (headerHeight - 110.dp).toPx() }
    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapsePx).coerceIn(0f, 1f)
        }
    }
    val haptic = LocalHapticFeedback.current
    var showPreview by remember { mutableStateOf(false) }
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val accent = MaterialTheme.colorScheme.primary

    Box(Modifier.fillMaxSize()) {
        ResponsiveScreenContent(windowInfo = rememberWindowSizeInfo(), modifier = Modifier) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "header") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(headerHeight)
                            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                    ) {
                        HerbImageFill(
                            herb.imageUrl, accent,
                            Modifier
                                .herbSharedImage(herb.id)
                                .graphicsLayer {
                                    translationY = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset * 0.5f else 0f
                                }
                                .then(if (!herb.imageUrl.isNullOrBlank()) Modifier.clickable { showPreview = true } else Modifier)
                        )
                        Box(
                            Modifier.matchParentSize().background(
                                Brush.verticalGradient(0.40f to Color.Transparent, 1f to Color(0xF20F1A0B))
                            )
                        )
                        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 20.dp)) {
                            Text(herb.name, style = HerbNameStyle.copy(fontSize = 36.sp, lineHeight = 46.sp), color = Color.White)
                            if (herb.scientificName.isNotBlank()) {
                                Text(herb.scientificName, style = ScientificNameStyle.copy(fontSize = 15.sp), color = Color.White.copy(alpha = 0.78f))
                            }
                        }
                    }
                }
                if (badges.isNotEmpty()) {
                    item(key = "badges") {
                        Row(
                            Modifier.padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            badges.forEach { b ->
                                Row(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(b.color.copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(b.icon, null, tint = b.color, modifier = Modifier.size(15.dp))
                                    Text(b.label, style = MaterialTheme.typography.labelMedium, color = b.color, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                items(sections, key = { it.id }) { section ->
                    CollapsibleSection(section, Modifier.padding(horizontal = 16.dp))
                }
            }
        }

        // شريط علوي يظهر تدريجياً عند الانطواء ويحمل الأزرار دوماً.
        Row(
            Modifier
                .fillMaxWidth()
                .background(surface.copy(alpha = collapse * 0.96f))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("رجوع"))
            }
            Text(
                herb.name,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = collapse }
            )
            GlassIconButton(onClick = onReportIssue) {
                Icon(Icons.Filled.Feedback, contentDescription = tr("الإبلاغ عن خطأ بالمعلومات"))
            }
            GlassIconButton(onClick = {
                haptic.performHapticFeedback(if (isFavorite) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                onToggleFavorite()
            }) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = null,
                    tint = if (isFavorite) MaterialTheme.colorScheme.error else LocalContentColor.current
                )
            }
        }
    }

    if (showPreview && !herb.imageUrl.isNullOrBlank()) {
        ImagePreviewDialog(imageUrl = herb.imageUrl!!, onDismiss = { showPreview = false })
    }
}

@Composable
private fun CollapsibleSection(section: InfoSection, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(section.id) { mutableStateOf(section.expandedByDefault) }
    val smooth = rememberSmoothMotionAllowed()
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val interaction = remember { MutableInteractionSource() }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = if (smooth) 2.dp else 0.dp)
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = interaction, indication = null) { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(section.tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(section.icon, null, tint = section.tint, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(section.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.ExpandMore, null, modifier = Modifier.rotate(rotation), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (smooth) {
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) { SectionBody(section.content) }
            } else if (expanded) {
                SectionBody(section.content)
            }
        }
    }
}

@Composable
private fun SectionBody(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
    )
}
