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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import android.content.Intent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import com.salman.herbalencyclopedia.ui.components.GlassCircleButton
import com.salman.herbalencyclopedia.ui.components.GlassSurface
import com.salman.herbalencyclopedia.ui.components.HerbTileCard
import com.salman.herbalencyclopedia.ui.components.ImageScrim
import com.salman.herbalencyclopedia.ui.components.SectionTitle
import com.salman.herbalencyclopedia.ui.components.TranslationNotice
import com.salman.herbalencyclopedia.ui.components.categoryAccent
import com.salman.herbalencyclopedia.ui.theme.LocalAppColors
import com.salman.herbalencyclopedia.ui.theme.OnImage
import com.salman.herbalencyclopedia.ui.theme.OnImageMuted
import com.salman.herbalencyclopedia.ui.theme.Radius
import com.salman.herbalencyclopedia.ui.theme.Spacing
import com.salman.herbalencyclopedia.ui.theme.rememberPressScale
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
    val expandedByDefault: Boolean,
    val alert: Boolean = false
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

@Composable
fun HerbDetailScreen(
    herb: Herb,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onReportIssue: () -> Unit,
    relatedHerbs: List<Herb> = emptyList(),
    onRelatedClick: (Herb) -> Unit = {},
    onAskSimo: () -> Unit = {}
) {
    var showOriginal by rememberSaveable(herb.id) { mutableStateOf(false) }
    val displayed = if (showOriginal) herb.asOriginal() else herb
    HerbDetailBody(
        herb = displayed,
        isFavorite = isFavorite,
        onBack = onBack,
        onToggleFavorite = onToggleFavorite,
        onReportIssue = onReportIssue,
        relatedHerbs = relatedHerbs,
        onRelatedClick = onRelatedClick,
        onAskSimo = onAskSimo,
        translationNotice = if (herb.translation != null) {
            { TranslationNotice(herb.translation, showOriginal, { showOriginal = !showOriginal }, Modifier.padding(horizontal = Spacing.md)) }
        } else null
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HerbDetailBody(
    herb: Herb,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onReportIssue: () -> Unit,
    relatedHerbs: List<Herb> = emptyList(),
    onRelatedClick: (Herb) -> Unit = {},
    onAskSimo: () -> Unit = {},
    translationNotice: (@Composable () -> Unit)? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val sections = listOf(
        InfoSection("benefits", tr("الفوائد"), herb.benefits, Icons.Filled.Favorite, colors.accent, true),
        InfoSection("usage", tr("طريقة الاستخدام"), herb.usage, Icons.Filled.LocalPharmacy, colors.simoStart, false),
        InfoSection("warnings", tr("التحذيرات"), herb.warnings, Icons.Filled.WarningAmber, colors.warning, true, alert = true),
        InfoSection("harms", tr("الأضرار المحتملة"), herb.harms, Icons.Filled.ReportProblem, colors.danger, false, alert = true),
        InfoSection("notes", tr("ملاحظات إضافية"), herb.notes, Icons.Filled.StickyNote2, colors.simoEnd, false)
    ).filter { it.content.isNotBlank() && it.content != "—" }

    val pregnancyLabel = tr("الحمل والرضاعة")
    val childrenLabel = tr("الأطفال")
    val drugLabel = tr("تداخل دوائي")
    val badges = remember(herb.warnings, herb.harms, pregnancyLabel, childrenLabel, drugLabel, colors) {
        val tokens = tokensOf(herb.warnings + " " + herb.harms)
        buildList {
            if (tokens.any { it in pregnancyWords }) add(WarningBadge(pregnancyLabel, Icons.Filled.PregnantWoman, colors.simoEnd))
            if (tokens.any { it in childrenWords }) add(WarningBadge(childrenLabel, Icons.Filled.ChildCare, colors.warning))
            if (tokens.any { it in drugWords }) add(WarningBadge(drugLabel, Icons.Filled.Medication, colors.danger))
        }
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val headerHeight = 340.dp
    val collapsePx = with(density) { (headerHeight - 110.dp).toPx() }
    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapsePx).coerceIn(0f, 1f)
        }
    }
    val haptic = LocalHapticFeedback.current
    var showPreview by remember { mutableStateOf(false) }
    val accent = herb.categoryId?.let { colors.accent } ?: colors.accent

    Box(Modifier.fillMaxSize()) {
        ResponsiveScreenContent(windowInfo = rememberWindowSizeInfo(), modifier = Modifier) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 132.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                item(key = "header") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(headerHeight)
                            .clip(RoundedCornerShape(bottomStart = Radius.lg, bottomEnd = Radius.lg))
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
                        ImageScrim(Modifier.matchParentSize(), startFraction = 0.30f)
                        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = Spacing.lg, vertical = Spacing.lg)) {
                            Text(herb.name, style = HerbNameStyle.copy(fontSize = 36.sp, lineHeight = 46.sp), color = OnImage)
                            if (herb.scientificName.isNotBlank()) {
                                Text(herb.scientificName, style = ScientificNameStyle.copy(fontSize = 15.sp), color = OnImageMuted)
                            }
                        }
                    }
                }
                if (translationNotice != null) {
                    item(key = "translation_notice") { translationNotice() }
                }
                if (badges.isNotEmpty()) {
                    item(key = "badges") {
                        Row(
                            Modifier.padding(horizontal = Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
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
                    CollapsibleSection(section, Modifier.padding(horizontal = Spacing.md))
                }
                if (relatedHerbs.isNotEmpty()) {
                    item(key = "related") {
                        Column(
                            Modifier.padding(top = Spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            SectionTitle(tr("أعشاب ذات صلة"), Modifier.padding(horizontal = Spacing.md))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = Spacing.md),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                items(relatedHerbs, key = { it.id }) { related ->
                                    HerbTileCard(
                                        herb = related,
                                        accent = colors.accent,
                                        onClick = { onRelatedClick(related) },
                                        modifier = Modifier.width(150.dp).height(196.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.backgroundTop.copy(alpha = collapse * 0.96f))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            GlassCircleButton(onClick = onBack, contentDescription = tr("رجوع")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Text(
                herb.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = collapse }
            )
            GlassCircleButton(onClick = onReportIssue, contentDescription = tr("الإبلاغ عن خطأ بالمعلومات")) {
                Icon(Icons.Filled.Feedback, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }

        GlassSurface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            shape = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg),
            elevated = true
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                GlassCircleButton(
                    onClick = {
                        haptic.performHapticFeedback(if (isFavorite) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                        onToggleFavorite()
                    },
                    contentDescription = tr("المفضلة"),
                    size = 48.dp
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isFavorite) colors.danger else LocalContentColor.current
                    )
                }
                GlassCircleButton(
                    onClick = { shareHerbDetail(context, herb) },
                    contentDescription = tr("مشاركة"),
                    size = 48.dp
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                }
                AskSimoButton(
                    label = tr("اسأل سيمو عن هذه العشبة"),
                    onClick = onAskSimo,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showPreview && !herb.imageUrl.isNullOrBlank()) {
        ImagePreviewDialog(imageUrl = herb.imageUrl!!, onDismiss = { showPreview = false })
    }
}

private fun shareHerbDetail(context: android.content.Context, herb: Herb) {
    val text = buildString {
        append(herb.name)
        if (herb.scientificName.isNotBlank()) append(" (").append(herb.scientificName).append(")")
        val first = herb.benefits.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
        if (first != null) append("\n").append(first)
    }
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun AskSimoButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressScale by rememberPressScale(interaction, pressedScale = 0.97f)
    val haptic = LocalHapticFeedback.current
    Row(
        modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(Radius.md))
            .background(colors.simoBrush, RoundedCornerShape(Radius.md))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = OnImage, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = OnImage,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CollapsibleSection(section: InfoSection, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    var expanded by rememberSaveable(section.id) { mutableStateOf(section.expandedByDefault) }
    val smooth = rememberSmoothMotionAllowed()
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Radius.md)
    val container = if (section.alert) colors.warningContainer.copy(alpha = if (colors.isDark) 0.55f else 0.85f) else colors.cardLow.copy(alpha = 0.94f)
    val border = if (section.alert) section.tint.copy(alpha = 0.40f) else colors.cardBorder
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container, shape)
            .border(BorderStroke(1.dp, border), shape)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(interactionSource = interaction, indication = null, role = Role.Button) { expanded = !expanded }
                .padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(Radius.sm)).background(section.tint.copy(alpha = 0.18f)),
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

@Composable
private fun SectionBody(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.md)
    )
}
