package com.salman.herbalencyclopedia.ui.screens.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.ui.components.GlassIconButton
import com.salman.herbalencyclopedia.ui.components.GlassTopBar
import com.salman.herbalencyclopedia.ui.components.LiquidGlassSurface
import com.salman.herbalencyclopedia.ui.components.LocalGlassBackdrop
import com.salman.herbalencyclopedia.ui.util.tr
import kotlinx.coroutines.launch

private const val FILTER_ALL = "__all__"
private const val FILTER_NONE = "__none__"

private enum class AdminTab { HERBS, CATEGORIES }

private val FullSpan: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan) =
    { GridItemSpan(maxLineSpan) }

/**
 * Admin panel for herbs and categories.
 * - Summary cards, tabs (herbs / categories), search, category filter chips.
 * - Each herb row shows its category; each category row shows its herb count.
 * - Categories can be added, renamed and deleted here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminListScreen(
    herbs: List<Herb>,
    onBack: () -> Unit,
    onAddNew: () -> Unit,
    onEdit: (Herb) -> Unit,
    onDelete: (Herb) -> Unit,
    onTools: () -> Unit,
    categories: List<Category> = emptyList(),
    onAddCategory: (String, (Boolean, String?) -> Unit) -> Unit = { _, _ -> },
    onUpdateCategory: (String, String, (Boolean, String?) -> Unit) -> Unit = { _, _, _ -> },
    onDeleteCategory: (String, (Boolean, String?) -> Unit) -> Unit = { _, _ -> }
) {
    var pendingDelete by remember { mutableStateOf<Herb?>(null) }
    var pendingDeleteCategory by remember { mutableStateOf<Category?>(null) }
    var categoryDialogTarget by remember { mutableStateOf<Category?>(null) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(AdminTab.HERBS) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(FILTER_ALL) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val msgOpSuccess = tr("تمت العملية بنجاح")
    val msgOpError = tr("حدث خطأ، حاول مرة أخرى")
    fun notify(ok: Boolean, message: String?) {
        scope.launch { snackbarHostState.showSnackbar(message ?: if (ok) msgOpSuccess else msgOpError) }
    }

    val categoryById = remember(categories) { categories.associateBy { it.id } }
    val countByCategory = remember(herbs) { herbs.groupingBy { it.categoryId }.eachCount() }
    val uncategorizedCount = remember(herbs, categoryById) {
        herbs.count { it.categoryId == null || it.categoryId !in categoryById }
    }

    val visibleHerbs = remember(herbs, query, filter, categoryById) {
        val q = query.trim()
        herbs
            .asSequence()
            .filter { h ->
                when (filter) {
                    FILTER_ALL -> true
                    FILTER_NONE -> h.categoryId == null || h.categoryId !in categoryById
                    else -> h.categoryId == filter
                }
            }
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
            .sortedBy { it.name.trim() }
            .toList()
    }
    val visibleCategories = remember(categories, query) {
        val q = query.trim()
        categories
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
            .sortedBy { it.name.trim() }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            GlassTopBar(
                title = { Text(tr("لوحة تحكم الأدمن")) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("رجوع"))
                    }
                }
            )
        },
        floatingActionButton = {
            val container = lerp(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.primary,
                0.14f
            )
            LiquidGlassSurface(
                shape = RoundedCornerShape(30.dp),
                tint = container,
                glowColor = MaterialTheme.colorScheme.tertiary,
                borderAlpha = 0.16f,
                blurBubbles = false,
                backdrop = LocalGlassBackdrop.current,
                backdropTintAlphaTop = 0.74f,
                backdropTintAlphaBottom = 0.60f
            ) {
                Row(
                    modifier = Modifier.padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AdminBarAction(icon = Icons.Filled.Settings, label = tr("أدوات"), onClick = onTools)
                    if (tab == AdminTab.HERBS) {
                        AdminBarAction(icon = Icons.Filled.Add, label = tr("إضافة عشبة"), onClick = onAddNew)
                    } else {
                        AdminBarAction(
                            icon = Icons.Filled.Add,
                            label = tr("إضافة تصنيف"),
                            onClick = { categoryDialogTarget = null; showCategoryDialog = true }
                        )
                    }
                }
            }
        },
        floatingActionButtonPosition = FabPosition.Center
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 320.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(span = FullSpan) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard(Icons.Filled.Eco, herbs.size.toString(), tr("عشبة"), Modifier.weight(1f))
                    StatCard(Icons.Filled.Category, categories.size.toString(), tr("تصنيف"), Modifier.weight(1f))
                    if (uncategorizedCount > 0) {
                        StatCard(
                            Icons.Filled.Clear,
                            uncategorizedCount.toString(),
                            tr("بدون تصنيف"),
                            Modifier.weight(1f),
                            accent = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item(span = FullSpan) {
                val tabHerbs = tr("الأعشاب")
                val tabCategories = tr("التصنيفات")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = tab == AdminTab.HERBS,
                        onClick = { tab = AdminTab.HERBS; query = "" },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        label = { Text(tabHerbs) }
                    )
                    SegmentedButton(
                        selected = tab == AdminTab.CATEGORIES,
                        onClick = { tab = AdminTab.CATEGORIES; query = "" },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        label = { Text(tabCategories) }
                    )
                }
            }

            item(span = FullSpan) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    placeholder = {
                        Text(if (tab == AdminTab.HERBS) tr("ابحث عن عشبة") else tr("ابحث عن تصنيف"))
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = tr("مسح"))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (tab == AdminTab.HERBS) {
                item(span = FullSpan) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = filter == FILTER_ALL,
                                onClick = { filter = FILTER_ALL },
                                label = { Text("${tr("الكل")} (${herbs.size})") }
                            )
                        }
                        rowItems(categories.sortedBy { it.name.trim() }, key = { it.id }) { c ->
                            FilterChip(
                                selected = filter == c.id,
                                onClick = { filter = if (filter == c.id) FILTER_ALL else c.id },
                                label = { Text("${c.name} (${countByCategory[c.id] ?: 0})") }
                            )
                        }
                        if (uncategorizedCount > 0) {
                            item {
                                FilterChip(
                                    selected = filter == FILTER_NONE,
                                    onClick = { filter = if (filter == FILTER_NONE) FILTER_ALL else FILTER_NONE },
                                    label = { Text("${tr("بدون تصنيف")} ($uncategorizedCount)") }
                                )
                            }
                        }
                    }
                }

                if (visibleHerbs.isEmpty()) {
                    item(span = FullSpan) { EmptyState(tr("لا توجد نتائج")) }
                }
                items(visibleHerbs, key = { it.id }) { herb ->
                    val categoryName = categoryById[herb.categoryId]?.name
                    AdminRow(
                        title = herb.name,
                        subtitle = categoryName ?: tr("بدون تصنيف"),
                        subtitleIsWarning = categoryName == null,
                        onEdit = { onEdit(herb) },
                        onDelete = { pendingDelete = herb }
                    )
                }
            } else {
                if (visibleCategories.isEmpty()) {
                    item(span = FullSpan) { EmptyState(tr("لا توجد تصنيفات")) }
                }
                items(visibleCategories, key = { it.id }) { c ->
                    val count = countByCategory[c.id] ?: 0
                    AdminRow(
                        title = c.name,
                        subtitle = "$count ${tr("عشبة")}",
                        subtitleIsWarning = false,
                        onOpen = { filter = c.id; tab = AdminTab.HERBS; query = "" },
                        onEdit = { categoryDialogTarget = c; showCategoryDialog = true },
                        onDelete = { pendingDeleteCategory = c }
                    )
                }
            }
        }
    }

    pendingDelete?.let { herb ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(tr("حذف \"${herb.name}\"؟")) },
            text = { Text(tr("لا يمكن التراجع عن هذا الإجراء.")) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(herb)
                    pendingDelete = null
                }) { Text(tr("حذف"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(tr("إلغاء")) }
            }
        )
    }

    pendingDeleteCategory?.let { category ->
        val count = countByCategory[category.id] ?: 0
        AlertDialog(
            onDismissRequest = { pendingDeleteCategory = null },
            title = { Text(tr("حذف \"${category.name}\"؟")) },
            text = {
                Text(
                    if (count > 0) tr("يحتوي هذا التصنيف على $count عشبة. لا يمكن التراجع عن هذا الإجراء.")
                    else tr("لا يمكن التراجع عن هذا الإجراء.")
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteCategory(category.id) { ok, msg -> notify(ok, msg) }
                    if (filter == category.id) filter = FILTER_ALL
                    pendingDeleteCategory = null
                }) { Text(tr("حذف"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCategory = null }) { Text(tr("إلغاء")) }
            }
        )
    }

    if (showCategoryDialog) {
        val target = categoryDialogTarget
        var name by remember(target) { mutableStateOf(target?.name ?: "") }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text(if (target == null) tr("إضافة تصنيف") else tr("تعديل التصنيف")) },
            text = {
                AdminTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = tr("اسم التصنيف"),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val clean = name.trim()
                        if (target == null) onAddCategory(clean) { ok, msg -> notify(ok, msg) }
                        else onUpdateCategory(target.id, clean) { ok, msg -> notify(ok, msg) }
                        showCategoryDialog = false
                    }
                ) { Text(tr("حفظ")) }
            },
            dismissButton = {
                TextButton(onClick = { showCategoryDialog = false }) { Text(tr("إلغاء")) }
            }
        )
    }
}

@Composable
private fun StatCard(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AdminRow(
    title: String,
    subtitle: String,
    subtitleIsWarning: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpen: (() -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (subtitleIsWarning) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            GlassIconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = tr("تعديل"))
            }
            GlassIconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = tr("حذف"),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun EmptyState(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One icon + label action inside the floating glass bar of [AdminListScreen]. */
@Composable
private fun AdminBarAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
    }
}
