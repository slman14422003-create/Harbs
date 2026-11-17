package com.salman.herbalencyclopedia.ui.screens.allherbs

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.search.MatchTier
import com.salman.herbalencyclopedia.data.search.SearchEngine
import com.salman.herbalencyclopedia.data.search.SearchHit
import com.salman.herbalencyclopedia.ui.components.*
import com.salman.herbalencyclopedia.ui.theme.DisplayFontFamily
import com.salman.herbalencyclopedia.ui.theme.staggeredEntrance
import com.salman.herbalencyclopedia.ui.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import kotlin.math.roundToInt

/** قيمة خاصة لشريحة "بدون تصنيف" في صف التصفية. */
private const val NONE_FILTER = "__none__"

private const val TAB_CATEGORIES = 0
private const val TAB_ALL = 1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllHerbsScreen(
    herbs: List<Herb>,
    categories: List<Category>,
    favoriteIds: Set<String>,
    onHerbClick: (Herb) -> Unit,
    onCategoryClick: (Category) -> Unit,
    onToggleFavorite: (String) -> Unit,
    initialTab: Int = TAB_ALL,
    onTabChange: (Int) -> Unit = {},
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    isLoading: Boolean = false
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filterId by rememberSaveable { mutableStateOf<String?>(null) }
    val trimmed = query.trim()
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 1)) { 2 }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { onTabChange(it) }
    }

    val collator = remember { Collator.getInstance(Locale("ar")) }
    val sorted = remember(herbs) { herbs.sortedWith { a, b -> collator.compare(a.name.trim(), b.name.trim()) } }
    val categoryById = remember(categories) { categories.associateBy { it.id } }
    val counts = remember(herbs) { herbs.groupingBy { it.categoryId.orEmpty() }.eachCount() }
    val uncategorizedCount = remember(herbs, categoryById) { herbs.count { it.categoryId.isNullOrBlank() || it.categoryId !in categoryById } }

    val filtered = remember(sorted, filterId, categoryById) {
        when (filterId) {
            null -> sorted
            NONE_FILTER -> sorted.filter { it.categoryId.isNullOrBlank() || it.categoryId !in categoryById }
            else -> sorted.filter { it.categoryId == filterId }
        }
    }

    val hits by produceState<List<SearchHit<Herb>>?>(null, trimmed, filtered, pagerState.currentPage) {
        if (trimmed.isEmpty() || pagerState.currentPage != TAB_ALL) {
            value = null
            return@produceState
        }
        delay(150L)
        value = withContext(Dispatchers.Default) { SearchEngine.searchHerbs(trimmed, filtered) }
    }
    val currentHits = hits
    val matches = remember(currentHits) { currentHits.orEmpty().filter { it.tier == MatchTier.MATCH }.map { it.item } }
    val suggestions = remember(currentHits) { currentHits.orEmpty().filter { it.tier == MatchTier.SUGGESTION }.map { it.item } }
    val suggestionsTitle = tr("اقتراحات")
    val uncategorizedLabel = tr("بدون تصنيف")

    val topBarScroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            GlassTopBar(
                large = true,
                scrollBehavior = topBarScroll,
                title = {
                    TopBarBrandTitle(
                        icon = Icons.Filled.MenuBook,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = tr("كل الأعشاب"),
                        subtitle = tr("${herbs.size} عشبة في الموسوعة")
                    )
                },
                actions = {
                    val rotation = if (isRefreshing) {
                        val t = rememberInfiniteTransition(label = "refreshRotation")
                        val animated by t.animateFloat(
                            initialValue = 0f, targetValue = 360f,
                            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
                            label = "refreshRotationValue"
                        )
                        animated
                    } else 0f
                    GlassIconButton(onClick = onRefresh, enabled = !isRefreshing) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = tr("تحديث الأعشاب"),
                            modifier = if (isRefreshing) Modifier.rotate(rotation) else Modifier
                        )
                    }
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing && herbs.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.padding(padding).fillMaxSize()
        ) {
            Column(Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = {
                        Text(if (pagerState.currentPage == TAB_ALL) tr("ابحث في الأعشاب") else tr("ابحث في التصنيفات"))
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                )
                HerbsTabBar(
                    pagerState = pagerState,
                    labels = listOf(tr("التصنيفات"), tr("الكل")),
                    onSelect = { scope.launch { pagerState.animateScrollToPage(it) } }
                )
                Spacer(Modifier.height(8.dp))

                if (isLoading && herbs.isEmpty()) {
                    HerbListSkeleton()
                } else {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 0) { page ->
                        if (page == TAB_CATEGORIES) {
                            CategoriesTab(
                                categories = categories,
                                counts = counts,
                                uncategorizedCount = uncategorizedCount,
                                uncategorizedLabel = uncategorizedLabel,
                                query = trimmed,
                                onCategoryClick = onCategoryClick,
                                onUncategorizedClick = {
                                    filterId = NONE_FILTER
                                    scope.launch { pagerState.animateScrollToPage(TAB_ALL) }
                                }
                            )
                        } else {
                            AllTab(
                                herbsEmpty = herbs.isEmpty(),
                                filtered = filtered,
                                matches = matches,
                                suggestions = suggestions,
                                currentHitsLoading = trimmed.isNotEmpty() && currentHits == null,
                                currentHitsEmpty = trimmed.isNotEmpty() && currentHits != null && currentHits.isEmpty(),
                                trimmed = trimmed,
                                suggestionsTitle = suggestionsTitle,
                                categories = categories,
                                categoryById = categoryById,
                                uncategorizedCount = uncategorizedCount,
                                uncategorizedLabel = uncategorizedLabel,
                                filterId = filterId,
                                onFilter = { filterId = it },
                                favoriteIds = favoriteIds,
                                onHerbClick = onHerbClick,
                                onToggleFavorite = onToggleFavorite
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HerbsTabBar(pagerState: PagerState, labels: List<String>, onSelect: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        val tabWidth = maxWidth / labels.size
        Box(
            Modifier
                .offset { IntOffset(((pagerState.currentPage + pagerState.currentPageOffsetFraction) * tabWidth.toPx()).roundToInt(), 0) }
                .width(tabWidth)
                .fillMaxHeight()
                .padding(4.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primaryContainer)
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                val selected = pagerState.targetPage == i
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (pagerState.currentPage != i) haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                            onSelect(i)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoriesTab(
    categories: List<Category>,
    counts: Map<String, Int>,
    uncategorizedCount: Int,
    uncategorizedLabel: String,
    query: String,
    onCategoryClick: (Category) -> Unit,
    onUncategorizedClick: () -> Unit
) {
    val shown = remember(categories, query) {
        if (query.isEmpty()) categories else categories.filter { it.name.contains(query, ignoreCase = true) }
    }
    val showUncategorized = uncategorizedCount > 0 && (query.isEmpty() || uncategorizedLabel.contains(query, ignoreCase = true))
    if (shown.isEmpty() && !showUncategorized) {
        EmptyView(
            message = if (query.isEmpty()) tr("لا توجد تصنيفات بعد") else tr("لا توجد نتائج لـ \"$query\""),
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp + LocalBottomBarInset.current),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        gridItemsIndexed(shown, key = { _, c -> c.id }) { index, category ->
            CategoryGridCard(
                name = category.name,
                icon = categoryIcon(category),
                accent = categoryAccent(category),
                herbCount = counts[category.id] ?: 0,
                onClick = { onCategoryClick(category) },
                modifier = Modifier.staggeredEntrance(index, stepMillis = 30L, maxDelayMillis = 200L)
            )
        }
        if (showUncategorized) {
            item(key = "uncategorized") {
                CategoryGridCard(
                    name = uncategorizedLabel,
                    icon = Icons.Filled.Spa,
                    accent = UncategorizedAccent,
                    herbCount = uncategorizedCount,
                    onClick = onUncategorizedClick
                )
            }
        }
    }
}

private fun firstLetter(name: String): String {
    val c = name.trim().firstOrNull() ?: return "#"
    return when (c) {
        'أ', 'إ', 'آ', 'ٱ' -> "ا"
        else -> c.uppercaseChar().toString()
    }
}

@Composable
private fun AllTab(
    herbsEmpty: Boolean,
    filtered: List<Herb>,
    matches: List<Herb>,
    suggestions: List<Herb>,
    currentHitsLoading: Boolean,
    currentHitsEmpty: Boolean,
    trimmed: String,
    suggestionsTitle: String,
    categories: List<Category>,
    categoryById: Map<String, Category>,
    uncategorizedCount: Int,
    uncategorizedLabel: String,
    filterId: String?,
    onFilter: (String?) -> Unit,
    favoriteIds: Set<String>,
    onHerbClick: (Herb) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        if (!herbsEmpty) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                item(key = "chip-all") {
                    FilterChip(
                        selected = filterId == null,
                        onClick = { onFilter(null) },
                        label = { Text(tr("الكل")) },
                        shape = RoundedCornerShape(50)
                    )
                }
                items(categories, key = { "chip-${it.id}" }) { c ->
                    val accent = categoryAccent(c)
                    FilterChip(
                        selected = filterId == c.id,
                        onClick = { onFilter(if (filterId == c.id) null else c.id) },
                        label = { Text(c.name) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = accent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true, selected = filterId == c.id,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = accent.copy(alpha = 0.6f)
                        )
                    )
                }
                if (uncategorizedCount > 0) {
                    item(key = "chip-none") {
                        FilterChip(
                            selected = filterId == NONE_FILTER,
                            onClick = { onFilter(if (filterId == NONE_FILTER) null else NONE_FILTER) },
                            label = { Text(uncategorizedLabel) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
            }
        }
        when {
            herbsEmpty && trimmed.isEmpty() -> EmptyView(message = tr("لا توجد أعشاب"), modifier = Modifier.fillMaxSize())
            currentHitsLoading -> Box(Modifier.fillMaxSize())
            currentHitsEmpty -> EmptyView(message = tr("لا توجد نتائج لـ \"$trimmed\""), modifier = Modifier.fillMaxSize())
            trimmed.isEmpty() && filtered.isEmpty() -> EmptyView(message = tr("لا توجد أعشاب في هذا التصنيف بعد"), modifier = Modifier.fillMaxSize())
            else -> {
                fun badgeFor(h: Herb): Pair<String, androidx.compose.ui.graphics.Color> {
                    val c = h.categoryId?.let { categoryById[it] }
                    return if (c == null) uncategorizedLabel to UncategorizedAccent else c.name to categoryAccent(c)
                }
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp + LocalBottomBarInset.current),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (trimmed.isEmpty()) {
                        var lastLetter = ""
                        filtered.forEachIndexed { index, herb ->
                            val letter = firstLetter(herb.name)
                            if (letter != lastLetter) {
                                lastLetter = letter
                                item(key = "letter-$letter") {
                                    Text(
                                        letter,
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 22.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
                                    )
                                }
                            }
                            item(key = herb.id) {
                                val (label, color) = badgeFor(herb)
                                HerbCard(
                                    herb, herb.id in favoriteIds, { onHerbClick(herb) }, { onToggleFavorite(herb.id) },
                                    modifier = Modifier.animateItem().staggeredEntrance(index, stepMillis = 25L, maxDelayMillis = 200L),
                                    badge = label, badgeColor = color
                                )
                            }
                        }
                    } else {
                        items(matches, key = { "m-${it.id}" }) { herb ->
                            val (label, color) = badgeFor(herb)
                            HerbCard(herb, herb.id in favoriteIds, { onHerbClick(herb) }, { onToggleFavorite(herb.id) }, badge = label, badgeColor = color)
                        }
                        if (suggestions.isNotEmpty()) {
                            item(key = "suggestions-header") {
                                Text(
                                    text = suggestionsTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                                )
                            }
                            items(suggestions, key = { "s-${it.id}" }) { herb ->
                                val (label, color) = badgeFor(herb)
                                HerbCard(herb, herb.id in favoriteIds, { onHerbClick(herb) }, { onToggleFavorite(herb.id) }, badge = label, badgeColor = color, sharedImage = false)
                            }
                        }
                    }
                }
            }
        }
    }
}