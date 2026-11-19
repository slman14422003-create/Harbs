package com.salman.herbalencyclopedia.ui.screens.home

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Blender
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.ui.components.AppChip
import com.salman.herbalencyclopedia.ui.components.EmptyView
import com.salman.herbalencyclopedia.ui.components.ErrorView
import com.salman.herbalencyclopedia.ui.components.GlassCircleButton
import com.salman.herbalencyclopedia.ui.components.HerbImageFill
import com.salman.herbalencyclopedia.ui.components.HerbTileCard
import com.salman.herbalencyclopedia.ui.components.ImageScrim
import com.salman.herbalencyclopedia.ui.components.LiquidGlassSurface
import com.salman.herbalencyclopedia.ui.components.LocalBottomBarInset
import com.salman.herbalencyclopedia.ui.components.LocalGlassBackdrop
import com.salman.herbalencyclopedia.ui.components.PlantIllustration
import com.salman.herbalencyclopedia.ui.components.PressableCard
import com.salman.herbalencyclopedia.ui.components.SectionTitle
import com.salman.herbalencyclopedia.ui.components.ShimmerPlaceholder
import com.salman.herbalencyclopedia.ui.components.categoryAccent
import com.salman.herbalencyclopedia.ui.components.categoryIcon
import com.salman.herbalencyclopedia.ui.components.herbSharedImage
import com.salman.herbalencyclopedia.ui.theme.HerbNameStyle
import com.salman.herbalencyclopedia.ui.theme.ImageChipBackground
import com.salman.herbalencyclopedia.ui.theme.LocalAppColors
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode
import com.salman.herbalencyclopedia.ui.theme.OnImage
import com.salman.herbalencyclopedia.ui.theme.OnImageMuted
import com.salman.herbalencyclopedia.ui.theme.Radius
import com.salman.herbalencyclopedia.ui.theme.ScientificNameStyle
import com.salman.herbalencyclopedia.ui.theme.Spacing
import com.salman.herbalencyclopedia.ui.theme.rememberPressScale
import com.salman.herbalencyclopedia.ui.theme.staggeredEntrance
import com.salman.herbalencyclopedia.ui.util.tr
import java.util.Calendar

private enum class DayPeriod { MORNING, AFTERNOON, EVENING, NIGHT }

private fun periodForNow(): DayPeriod {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 4..9 -> DayPeriod.MORNING
        in 10..16 -> DayPeriod.AFTERNOON
        in 17..20 -> DayPeriod.EVENING
        else -> DayPeriod.NIGHT
    }
}

private fun greetingFor(period: DayPeriod): String {
    val options = when (period) {
        DayPeriod.MORNING -> listOf(
            "أهلاً بك، صباح الخير",
            "صباح الخير، يومك مليء بالنشاط",
            "صباح النور، أهلاً بعودتك",
            "أهلاً بك، بداية موفّقة ليومك"
        )
        DayPeriod.AFTERNOON -> listOf(
            "أهلاً بك، نهارك سعيد",
            "طاب نهارك، أهلاً بعودتك",
            "أهلاً بك، وقت رائع لاستكشاف الأعشاب",
            "نهارك مليء بالصحة والعافية"
        )
        DayPeriod.EVENING -> listOf(
            "أهلاً بك، مساء الخير",
            "مساء النور، أهلاً بعودتك",
            "أهلاً بك، أمسية طيبة",
            "مساء الخير، وقت هادئ لتصفّح الموسوعة"
        )
        DayPeriod.NIGHT -> listOf(
            "أهلاً بك، ليلة سعيدة",
            "طابت ليلتك، أهلاً بعودتك",
            "أهلاً بك، سهرة هادئة معك",
            "ليلتك طيبة، أهلاً بك من جديد"
        )
    }
    return options.random()
}

private fun periodIcon(period: DayPeriod): ImageVector = when (period) {
    DayPeriod.MORNING -> Icons.Filled.WbSunny
    DayPeriod.AFTERNOON -> Icons.Filled.LightMode
    DayPeriod.EVENING -> Icons.Filled.WbTwilight
    DayPeriod.NIGHT -> Icons.Filled.NightsStay
}

private fun oneLineBenefit(raw: String): String {
    val bullets = "○●•·▪◦■□-–—*✓✔►▶ \t"
    val line = raw.lineSequence()
        .map { it.trim().trimStart { c -> c in bullets }.trim() }
        .firstOrNull { it.isNotEmpty() } ?: return ""
    val colon = line.indexOf(':')
    val body = if (colon in 3..30 && colon < line.length - 1) {
        line.substring(colon + 1).trim().ifEmpty { line.substring(0, colon).trim() }
    } else line
    return if (body.length > 90) body.take(88).trimEnd() + "…" else body
}

private fun shareHerb(context: android.content.Context, herb: Herb) {
    val text = buildString {
        append(herb.name)
        if (herb.scientificName.isNotBlank()) append(" (").append(herb.scientificName).append(")")
        val benefit = oneLineBenefit(herb.benefits)
        if (benefit.isNotBlank()) append("\n").append(benefit)
    }
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    categories: List<Category>,
    herbs: List<Herb>,
    favoriteIds: Set<String>,
    recentIds: List<String>,
    isLoading: Boolean,
    error: String?,
    isAdmin: Boolean,
    onRetry: () -> Unit,
    onImportCatalogFile: ((String, (Boolean, String?) -> Unit) -> Unit)? = null,
    onHerbClick: (Herb) -> Unit,
    onBrowseCategories: () -> Unit,
    onSearchClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onAdminClick: () -> Unit,
    onSemoClick: () -> Unit,
    onBlendsClick: () -> Unit,
    onSupportClick: () -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onCategoryClick: (Category) -> Unit = {},
    onViewAllRecent: () -> Unit = {}
) {
    val colors = LocalAppColors.current
    val period = remember { periodForNow() }
    val greeting = remember(period) { greetingFor(period) }
    val listState = rememberLazyListState()
    val refreshState = rememberPullToRefreshState()
    val refreshing = isLoading && herbs.isNotEmpty()

    val derived by produceState<HomeDerived?>(null, herbs, favoriteIds, recentIds) {
        value = withContext(Dispatchers.Default) { computeHomeDerived(herbs, favoriteIds, recentIds) }
    }
    val herbOfDay = derived?.herbOfDay
    val categoryById = remember(categories) { categories.associateBy { it.id } }
    val recentFavorites = derived?.recentFavorites ?: emptyList()
    val recentlyViewed = derived?.recentlyViewed ?: emptyList()
    val seasonal = derived?.seasonal ?: emptyList()
    val mostSearched = derived?.mostSearched ?: emptyList()
    val simoPicks = derived?.simoPicks ?: emptyList()

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            HomeHeader(
                greeting = greeting,
                period = period,
                isAdmin = isAdmin,
                onSupport = onSupportClick,
                onAdmin = onAdminClick,
                onSettings = onSettingsClick
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRetry,
            state = refreshState,
            modifier = Modifier.padding(padding).fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = refreshState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = colors.cardHigh,
                    color = colors.accent
                )
            }
        ) {
            when {
                isLoading && herbs.isEmpty() -> HomeLoadingSkeleton(Modifier.fillMaxSize())
                error != null && herbs.isEmpty() -> ErrorView(error, onRetry, Modifier.fillMaxSize(), onImportCatalogFile)
                herbs.isEmpty() -> EmptyView(tr("لا توجد أعشاب"), Modifier.fillMaxSize())
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.md,
                        end = Spacing.md,
                        top = Spacing.sm,
                        bottom = Spacing.lg + LocalBottomBarInset.current
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    item(key = "quick") {
                        QuickActions(
                            onSearch = onSearchClick,
                            onSimo = onSemoClick,
                            onBlends = onBlendsClick,
                            modifier = Modifier.staggeredEntrance(0)
                        )
                    }
                    herbOfDay?.let { herb ->
                        item(key = "hotd") {
                            HerbOfTheDayCard(
                                herb = herb,
                                accent = herb.categoryId?.let { categoryById[it] }?.let { categoryAccent(it) }
                                    ?: colors.accent,
                                isFavorite = herb.id in favoriteIds,
                                parallax = {
                                    listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.key == "hotd" }?.offset?.toFloat() ?: 0f
                                },
                                onClick = { onHerbClick(herb) },
                                onToggleFavorite = { onToggleFavorite(herb.id) },
                                modifier = Modifier.staggeredEntrance(1)
                            )
                        }
                    }
                    if (categories.isNotEmpty()) {
                        item(key = "categories") {
                            Column(
                                Modifier.staggeredEntrance(2),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                SectionTitle(tr("التصنيفات"), actionLabel = tr("عرض الكل"), onAction = onBrowseCategories)
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    contentPadding = PaddingValues(vertical = 2.dp)
                                ) {
                                    items(categories, key = { it.id }, contentType = { "chip" }) { c ->
                                        AppChip(
                                            label = c.name,
                                            icon = categoryIcon(c),
                                            tint = categoryAccent(c),
                                            onClick = { onCategoryClick(c) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (recentFavorites.isNotEmpty()) {
                        item(key = "favorites") {
                            HerbSection(
                                title = tr("المفضلة الأخيرة"),
                                action = tr("عرض الكل"),
                                onAction = onFavoritesClick,
                                herbs = recentFavorites,
                                categoryById = categoryById,
                                favoriteIds = favoriteIds,
                                onHerbClick = onHerbClick,
                                modifier = Modifier.staggeredEntrance(3)
                            )
                        }
                    }
                    if (recentlyViewed.isNotEmpty()) {
                        item(key = "recent") {
                            HerbSection(
                                title = tr("شوهدت مؤخراً"),
                                action = tr("عرض الكل"),
                                onAction = onViewAllRecent,
                                herbs = recentlyViewed,
                                categoryById = categoryById,
                                favoriteIds = favoriteIds,
                                onHerbClick = onHerbClick,
                                modifier = Modifier.staggeredEntrance(4)
                            )
                        }
                    }
                    if (seasonal.isNotEmpty()) {
                        item(key = "season") {
                            HerbSection(
                                title = tr("عشبة الموسم"),
                                herbs = seasonal,
                                categoryById = categoryById,
                                favoriteIds = favoriteIds,
                                onHerbClick = onHerbClick,
                                modifier = Modifier.staggeredEntrance(5)
                            )
                        }
                    }
                    if (mostSearched.isNotEmpty()) {
                        item(key = "popular") {
                            HerbSection(
                                title = tr("الأكثر بحثاً"),
                                herbs = mostSearched,
                                categoryById = categoryById,
                                favoriteIds = favoriteIds,
                                onHerbClick = onHerbClick,
                                modifier = Modifier.staggeredEntrance(6)
                            )
                        }
                    }
                    if (simoPicks.isNotEmpty()) {
                        item(key = "simo") {
                            HerbSection(
                                title = tr("اقتراحات سيمو لك"),
                                action = tr("سيمو"),
                                onAction = onSemoClick,
                                herbs = simoPicks,
                                categoryById = categoryById,
                                favoriteIds = favoriteIds,
                                onHerbClick = onHerbClick,
                                simo = true,
                                modifier = Modifier.staggeredEntrance(7)
                            )
                        }
                    }
                    if (recentFavorites.isEmpty() && recentlyViewed.isEmpty()) {
                        item(key = "start") {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                PlantIllustration(size = 96.dp, color = colors.accent)
                                Spacer(Modifier.height(Spacing.xs))
                                Text(
                                    tr("ابدأ باستكشاف الأعشاب، وستظهر هنا مفضلتك وما شاهدته مؤخراً."),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    greeting: String,
    period: DayPeriod,
    isAdmin: Boolean,
    onSupport: () -> Unit,
    onAdmin: () -> Unit,
    onSettings: () -> Unit
) {
    val colors = LocalAppColors.current
    val tint = MaterialTheme.colorScheme.onSurface
    val periodTint = if (period == DayPeriod.NIGHT) colors.simoEnd else colors.warning
    LiquidGlassSurface(
        shape = RectangleShape,
        modifier = Modifier.fillMaxWidth(),
        tint = colors.backgroundTop,
        borderAlpha = 0f,
        blurBubbles = false,
        backdrop = LocalGlassBackdrop.current,
        backdropTintAlphaTop = 0.82f,
        backdropTintAlphaBottom = 0.72f
    ) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(horizontal = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                GlassCircleButton(onClick = onSupport, contentDescription = tr("الدعم الفني")) {
                    Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("موسوعة الأعشاب الطبية"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(periodIcon(period), contentDescription = null, tint = periodTint, modifier = Modifier.size(14.dp))
                        Text(
                            tr(greeting),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (isAdmin) {
                    GlassCircleButton(onClick = onAdmin, contentDescription = tr("لوحة التحكم")) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.cardBorder))
        }
    }
}

@Composable
private fun QuickActions(
    onSearch: () -> Unit,
    onSimo: () -> Unit,
    onBlends: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = Spacing.sm
        val total = maxWidth - gap * 2
        val minWidth = 104.dp
        val side = maxOf(total * 0.29f, minWidth)
        val center = maxOf(total * 0.42f, minWidth + 24.dp)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            QuickAction(Modifier.width(side), Icons.Filled.Search, tr("بحث"), onSearch, primary = false)
            QuickAction(Modifier.width(center), Icons.Filled.AutoAwesome, tr("سيمو"), onSimo, primary = true)
            QuickAction(Modifier.width(side), Icons.Filled.Blender, tr("الخلطات"), onBlends, primary = false)
        }
    }
}

@Composable
private fun QuickAction(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    primary: Boolean
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(Radius.md)
    if (!primary) {
        PressableCard(onClick = onClick, modifier = modifier.height(54.dp), shape = shape) {
            Row(
                Modifier.matchParentSize().padding(horizontal = Spacing.sm),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressScale by rememberPressScale(interaction, pressedScale = 0.97f)
    val haptic = LocalHapticFeedback.current
    val glow = if (LocalPerformanceMode.current.isHighQuality) {
        Modifier.shadow(14.dp, shape, ambientColor = colors.simoGlow, spotColor = colors.simoGlow)
    } else Modifier
    Row(
        modifier
            .height(54.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(glow)
            .clip(shape)
            .background(colors.simoBrush, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = Spacing.sm),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = OnImage, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = OnImage,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HerbOfTheDayCard(
    herb: Herb,
    accent: Color,
    isFavorite: Boolean,
    parallax: () -> Float,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(Radius.lg)
    val benefit = remember(herb.benefits) { oneLineBenefit(herb.benefits) }
    val highQuality = LocalPerformanceMode.current.isHighQuality
    val glow = if (LocalPerformanceMode.current.isHighQuality) {
        Modifier.shadow(22.dp, shape, ambientColor = accent.copy(alpha = 0.55f), spotColor = accent.copy(alpha = 0.55f))
    } else Modifier
    Box(modifier.fillMaxWidth().height(300.dp).then(glow)) {
        PressableCard(
            onClick = onClick,
            modifier = Modifier.matchParentSize(),
            shape = shape,
            elevated = true
        ) {
            Box(Modifier.fillMaxSize()) {
                HerbImageFill(
                    herb.imageUrl,
                    accent,
                    Modifier
                        .herbSharedImage(herb.id)
                        .graphicsLayer {
                            scaleX = 1.15f
                            scaleY = 1.15f
                            if (highQuality) {
                                val limit = size.height * 0.07f
                                translationY = (parallax() * 0.15f).coerceIn(-limit, limit)
                            }
                        }
                )
                ImageScrim(Modifier.matchParentSize(), startFraction = 0.18f)
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(Spacing.sm)
                        .clip(RoundedCornerShape(50))
                        .background(colors.accent)
                        .padding(horizontal = Spacing.sm, vertical = 5.dp)
                ) {
                    Text(
                        tr("عشبة اليوم"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.md)
                ) {
                    Text(
                        herb.name,
                        style = HerbNameStyle.copy(fontSize = 32.sp, lineHeight = 42.sp),
                        color = OnImage,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (herb.scientificName.isNotBlank()) {
                        Text(
                            herb.scientificName,
                            style = ScientificNameStyle,
                            color = OnImageMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (benefit.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            benefit,
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnImageMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        HeroAction(
                            icon = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            label = tr("حفظ"),
                            tint = if (isFavorite) colors.danger else OnImage,
                            onClick = onToggleFavorite
                        )
                        HeroAction(
                            icon = Icons.Filled.Share,
                            label = tr("مشاركة"),
                            tint = OnImage,
                            onClick = { shareHerb(context, herb) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroAction(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressScale by rememberPressScale(interaction, pressedScale = 0.94f)
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(50))
            .background(ImageChipBackground)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = label) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = Spacing.sm, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = OnImage, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HerbSection(
    title: String,
    herbs: List<Herb>,
    categoryById: Map<String, Category>,
    favoriteIds: Set<String>,
    onHerbClick: (Herb) -> Unit,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
    simo: Boolean = false
) {
    val colors = LocalAppColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (simo) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(colors.simoBrush, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = OnImage, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(Spacing.xs))
                SectionTitle(title, Modifier.weight(1f), actionLabel = action, onAction = onAction)
            }
        } else {
            SectionTitle(title, actionLabel = action, onAction = onAction)
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(herbs, key = { it.id }, contentType = { "herb" }) { herb ->
                val category = herb.categoryId?.let { categoryById[it] }
                HerbTileCard(
                    herb = herb,
                    accent = category?.let { categoryAccent(it) } ?: colors.accent,
                    onClick = { onHerbClick(herb) },
                    modifier = Modifier.width(150.dp).height(196.dp),
                    badgeLabel = category?.name,
                    isFavorite = herb.id in favoriteIds
                )
            }
        }
    }
}

@Composable
private fun HomeLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            repeat(3) {
                ShimmerPlaceholder(Modifier.weight(1f).height(54.dp), RoundedCornerShape(Radius.md))
            }
        }
        ShimmerPlaceholder(Modifier.fillMaxWidth().height(300.dp), RoundedCornerShape(Radius.lg))
        ShimmerPlaceholder(Modifier.fillMaxWidth(0.4f).height(18.dp), RoundedCornerShape(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            repeat(4) {
                ShimmerPlaceholder(Modifier.width(88.dp).height(36.dp), RoundedCornerShape(50))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            repeat(2) {
                ShimmerPlaceholder(Modifier.weight(1f).height(196.dp), RoundedCornerShape(Radius.md))
            }
        }
    }
}

private class HomeDerived(
    val herbOfDay: Herb?,
    val recentFavorites: List<Herb>,
    val recentlyViewed: List<Herb>,
    val seasonal: List<Herb>,
    val mostSearched: List<Herb>,
    val simoPicks: List<Herb>
)

private fun computeHomeDerived(herbs: List<Herb>, favoriteIds: Set<String>, recentIds: List<String>): HomeDerived {
    val pool = herbs.filter { !it.imageUrl.isNullOrBlank() }.ifEmpty { herbs }.sortedBy { it.id }
    val herbOfDay = if (pool.isEmpty()) null else {
        val c = Calendar.getInstance()
        pool[(c.get(Calendar.YEAR) * 366 + c.get(Calendar.DAY_OF_YEAR)) % pool.size]
    }
    val byId = herbs.associateBy { it.id }
    val recentFavorites = herbs.filter { it.id in favoriteIds }.take(10)
    val recentlyViewed = recentIds.mapNotNull { byId[it] }
    val season = Calendar.getInstance().get(Calendar.MONTH) / 3
    val seasonal = herbs.filter { ((it.id.hashCode() ushr 1) % 4) == season }.sortedBy { it.id }.take(10)
    val mostSearched = herbs.sortedByDescending { it.benefits.length + it.usage.length }.take(10)
    val seen = (favoriteIds + recentIds).toSet()
    val liked = (favoriteIds.toList() + recentIds).mapNotNull { byId[it]?.categoryId }.filter { it.isNotBlank() }.toSet()
    val related = herbs.filter { it.id !in seen && it.categoryId in liked }
    val rest = herbs.filter { it.id !in seen && it.categoryId !in liked }.sortedBy { it.id.hashCode() }
    val simoPicks = (related + rest).take(10)
    return HomeDerived(herbOfDay, recentFavorites, recentlyViewed, seasonal, mostSearched, simoPicks)
}
