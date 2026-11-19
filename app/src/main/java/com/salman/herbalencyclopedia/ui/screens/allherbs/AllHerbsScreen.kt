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
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SearchOff
import com.salman.herbalencyclopedia.ui.theme.LocalAppColors
import com.salman.herbalencyclopedia.ui.theme.Radius
import com.salman.herbalencyclopedia.ui.theme.Spacing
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

    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var newestFirst by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val uiPrefs = remember { context.getSharedPreferences("herbs_ui", android.content.Context.MODE_PRIVATE) }
    var gridMode by remember { mutableStateOf(uiPrefs.getBoolean("grid", false)) }
    val ordered = remember(sorted, herbs, newestFirst) { if (newestFirst) herbs.reversed() else sorted }
    val filtered = remember(ordered, filterId, categoryById, favoritesOnly, favoriteIds) {
        val byCategory = when (filterId) {
            null -> ordered
            NONE_FILTER -> ordered.filter { it.categoryId.isNullOrBlank() || it.categoryId !in categoryById }
            else -> ordered.filter { it.categoryId == filterId }
        }
        if (favoritesOnly) byCategory.filter { it.id in favoriteIds } else byCategory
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
                    GlassIconButton(
                        onClick = {
                            gridMode = !gridMode
                            uiPrefs.edit().putBoolean("grid", gridMode).apply()
                        },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(
                            if (gridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                            contentDescription = if (gridMode) tr("عرض قائمة") else tr("عرض شبكي")
                        )
                    }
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
                val appColors = LocalAppColors.current
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null, tint = appColors.accent) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = tr("مسح البحث"))
                            }
                        }
                    },
                    placeholder = {
                        Text(if (pagerState.currentPage == TAB_ALL) tr("ابحث في الأعشاب") else tr("ابحث في التصنيفات"))
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(Radius.md),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = appColors.cardLow,
                        unfocusedContainerColor = appColors.cardLow,
                        unfocusedBorderColor = appColors.cardBorder,
                        focusedBorderColor = appColors.accent.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs)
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
                                onToggleFavorite = onToggleFavorite,
                                favoritesOnly = favoritesOnly,
                                onFavoritesOnly = { favoritesOnly = it },
                                newestFirst = newestFirst,
                                onNewestFirst = { newestFirst = it },
                                gridMode = gridMode,
                                onClearSearch = { query = "" }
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
            .background(LocalAppColors.current.cardLow)
    ) {
        val tabWidth = maxWidth / labels.size
        Box(
            Modifier
                .offset { IntOffset(((pagerState.currentPage + pagerState.currentPageOffsetFraction) * tabWidth.toPx()).roundToInt(), 0) }
                .width(tabWidth)
                .fillMaxHeight()
                .padding(4.dp)
                .clip(RoundedCornerShape(50))
                .background(LocalAppColors.current.accent.copy(alpha = 0.20f))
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
                        color = if (selected) LocalAppColors.current.accent else MaterialTheme.colorScheme.onSurfaceVariant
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

private sealed interface HerbEntry {
    val letter: String

    data class Header(override val letter: String) : HerbEntry

    data class Item(override val letter: String, val herb: Herb) : HerbEntry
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
    onToggleFavorite: (String) -> Unit,
    favoritesOnly: Boolean,
    onFavoritesOnly: (Boolean) -> Unit,
    newestFirst: Boolean,
    onNewestFirst: (Boolean) -> Unit,
    gridMode: Boolean,
    onClearSearch: () -> Unit
) {
    val appColors = LocalAppColors.current
    Column(Modifier.fillMaxSize()) {
        if (!herbsEmpty) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                item(key = "chip-all") {
                    AppChip(
                        label = tr("الكل"),
                        selected = filterId == null && !favoritesOnly && !newestFirst,
                        onClick = {
                            onFilter(null)
                            onFavoritesOnly(false)
                            onNewestFirst(false)
                        }
                    )
                }
                item(key = "chip-favorites") {
                    AppChip(
                        label = tr("المفضلة"),
                        selected = favoritesOnly,
                        icon = Icons.Filled.Favorite,
                        tint = appColors.danger,
                        onClick = { onFavoritesOnly(!favoritesOnly) }
                    )
                }
                item(key = "chip-newest") {
                    AppChip(
                        label = tr("الأحدث"),
                        selected = newestFirst,
                        icon = Icons.Filled.Schedule,
                        tint = appColors.warning,
                        onClick = { onNewestFirst(!newestFirst) }
                    )
                }
                items(categories, key = { "chip-${it.id}" }) { c ->
                    AppChip(
                        label = c.name,
                        selected = filterId == c.id,
                        icon = categoryIcon(c),
                        tint = categoryAccent(c),
                        onClick = { onFilter(if (filterId == c.id) null else c.id) }
                    )
                }
                if (uncategorizedCount > 0) {
                    item(key = "chip-none") {
                        AppChip(
                            label = uncategorizedLabel,
                            selected = filterId == NONE_FILTER,
                            tint = UncategorizedAccent,
                            onClick = { onFilter(if (filterId == NONE_FILTER) null else NONE_FILTER) }
                        )
                    }
                }
            }
        }
        fun badgeFor(h: Herb): Pair<String, androidx.compose.ui.graphics.Color> {
            val c = h.categoryId?.let { categoryById[it] }
            return if (c == null) uncategorizedLabel to UncategorizedAccent else c.name to categoryAccent(c)
        }
        when {
            herbsEmpty && trimmed.isEmpty() -> EmptyView(message = tr("لا توجد أعشاب"), modifier = Modifier.fillMaxSize())
            currentHitsLoading -> Box(Modifier.fillMaxSize())
            currentHitsEmpty -> EmptyState(
                title = tr("لا توجد نتائج"),
                message = tr("لا توجد نتائج لـ \"$trimmed\""),
                icon = Icons.Filled.SearchOff,
                actionLabel = tr("مسح البحث"),
                onAction = onClearSearch
            )
            trimmed.isEmpty() && filtered.isEmpty() && favoritesOnly -> EmptyState(
                title = tr("مفضلتك فارغة"),
                message = tr("اضغط على القلب في أي عشبة لتجدها هنا بسرعة"),
                icon = Icons.Filled.Favorite,
                actionLabel = tr("الكل"),
                onAction = { onFavoritesOnly(false) }
            )
            trimmed.isEmpty() && filtered.isEmpty() -> EmptyView(message = tr("لا توجد أعشاب في هذا التصنيف بعد"), modifier = Modifier.fillMaxSize())
            trimmed.isEmpty() -> BrowseHerbs(
                filtered = filtered,
                alphabetical = !newestFirst,
                gridMode = gridMode,
                favoriteIds = favoriteIds,
                badgeFor = { badgeFor(it) },
                onHerbClick = onHerbClick,
                onToggleFavorite = onToggleFavorite
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = Spacing.md, top = Spacing.xs, end = Spacing.md, bottom = Spacing.md + LocalBottomBarInset.current),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(matches, key = { "m-${it.id}" }, contentType = { "herb" }) { herb ->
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
                    items(suggestions, key = { "s-${it.id}" }, contentType = { "herb" }) { herb ->
                        val (label, color) = badgeFor(herb)
                        HerbCard(herb, herb.id in favoriteIds, { onHerbClick(herb) }, { onToggleFavorite(herb.id) }, badge = label, badgeColor = color, sharedImage = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseHerbs(
    filtered: List<Herb>,
    alphabetical: Boolean,
    gridMode: Boolean,
    favoriteIds: Set<String>,
    badgeFor: (Herb) -> Pair<String, androidx.compose.ui.graphics.Color>,
    onHerbClick: (Herb) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    val entries = remember(filtered, alphabetical) {
        buildList<HerbEntry> {
            var last = ""
            filtered.forEach { herb ->
                if (alphabetical) {
                    val letter = firstLetter(herb.name)
                    if (letter != last) {
                        last = letter
                        add(HerbEntry.Header(letter))
                    }
                    add(HerbEntry.Item(letter, herb))
                } else {
                    add(HerbEntry.Item("", herb))
                }
            }
        }
    }
    val letters = remember(entries) { entries.filterIsInstance<HerbEntry.Header>().map { it.letter } }
    val letterIndex = remember(entries) {
        val map = HashMap<String, Int>()
        entries.forEachIndexed { i, e -> if (e is HerbEntry.Header) map[e.letter] = i }
        map
    }
    val showIndex = alphabetical && letters.size >= 5 && filtered.size >= 12
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val currentLetter by remember(entries, gridMode) {
        derivedStateOf {
            val i = if (gridMode) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
            entries.getOrNull(i)?.letter.orEmpty()
        }
    }
    val endPadding = if (showIndex) Spacing.md + 22.dp else Spacing.md
    val bottomPadding = Spacing.md + LocalBottomBarInset.current

    Box(Modifier.fillMaxSize()) {
        if (gridMode) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.md, top = Spacing.xs, end = endPadding, bottom = bottomPadding),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                gridItems(
                    entries,
                    key = { e -> when (e) { is HerbEntry.Header -> "letter-${e.letter}"; is HerbEntry.Item -> e.herb.id } },
                    span = { e -> if (e is HerbEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
                    contentType = { e -> if (e is HerbEntry.Header) 0 else 1 }
                ) { entry ->
                    when (entry) {
                        is HerbEntry.Header -> LetterHeader(entry.letter)
                        is HerbEntry.Item -> {
                            val (label, color) = badgeFor(entry.herb)
                            HerbImageCard(
                                herb = entry.herb,
                                isFavorite = entry.herb.id in favoriteIds,
                                onClick = { onHerbClick(entry.herb) },
                                onToggleFavorite = { onToggleFavorite(entry.herb.id) },
                                modifier = Modifier.height(210.dp),
                                accent = color,
                                sharedImage = true,
                                badge = label
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.md, top = Spacing.xs, end = endPadding, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    entries,
                    key = { e -> when (e) { is HerbEntry.Header -> "letter-${e.letter}"; is HerbEntry.Item -> e.herb.id } },
                    contentType = { e -> if (e is HerbEntry.Header) 0 else 1 }
                ) { entry ->
                    when (entry) {
                        is HerbEntry.Header -> LetterHeader(entry.letter)
                        is HerbEntry.Item -> {
                            val (label, color) = badgeFor(entry.herb)
                            HerbCard(
                                entry.herb,
                                entry.herb.id in favoriteIds,
                                { onHerbClick(entry.herb) },
                                { onToggleFavorite(entry.herb.id) },
                                modifier = Modifier,
                                badge = label,
                                badgeColor = color
                            )
                        }
                    }
                }
            }
        }
        if (showIndex) {
            AlphabetIndex(
                letters = letters,
                current = currentLetter,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp, bottom = LocalBottomBarInset.current),
                onPick = { letter ->
                    letterIndex[letter]?.let { target ->
                        scope.launch {
                            if (gridMode) gridState.scrollToItem(target) else listState.scrollToItem(target)
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun LetterHeader(letter: String) {
    Text(
        letter,
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        color = LocalAppColors.current.accent,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
    )
}

@Composable
private fun AlphabetIndex(
    letters: List<String>,
    current: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    var heightPx by remember { mutableStateOf(1) }
    var lastPicked by remember { mutableStateOf("") }
    fun pick(y: Float) {
        if (letters.isEmpty()) return
        val index = ((y / heightPx.coerceAtLeast(1)) * letters.size).toInt().coerceIn(0, letters.size - 1)
        val letter = letters[index]
        if (letter != lastPicked) {
            lastPicked = letter
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onPick(letter)
        }
    }
    Column(
        modifier
            .width(20.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.cardLow.copy(alpha = 0.72f))
            .onSizeChanged { heightPx = it.height }
            .pointerInput(letters) {
                detectTapGestures { offset -> pick(offset.y) }
            }
            .pointerInput(letters) {
                detectVerticalDragGestures(
                    onDragStart = { offset -> pick(offset.y) },
                    onVerticalDrag = { change, _ -> pick(change.position.y) }
                )
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        letters.forEach { letter ->
            val selected = letter == current
            Text(
                letter,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) colors.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer {
                    val scale = if (selected) 1.35f else 1f
                    scaleX = scale
                    scaleY = scale
                }
            )
        }
    }
}
