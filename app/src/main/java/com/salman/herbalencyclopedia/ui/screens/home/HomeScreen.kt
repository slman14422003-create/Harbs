package com.salman.herbalencyclopedia.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Blender
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.salman.herbalencyclopedia.ui.util.tr
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.ui.components.*
import com.salman.herbalencyclopedia.ui.theme.entranceFade
import com.salman.herbalencyclopedia.ui.theme.staggeredEntrance
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Category
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.sp
import com.salman.herbalencyclopedia.ui.theme.HerbNameStyle
import com.salman.herbalencyclopedia.ui.theme.ScientificNameStyle
import java.util.Calendar

/**
 * تحية الشريط العلوي — كانت فترتين فقط (صباح/مساء) بجملة واحدة ثابتة لكل
 * فترة، فتتكرر حرفياً بلا أي تنوّع طوال نصف اليوم. الآن أربع فترات يومية
 * (صباح، ظهر/عصر، مساء، ليل) وبعدة صيغ لكل فترة تُختار عشوائياً — تُحسَب
 * مرة واحدة فقط لكل دخول للشاشة الرئيسية (انظر `remember` عند نقطة
 * الاستخدام بالأسفل) كي لا تتغيّر الجملة أثناء إعادة تركيب الواجهة نفسها
 * (كتبديل الثيم مثلاً) وتبدو وكأنها تُعاد عشوائياً بلا سبب. تحل هذه الدالة
 * محل الجملة التعريفية الثابتة القديمة ("معرفة موثوقة • تجربة هادئة •
 * تصميم حديث") التي كانت لا تتغيّر أبداً.
 */
private fun greetingForNow(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val options = when (hour) {
        in 4..9 -> listOf(
            "أهلاً بك، صباح الخير",
            "صباح الخير، يومك مليء بالنشاط",
            "صباح النور، أهلاً بعودتك",
            "أهلاً بك، بداية موفّقة ليومك"
        )
        in 10..16 -> listOf(
            "أهلاً بك، نهارك سعيد",
            "طاب نهارك، أهلاً بعودتك",
            "أهلاً بك، وقت رائع لاستكشاف الأعشاب",
            "نهارك مليء بالصحة والعافية"
        )
        in 17..20 -> listOf(
            "أهلاً بك، مساء الخير",
            "مساء النور، أهلاً بعودتك",
            "أهلاً بك، أمسية طيبة",
            "مساء الخير، وقت هادئ لتصفّح الموسوعة"
        )
        else -> listOf(
            "أهلاً بك، ليلة سعيدة",
            "طابت ليلتك، أهلاً بعودتك",
            "أهلاً بك، سهرة هادئة معك",
            "ليلتك طيبة، أهلاً بك من جديد"
        )
    }
    return options.random()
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
    onHerbClick: (Herb) -> Unit,
    onBrowseCategories: () -> Unit,
    onSearchClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onAdminClick: () -> Unit,
    onSemoClick: () -> Unit,
    onBlendsClick: () -> Unit,
    onSupportClick: () -> Unit = {}
) {
    val greeting = remember { greetingForNow() }
    val topBarScroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val herbOfDay = remember(herbs) {
        val pool = herbs.filter { !it.imageUrl.isNullOrBlank() }.ifEmpty { herbs }.sortedBy { it.id }
        if (pool.isEmpty()) null else {
            val c = Calendar.getInstance()
            pool[(c.get(Calendar.YEAR) * 366 + c.get(Calendar.DAY_OF_YEAR)) % pool.size]
        }
    }
    val categoryById = remember(categories) { categories.associateBy { it.id } }
    val recentFavorites = remember(herbs, favoriteIds) { herbs.filter { it.id in favoriteIds }.take(10) }
    val recentlyViewed = remember(herbs, recentIds) {
        val byId = herbs.associateBy { it.id }
        recentIds.mapNotNull { byId[it] }
    }
    Scaffold(
        modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            GlassTopBar(
                large = true,
                scrollBehavior = topBarScroll,
                navigationIcon = {
                    GlassIconButton(onClick = onSupportClick) {
                        Icon(Icons.Filled.SupportAgent, contentDescription = tr("الدعم الفني"))
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Spa, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                tr("موسوعة الأعشاب الطبية"),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                tr(greeting),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                },
                actions = {
                    if (isAdmin) {
                        GlassIconButton(onClick = onAdminClick, modifier = Modifier.padding(end = 4.dp)) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = tr("لوحة التحكم"))
                        }
                    }
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isLoading && herbs.isNotEmpty(),
            onRefresh = onRetry,
            modifier = Modifier.padding(padding).fillMaxSize()
        ) {
            when {
                isLoading && herbs.isEmpty() -> HomeSkeleton(Modifier.fillMaxSize())
                error != null && herbs.isEmpty() -> ErrorView(error, onRetry, Modifier.fillMaxSize())
                herbs.isEmpty() -> EmptyView(tr("لا توجد أعشاب"), Modifier.fillMaxSize())
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp + LocalBottomBarInset.current),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "quick") {
                        Row(
                            Modifier.fillMaxWidth().entranceFade(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickAction(Modifier.weight(1f), Icons.Filled.Search, tr("بحث"), onSearchClick)
                            QuickAction(Modifier.weight(1.35f), Icons.Filled.AutoAwesome, tr("سيمو"), onSemoClick, highlighted = true)
                            QuickAction(Modifier.weight(1f), Icons.Filled.Blender, tr("الخلطات"), onBlendsClick)
                        }
                    }
                    herbOfDay?.let { herb ->
                        item(key = "hotd") {
                            HerbOfTheDayCard(
                                herb = herb,
                                accent = herb.categoryId?.let { categoryById[it] }?.let { categoryAccent(it) }
                                    ?: MaterialTheme.colorScheme.primary,
                                onClick = { onHerbClick(herb) },
                                modifier = Modifier.entranceFade(60L)
                            )
                        }
                    }
                    item(key = "browse") {
                        BrowseCategoriesRow(count = categories.size, onClick = onBrowseCategories)
                    }
                    if (recentFavorites.isNotEmpty()) {
                        item(key = "fav-title") {
                            SectionHeader(tr("المفضلة الأخيرة"), tr("عرض الكل"), onFavoritesClick)
                        }
                        item(key = "fav-row") {
                            HerbRow(recentFavorites, categoryById, onHerbClick)
                        }
                    }
                    if (recentlyViewed.isNotEmpty()) {
                        item(key = "recent-title") { SectionHeader(tr("شوهدت مؤخراً")) }
                        item(key = "recent-row") { HerbRow(recentlyViewed, categoryById, onHerbClick) }
                    }
                    if (recentFavorites.isEmpty() && recentlyViewed.isEmpty()) {
                        item(key = "start") {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                PlantIllustration(size = 96.dp)
                                Spacer(Modifier.height(8.dp))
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
private fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun HerbRow(herbs: List<Herb>, categoryById: Map<String, Category>, onHerbClick: (Herb) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(herbs, key = { it.id }) { herb ->
            HerbImageCard(
                herb = herb,
                isFavorite = false,
                onClick = { onHerbClick(herb) },
                onToggleFavorite = null,
                modifier = Modifier.width(150.dp).height(190.dp),
                accent = herb.categoryId?.let { categoryById[it] }?.let { categoryAccent(it) }
                    ?: MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseCategoriesRow(count: Int, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Category, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text(tr("تصفّح التصنيفات"), style = MaterialTheme.typography.titleMedium)
                Text(
                    "$count " + tr("تصنيف"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HerbOfTheDayCard(herb: Herb, accent: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    val eco = !com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode.current.isHighQuality
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .then(if (eco) Modifier else Modifier.shadow(8.dp, shape, ambientColor = accent.copy(alpha = 0.4f), spotColor = accent.copy(alpha = 0.4f)))
    ) {
        Box(Modifier.fillMaxSize()) {
            HerbImageFill(herb.imageUrl, accent, Modifier.herbSharedImage(herb.id))
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0.25f to Color.Transparent, 1f to Color(0xF20F1A0B))
                )
            )
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.tertiary)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(tr("عشبة اليوم"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onTertiary, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                Text(herb.name, style = HerbNameStyle.copy(fontSize = 32.sp, lineHeight = 42.sp), color = Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (herb.scientificName.isNotBlank()) {
                    Text(herb.scientificName, style = ScientificNameStyle, color = Color.White.copy(alpha = 0.75f))
                }
            }
        }
    }
}

@Composable
private fun QuickAction(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false
) {
    // نفس نابض الضغط الموحّد المستخدم بأزرار الزجاج (GlassButton) — تصغير
    // خفيف فوري عند الضغط ثم عودة نابضة، بتكلفة منخفضة جداً (قيمة واحدة
    // متحركة فقط عند تغيّر حالة الضغط الفعلية، وليست حركة مستمرة)، تُبقي
    // هذه البطاقات متّسقة الإحساس مع بقية عناصر التطبيق القابلة للنقر.
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressScale by com.salman.herbalencyclopedia.ui.theme.rememberPressScale(interactionSource)
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .height(54.dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale },
        shape = RoundedCornerShape(18.dp),
        // سيمو هو الإجراء المميّز بالصفحة: تدرّج بلوني الهوية ونص فوقه
        // بدل ثلاث بطاقات متطابقة تماماً لا يُعرف أيّها الأهم.
        color = if (highlighted) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = if (highlighted) 0.dp else 2.dp
    ) {
        Row(
            // كان padding أفقي 16.dp مع Spacer عرضه 8.dp يترك مساحة ضيقة
            // جداً أمام النص داخل عنصر بعرض ١/٣ الشاشة فقط (ثلاث بطاقات
            // متجاورة بوزن متساوٍ) — تكفي لكلمة قصيرة مثل "بحث" أو "سيمو"
            // لكن ليس لكلمة أطول مثل "الخلطات"، فكانت تلتف لسطر ثانٍ ثم
            // تُقصّ داخل الارتفاع الثابت 54.dp فيظهر السطر الثاني (الحرف
            // الأخير) وحده مقطوعاً. تقليل الحشو والفراغ بينهما يمنح النص
            // مساحة إضافية كافية، و maxLines/overflow يبقيان كشبكة أمان
            // نهائية تمنع تكرار المشكلة مع أي تسمية أطول مستقبلاً.
            Modifier
                .fillMaxSize()
                .then(
                    if (highlighted) Modifier.background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.primary, Color.Black, 0.22f)
                            )
                        )
                    ) else Modifier
                )
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimary else Color.Unspecified,
                fontWeight = if (highlighted) FontWeight.Bold else null,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                softWrap = false,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}
