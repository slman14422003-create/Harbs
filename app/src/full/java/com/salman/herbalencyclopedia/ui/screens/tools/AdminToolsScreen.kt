package com.salman.herbalencyclopedia.ui.screens.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import com.salman.herbalencyclopedia.ui.components.GlassIconButton
import com.salman.herbalencyclopedia.ui.components.GlassTopBar
import com.salman.herbalencyclopedia.ui.components.GlassSurface
import com.salman.herbalencyclopedia.ui.components.GlassScreenHeader
import com.salman.herbalencyclopedia.ui.components.PressableCard
import com.salman.herbalencyclopedia.ui.theme.LocalAppColors
import com.salman.herbalencyclopedia.ui.theme.Radius
import com.salman.herbalencyclopedia.ui.theme.Spacing
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.data.ai.AiConfig
import com.salman.herbalencyclopedia.data.ai.DictionaryLexicon
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.TrainedExample
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.remote.FetchDiagnostics
import com.salman.herbalencyclopedia.data.remote.FetchLog
import com.salman.herbalencyclopedia.data.model.UnansweredQuestion
import com.salman.herbalencyclopedia.data.model.WebHerb
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.salman.herbalencyclopedia.ui.util.tr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminToolsScreen(
    categories: List<Category>,
    herbs: List<Herb>,
    blends: List<com.salman.herbalencyclopedia.data.model.Blend> = emptyList(),
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAddCategory: (String, (Boolean, String?) -> Unit) -> Unit,
    onUpdateCategory: (String, String, (Boolean, String?) -> Unit) -> Unit = { _, _, _ -> },
    onDeleteCategory: (String, (Boolean, String?) -> Unit) -> Unit,
    onDeleteAllHerbs: ((Boolean, String?) -> Unit) -> Unit,
    onDeleteAllData: ((Boolean, String?) -> Unit) -> Unit,
    onTestConnection: ((Boolean, String?) -> Unit) -> Unit,
    onClearFavorites: () -> Unit,
    onRestoreBackup: (String, (Boolean, String?) -> Unit) -> Unit,
    onMigrateImages: ((Boolean, String?) -> Unit) -> Unit = {},

    aiSimilarityThreshold: Float = AiConfig.defaultSimilarityThreshold.toFloat(),
    aiSearchThreshold: Float = AiConfig.defaultSearchThreshold.toFloat(),
    aiExtraStopWords: Set<String> = emptySet(),
    onSetAiSimilarityThreshold: (Float) -> Unit = {},
    onSetAiSearchThreshold: (Float) -> Unit = {},
    onSetAiExtraStopWords: (Set<String>) -> Unit = {},
    onResetAiSettings: () -> Unit = {},

    onOpenTrainedCases: () -> Unit = {},
    onOpenSemoLearning: () -> Unit = {},
    onOpenSemoWeb: () -> Unit = {},

    deviceStatsLoading: Boolean = false,
    deviceStatsTotal: Long? = null,
    deviceStatsActive7d: Long? = null,
    deviceStatsError: String? = null,
    onRefreshDeviceStats: () -> Unit = {},

    deviceGrowthLoading: Boolean = false,
    deviceGrowth: List<Pair<String, Int>> = emptyList(),
    deviceGrowthError: String? = null,
    onRefreshDeviceGrowth: () -> Unit = {},

    crashLogsLoading: Boolean = false,
    crashLogs: List<com.salman.herbalencyclopedia.data.repository.CrashLog> = emptyList(),
    crashLogsError: String? = null,
    onRefreshCrashLogs: () -> Unit = {},
    onClearCrashLogs: ((Boolean, String?) -> Unit) -> Unit = { _ -> },

    maintenanceEnabled: Boolean = false,
    maintenanceMessage: String = "",
    onSaveMaintenanceConfig: (Boolean, String, (Boolean, String?) -> Unit) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val msgOpSuccess = tr("تمت العملية بنجاح")
    val msgOpError = tr("حدث خطأ، حاول مرة أخرى")
    val msgBackupRestored = tr("تمت استعادة النسخة الاحتياطية")
    val msgFileReadFailed = tr("تعذّرت قراءة الملف المحدد")
    val msgCategoryAdded = tr("تمت إضافة التصنيف")
    val msgLinkCopied = tr("تم نسخ الرابط")
    val msgFavoritesCleared = tr("تم تنظيف المفضلة")
    val msgAiReset = tr("تمت إعادة ضبط إعدادات المساعد الذكي")
    val msgAllHerbsDeleted = tr("تم حذف جميع الأعشاب")
    val msgAllDataDeleted = tr("تم حذف جميع البيانات")
    val msgCategoryDeleted = tr("تم حذف التصنيف")
    val msgCategoryUpdated = tr("تم تعديل التصنيف")
    val msgDataRefreshing = tr("جاري تحديث البيانات")
    val msgFetchLogCopied = tr("تم نسخ السجل")
    val strBackupTitle = tr("نسخة موسوعة الأعشاب")
    val strAppShareText = tr("موسوعة الأعشاب الطبية")
    val strShareChooserTitle = tr("مشاركة")

    fun notify(ok: Boolean, message: String?) {
        scope.launch {
            snackbarHostState.showSnackbar(
                message ?: if (ok) msgOpSuccess else msgOpError
            )
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val json = uri?.let { runCatching { context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() } }.getOrNull() }
        if (json != null) {
            onRestoreBackup(json) { ok, msg -> notify(ok, msg ?: if (ok) msgBackupRestored else null) }
        } else {
            notify(false, msgFileReadFailed)
        }
    }
    val fetchEntries by FetchLog.entries.collectAsState()
    var storageLoading by remember { mutableStateOf(false) }
    var storageStep by remember { mutableStateOf("") }
    var storageReport by remember { mutableStateOf<com.salman.herbalencyclopedia.data.remote.StorageUsage.Report?>(null) }
    fun measureStorage() {
        if (storageLoading) return
        storageLoading = true
        scope.launch {
            try {
                storageReport = com.salman.herbalencyclopedia.data.remote.StorageUsage.measure(context) { storageStep = it }
            } finally {
                storageLoading = false
            }
        }
    }
    var checking by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FetchLog.load(context) }
    }
    fun runFetchCheck(kind: String) {
        if (checking != null) return
        checking = kind
        scope.launch {
            val result = try {
                FetchDiagnostics.checkFirebase(context)
            } finally {
                checking = null
            }
            notify(result.ok, result.summary)
        }
    }
    LaunchedEffect(Unit) {
        onRefreshDeviceStats()
        onRefreshDeviceGrowth()
        onRefreshCrashLogs()
    }
    var categoryName by remember { mutableStateOf("") }
    var confirmAction by remember { mutableStateOf<String?>(null) }

    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var editingCategoryName by remember { mutableStateOf("") }
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = { GlassScreenHeader(title = tr("أدوات الإدارة"), onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize(), contentPadding = PaddingValues(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = Spacing.lg + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            item { AdminSectionHeader(tr("إحصائيات الاستخدام")) }
            item {
                StorageUsageCard(
                    loading = storageLoading,
                    step = storageStep,
                    report = storageReport,
                    onMeasure = { measureStorage() }
                )
            }
            item {
                DeviceStatsCard(
                    loading = deviceStatsLoading,
                    total = deviceStatsTotal,
                    active7d = deviceStatsActive7d,
                    newInPeriod = if (deviceGrowth.isEmpty()) null else deviceGrowth.sumOf { it.second }.toLong(),
                    error = deviceStatsError,
                    onRefresh = { onRefreshDeviceStats(); onRefreshDeviceGrowth() }
                )
            }
            item {
                DeviceGrowthCard(
                    loading = deviceGrowthLoading,
                    data = deviceGrowth,
                    error = deviceGrowthError,
                    onRefresh = onRefreshDeviceGrowth
                )
            }
            item { AdminSectionHeader(tr("معلومات هذا البناء")) }
            item { BuildInfoCard() }
            item { AdminSectionHeader(tr("وضع الصيانة")) }
            item {
                MaintenanceModeCard(
                    enabled = maintenanceEnabled,
                    message = maintenanceMessage,
                    onSave = onSaveMaintenanceConfig,
                    notify = { ok, msg -> notify(ok, msg) }
                )
            }
            item { AdminSectionHeader(tr("سجل الأعطال")) }
            item {
                CrashLogsCard(
                    loading = crashLogsLoading,
                    logs = crashLogs,
                    error = crashLogsError,
                    onRefresh = onRefreshCrashLogs,
                    onClear = { onClearCrashLogs { ok, msg -> notify(ok, msg) } }
                )
            }
            item { AdminSectionHeader(tr("الصيانة والمزامنة")) }
            item { AdminButton(Icons.Filled.Sync, "تحديث البيانات", "جلب أحدث نسخة من Firestore", { onRefresh(); notify(true, msgDataRefreshing) }) }
            item { AdminButton(Icons.Filled.NetworkCheck, "اختبار الاتصال", "التحقق من الوصول إلى البيانات", { onTestConnection { ok, msg -> notify(ok, msg) } }) }
            item { AdminButton(Icons.Filled.Backup, "نسخة احتياطية", "مشاركة JSON تشمل الأعشاب والتصنيفات", { shareFile(context, "harbs-backup.json", "application/json", backupJson(categories, herbs, blends), strBackupTitle) }) }
            item { AdminButton(Icons.Filled.Sync, "نقل الصور إلى الرفع الخارجي", "نقل الصور المضمّنة داخل Firestore إلى GitHub لتخفيف المزامنة", { notify(true, "…"); onMigrateImages { ok, msg -> notify(ok, msg ?: "") } }) }
            item { AdminButton(Icons.Filled.Restore, "استعادة نسخة", "استيراد JSON إلى Firestore", { restoreLauncher.launch(arrayOf("application/json", "text/plain")) }) }
            item { AdminButton(Icons.Filled.TableChart, "تصدير CSV", "تصدير جميع الأعشاب كملف نصي CSV", { shareFile(context, "herbs.csv", "text/csv", csvText(herbs), "herbs.csv") }) }
            item { AdminButton(Icons.Filled.Share, "مشاركة التطبيق", "فتح مشاركة النظام", { shareApp(context, strAppShareText, strShareChooserTitle) }) }
            item { AdminButton(Icons.Filled.Link, "نسخ رابط التطبيق", "نسخ رابط المشروع إلى الحافظة", { context.getSystemService(Context.CLIPBOARD_SERVICE).let { (it as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("app", "https://github.com/")); }; notify(true, msgLinkCopied) }) }
            item { AdminSectionHeader(tr("فحص الجلب والسجل")) }
            item { AdminButton(Icons.Filled.NetworkCheck, "فحص فايربيس", "اختبار الدخول والقراءة من الخادم وعدد المستندات", { runFetchCheck("firebase") }) }
            if (checking != null) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("جارٍ الفحص..."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                FetchLogCard(
                    entries = fetchEntries,
                    onCopy = {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                            .setPrimaryClip(android.content.ClipData.newPlainText("fetch-log", FetchLog.asText()))
                        notify(true, msgFetchLogCopied)
                    },
                    onClear = { FetchLog.clear(context) }
                )
            }
            item { AdminSectionHeader(tr("التصنيفات")) }
            item {
                OutlinedTextField(
                    categoryName, { categoryName = it }, label = { Text(tr("اسم تصنيف جديد")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        TextButton(enabled = categoryName.isNotBlank(), onClick = {
                            val name = categoryName.trim()
                            onAddCategory(name) { ok, msg -> notify(ok, msg ?: if (ok) msgCategoryAdded else null) }
                            categoryName = ""
                        }) { Text(tr("إضافة")) }
                    }
                )
            }
            items(categories, key = { it.id }) { c ->
                AdminCard {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        headlineContent = { Text(c.name) },
                        supportingContent = { Text(tr("${herbs.count { it.categoryId == c.id }} عشبة")) },
                        trailingContent = {
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                GlassIconButton(onClick = { editingCategory = c; editingCategoryName = c.name }) {
                                    Icon(Icons.Filled.Edit, tr("تعديل"))
                                }
                                GlassIconButton(onClick = { confirmAction = "category:${c.id}" }) {
                                    Icon(Icons.Filled.Delete, tr("حذف"), tint = LocalAppColors.current.danger)
                                }
                            }
                        }
                    )
                }
            }
            item { AdminSectionHeader(tr("إجراءات خطرة")) }
            item { AdminButton(Icons.Filled.DeleteSweep, "مسح جميع الأعشاب", "حذف كل الأعشاب من Firestore", { confirmAction = "herbs" }, danger = true) }
            item { AdminButton(Icons.Filled.DeleteForever, "حذف كل البيانات", "حذف الأعشاب والتصنيفات", { confirmAction = "all" }, danger = true) }
            item { AdminButton(Icons.Filled.CleaningServices, "تنظيف المفضلة", "حذف المفضلة المحلية", { onClearFavorites(); notify(true, msgFavoritesCleared) }) }
            item {
                AiAssistantDevTools(
                    herbs = herbs,
                    similarityThreshold = aiSimilarityThreshold,
                    searchThreshold = aiSearchThreshold,
                    extraStopWords = aiExtraStopWords,
                    onSimilarityChange = onSetAiSimilarityThreshold,
                    onSearchThresholdChange = onSetAiSearchThreshold,
                    onExtraStopWordsChange = onSetAiExtraStopWords,
                    onReset = { onResetAiSettings(); notify(true, msgAiReset) }
                )
            }
            item { AdminButton(Icons.Filled.School, "الحالات المدرَّبة", "مرادفات وحالات (سؤال ← رد) يعلّمها المطوّر لسيمو يدوياً", onOpenTrainedCases) }
            item { AdminButton(Icons.Filled.AutoAwesome, "تعلّم سيمو الذاتي", "مراجعة الحالات التي جمعها سيمو تلقائياً من تقييمات المستخدمين", onOpenSemoLearning) }
        }
    }
    confirmAction?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(tr("تأكيد العملية")) },
            text = { Text(tr("هذا الإجراء لا يمكن التراجع عنه. هل تريد المتابعة؟")) },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        action == "herbs" -> onDeleteAllHerbs { ok, msg -> notify(ok, msg ?: if (ok) msgAllHerbsDeleted else null) }
                        action == "all" -> onDeleteAllData { ok, msg -> notify(ok, msg ?: if (ok) msgAllDataDeleted else null) }
                        action.startsWith("category:") -> onDeleteCategory(action.substringAfter(':')) { ok, msg -> notify(ok, msg ?: if (ok) msgCategoryDeleted else null) }
                    }
                    confirmAction = null
                }) { Text(tr("متابعة"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmAction = null }) { Text(tr("إلغاء")) } }
        )
    }
    editingCategory?.let { category ->
        AlertDialog(
            onDismissRequest = { editingCategory = null },
            title = { Text(tr("تعديل التصنيف")) },
            text = {
                OutlinedTextField(
                    value = editingCategoryName,
                    onValueChange = { editingCategoryName = it },
                    label = { Text(tr("اسم التصنيف")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = editingCategoryName.isNotBlank(),
                    onClick = {
                        val newName = editingCategoryName.trim()
                        onUpdateCategory(category.id, newName) { ok, msg -> notify(ok, msg ?: if (ok) msgCategoryUpdated else null) }
                        editingCategory = null
                    }
                ) { Text(tr("حفظ")) }
            },
            dismissButton = { TextButton(onClick = { editingCategory = null }) { Text(tr("إلغاء")) } }
        )
    }
}

@Composable private fun AdminButton(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit, danger: Boolean = false) {
    val colors = LocalAppColors.current
    val tint = if (danger) colors.danger else colors.accent
    PressableCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(Radius.md)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
            Column(Modifier.weight(1f)) {
                Text(tr(title), style = MaterialTheme.typography.titleSmall, color = if (danger) colors.danger else MaterialTheme.colorScheme.onSurface)
                Text(tr(subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AdminCard(content: @Composable ColumnScope.() -> Unit) {
    GlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(Radius.md)) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun AdminSectionHeader(title: String) {
    Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 18.dp).clip(RoundedCornerShape(2.dp)).background(LocalAppColors.current.accent))
        Spacer(Modifier.width(Spacing.xs))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    }
}

@Composable
private fun KpiTile(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    value: String,
    label: String
) {
    GlassSurface(modifier, RoundedCornerShape(Radius.md), elevated = true) {
        Column(Modifier.fillMaxWidth().padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(java.util.Locale.US, "%.2f MB", mb)
    return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
}

@Composable
private fun StorageUsageCard(
    loading: Boolean,
    step: String,
    report: com.salman.herbalencyclopedia.data.remote.StorageUsage.Report?,
    onMeasure: () -> Unit
) {
    val colors = LocalAppColors.current
    AdminCard {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("مساحة تخزين فايربيس"), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text(
                        if (loading) step else tr("حجم المستندات الفعلي في Firestore محسوباً من الخادم"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                } else {
                    GlassIconButton(onClick = onMeasure) {
                        Icon(Icons.Filled.Refresh, contentDescription = tr("قياس"))
                    }
                }
            }
            if (report != null) {
                val quota = com.salman.herbalencyclopedia.data.remote.StorageUsage.FREE_QUOTA_BYTES
                val fraction = (report.totalBytes.toFloat() / quota).coerceIn(0f, 1f)
                Text(
                    formatBytes(report.totalBytes) + " / " + formatBytes(quota),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                Text(
                    String.format(java.util.Locale.US, "%.2f%%", report.totalBytes * 100.0 / quota) + " " + tr("من الحصة المجانية"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                report.collections.filter { it.docs > 0 || it.error != null }.sortedByDescending { it.bytes }.forEach { c ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name + " · " + c.docs, style = MaterialTheme.typography.bodyMedium)
                            if (c.inlineImageBytes > 0) {
                                Text(
                                    tr("صور مضمّنة") + ": " + formatBytes(c.inlineImageBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (c.error != null) Text(c.error, style = MaterialTheme.typography.labelSmall, color = colors.danger)
                        }
                        Text((if (c.estimated) "≈ " else "") + formatBytes(c.bytes), style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    }
                }
                Text(
                    tr("كاش Firestore على هذا الجهاز") + ": " + formatBytes(report.localFirestoreBytes) + " · " + tr("كاش الصور") + ": " + formatBytes(report.imageCacheBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    tr("القياس يقرأ المستندات من الخادم فيُحتسب كقراءات Firestore، والمجموعات الكبيرة تُقدَّر بعينة (≈)"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (!loading) {
                Text(
                    tr("اضغط تحديث لقياس المساحة"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DeviceStatsCard(
    loading: Boolean,
    total: Long?,
    active7d: Long?,
    newInPeriod: Long?,
    error: String?,
    onRefresh: () -> Unit
) {
    val colors = LocalAppColors.current
    AdminCard {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("عدد الأجهزة"), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text(
                        tr("أجهزة النسخة العامة (public) فقط"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                } else {
                    GlassIconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = tr("تحديث"))
                    }
                }
            }
            if (error != null) {
                Text(error, color = colors.danger, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                KpiTile(Modifier.weight(1f), Icons.Filled.PhoneAndroid, colors.accent, total?.toString() ?: "—", tr("إجمالي الأجهزة"))
                KpiTile(Modifier.weight(1f), Icons.Filled.Bolt, colors.warning, active7d?.toString() ?: "—", tr("نشط آخر 7 أيام"))
                KpiTile(Modifier.weight(1f), Icons.Filled.PersonAdd, colors.simoStart, newInPeriod?.toString() ?: "—", tr("جديد آخر 14 يوم"))
            }
        }
    }
}

@Composable
private fun DeviceGrowthCard(
    loading: Boolean,
    data: List<Pair<String, Int>>,
    error: String?,
    onRefresh: () -> Unit
) {
    AdminCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.TrendingUp, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(tr("نمو الأجهزة (آخر 14 يوم)"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    GlassIconButton(onClick = onRefresh, size = 32.dp) {
                        Icon(Icons.Filled.Refresh, contentDescription = tr("تحديث"), modifier = Modifier.size(18.dp))
                    }
                }
            }
            when {
                error != null -> Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                data.isEmpty() -> Text(tr("اضغط تحديث لعرض بيانات النمو"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    val maxCount = (data.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                    val barColor = LocalAppColors.current.accent
                    val trackColor = LocalAppColors.current.cardBorder
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier.fillMaxWidth().height(120.dp)
                    ) {
                        val barSpacing = 6.dp.toPx()
                        val barWidth = (size.width - barSpacing * (data.size - 1)) / data.size
                        val radius = androidx.compose.ui.geometry.CornerRadius(barWidth / 3f, barWidth / 3f)
                        data.forEachIndexed { index, (_, count) ->
                            val x = index * (barWidth + barSpacing)
                            drawRoundRect(
                                color = trackColor,
                                topLeft = androidx.compose.ui.geometry.Offset(x, 0f),
                                size = androidx.compose.ui.geometry.Size(barWidth, size.height),
                                cornerRadius = radius
                            )
                            val barHeight = if (count == 0) 0f else (size.height * (count.toFloat() / maxCount)).coerceAtLeast(barWidth / 2f)
                            if (barHeight > 0f) {
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = androidx.compose.ui.geometry.Offset(x, size.height - barHeight),
                                    size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                                    cornerRadius = radius
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(data.first().first.takeLast(5), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(data.last().first.takeLast(5), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        tr("إجمالي الأجهزة الجديدة بهذه الفترة: ${data.sumOf { it.second }}"),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun BuildInfoCard() {
    val buildDate = remember {
        val t = com.salman.herbalencyclopedia.BuildConfig.BUILD_TIME_MILLIS
        if (t <= 0L) "local build" else java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
            .format(java.util.Date(t))
    }
    AdminCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    tr("النسخة ${com.salman.herbalencyclopedia.BuildConfig.VERSION_NAME} (${com.salman.herbalencyclopedia.BuildConfig.VERSION_CODE}) · ${com.salman.herbalencyclopedia.BuildConfig.FLAVOR}"),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Text(tr("تاريخ هذا البناء: $buildDate"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MaintenanceModeCard(
    enabled: Boolean,
    message: String,
    onSave: (Boolean, String, (Boolean, String?) -> Unit) -> Unit,
    notify: (Boolean, String?) -> Unit
) {
    val colors = LocalAppColors.current
    var draftEnabled by remember(enabled) { mutableStateOf(enabled) }
    var draftMessage by remember(message) { mutableStateOf(message) }
    var saving by remember { mutableStateOf(false) }
    val msgSaved = tr("تم حفظ إعدادات الصيانة")
    val dirty = draftEnabled != enabled || draftMessage.trim() != message.trim()
    val tone by androidx.compose.animation.animateColorAsState(
        if (draftEnabled) colors.warning else colors.accent,
        label = "maintenanceTone"
    )
    val shape = RoundedCornerShape(Radius.md)
    GlassSurface(
        Modifier.fillMaxWidth(),
        shape,
        borderColor = tone.copy(alpha = if (draftEnabled) 0.55f else 0.20f)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(tone.copy(alpha = if (draftEnabled) 0.16f else 0.04f), androidx.compose.ui.graphics.Color.Transparent)
                    )
                )
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(tone.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Construction, null, tint = tone, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(Spacing.sm))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("تفعيل وضع الصيانة (نسخة public فقط)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                    )
                    Text(
                        if (draftEnabled) tr("فعّال: المستخدمون يرون رسالة الصيانة الآن") else tr("متوقف: التطبيق يعمل بشكل طبيعي"),
                        style = MaterialTheme.typography.bodySmall,
                        color = tone
                    )
                }
                Switch(
                    checked = draftEnabled,
                    onCheckedChange = { draftEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = tone,
                        checkedThumbColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
            Text(
                tr("عند التفعيل تُحجب نسخة المستخدم العادي كاملة برسالة أدناه؛ نسخة الأدمن (هذه) تبقى تعمل دوماً."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = draftEnabled,
                enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(
                        value = draftMessage,
                        onValueChange = { draftMessage = it },
                        label = { Text(tr("رسالة الصيانة")) },
                        placeholder = { Text(tr("نعمل على تحسين التطبيق حالياً، عودوا خلال وقت قصير.")) },
                        minLines = 2,
                        shape = RoundedCornerShape(Radius.sm),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        tr("معاينة ما سيراه المستخدم"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.sm))
                            .background(tone.copy(alpha = 0.10f))
                            .padding(Spacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Construction, null, tint = tone, modifier = Modifier.size(32.dp))
                        Text(
                            draftMessage.ifBlank { tr("نعمل على تحسين التطبيق حالياً، عودوا خلال وقت قصير.") },
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
            Button(
                enabled = !saving && dirty,
                onClick = {
                    saving = true
                    onSave(draftEnabled, draftMessage.trim()) { ok, msg ->
                        saving = false
                        notify(ok, msg ?: if (ok) msgSaved else null)
                    }
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = tone, contentColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.surface)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    if (saving) tr("جارٍ الحفظ...") else tr("حفظ التغييرات"),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun FetchLogCard(
    entries: List<FetchLog.Entry>,
    onCopy: () -> Unit,
    onClear: () -> Unit
) {
    val formatter = remember { java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US) }
    var visible by remember { mutableStateOf(20) }
    AdminCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(tr("سجل الجلب (${entries.size})"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            }
            if (entries.isEmpty()) {
                Text(
                    tr("لا يوجد سجل بعد، شغّل أحد الفحوصات أو حدّث البيانات"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    entries.take(visible).forEach { entry ->
                        val sourceLabel = when (entry.source) {
                            FetchLog.Source.GITHUB -> "GitHub"
                            FetchLog.Source.FIREBASE -> "Firebase"
                            FetchLog.Source.COMPARE -> tr("مقارنة")
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (entry.ok) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                            }
                        ) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    (if (entry.ok) "✓ " else "✗ ") + entry.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                                )
                                androidx.compose.foundation.text.selection.SelectionContainer {
                                    Text(entry.detail, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    formatter.format(java.util.Date(entry.time)) + " · " + sourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onCopy) { Text(tr("نسخ السجل")) }
                    TextButton(onClick = onClear) { Text(tr("مسح السجل"), color = MaterialTheme.colorScheme.error) }
                    if (entries.size > visible) {
                        TextButton(onClick = { visible += 20 }) { Text(tr("عرض المزيد")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CrashLogsCard(
    loading: Boolean,
    logs: List<com.salman.herbalencyclopedia.data.repository.CrashLog>,
    error: String?,
    onRefresh: () -> Unit,
    onClear: () -> Unit
) {
    val dateFormatter = remember { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US) }
    AdminCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.BugReport, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(tr("آخر الأعطال (${logs.size})"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    GlassIconButton(onClick = onRefresh, size = 32.dp) {
                        Icon(Icons.Filled.Refresh, contentDescription = tr("تحديث"), modifier = Modifier.size(18.dp))
                    }
                }
            }
            when {
                error != null -> Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                logs.isEmpty() -> Text(tr("لا توجد أعطال مسجَّلة — اضغط تحديث لجلب آخر السجل"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        logs.forEach { log ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(
                                        log.message.ifBlank { tr("(بلا رسالة)") },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                                    )
                                    Text(
                                        "v${log.versionName} (${log.versionCode}) · ${log.flavor} · ${log.deviceModel} · ${log.androidVersion}" +
                                            (log.createdAt?.let { " · " + dateFormatter.format(it.toDate()) } ?: ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = onClear) { Text(tr("مسح السجل"), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemoTrainedCasesScreen(
    onBack: () -> Unit,
    synonyms: Map<String, String>,
    trainedExamples: List<TrainedExample>,
    trainedThreshold: Float,
    onSynonymsChange: (Map<String, String>) -> Unit,
    onTrainedExamplesChange: (List<TrainedExample>) -> Unit,
    onTrainedThresholdChange: (Float) -> Unit
) {
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = { GlassTopBar(title = { Text(tr("الحالات المدرَّبة")) }, navigationIcon = { GlassIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("رجوع")) } }) }
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                AiTrainingDevTools(
                    synonyms = synonyms,
                    trainedExamples = trainedExamples,
                    trainedThreshold = trainedThreshold,
                    onSynonymsChange = onSynonymsChange,
                    onTrainedExamplesChange = onTrainedExamplesChange,
                    onTrainedThresholdChange = onTrainedThresholdChange
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemoWebKnowledgeScreen(
    onBack: () -> Unit,
    webHerbs: List<WebHerb>,
    unanswered: List<UnansweredQuestion>,
    onPromote: (WebHerb) -> Unit,
    onApprove: (String) -> Unit,
    onDeleteWebHerb: (String) -> Unit,
    onDeleteUnanswered: (String) -> Unit
) {
    val newHerbs = webHerbs.filter { !it.isAliasOnly }
    val aliases = webHerbs.filter { it.isAliasOnly }
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = { GlassTopBar(title = { Text(tr("معرفة سيمو من الإنترنت")) }, navigationIcon = { GlassIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("رجوع")) } }) }
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(tr("أعشاب تعلّمها سيمو (${newHerbs.size})"), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
            if (newHerbs.isEmpty()) item { Text(tr("لا توجد أعشاب بانتظار المراجعة."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(newHerbs, key = { "h_" + it.id }) { w ->
                Card(shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(w.allNames.joinToString(" / ") + if (w.latinName.isNotBlank()) " (" + w.latinName + ")" else "", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text(
                            (if (w.approved) tr("معتمدة") else tr("غير معتمدة")) + " • " + (if (w.grounded) tr("من بحث إنترنت حيّ") else tr("من معرفة النموذج بلا بحث")),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (w.approved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        if (w.benefits.isNotBlank()) Text(tr("الفوائد: ") + w.benefits, style = MaterialTheme.typography.bodySmall, maxLines = 4)
                        if (w.warnings.isNotBlank()) Text(tr("التحذيرات: ") + w.warnings, style = MaterialTheme.typography.bodySmall, maxLines = 4)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { onPromote(w) }) { Text(tr("إضافة للموسوعة")) }
                            if (!w.approved) TextButton(onClick = { onApprove(w.id) }) { Text(tr("اعتماد فقط")) }
                            TextButton(onClick = { onDeleteWebHerb(w.id) }) { Text(tr("حذف"), color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            if (aliases.isNotEmpty()) {
                item { Text(tr("أسماء بديلة تعلّمها (${aliases.size})"), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
                items(aliases, key = { "a_" + it.id }) { w ->
                    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(w.allNames.joinToString(" / ") + "  ←  " + w.aliasOf, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { onDeleteWebHerb(w.id) }) { Icon(Icons.Filled.Delete, tr("حذف"), tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)); Text(tr("أسئلة بلا جواب (${unanswered.size})"), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
            if (unanswered.isEmpty()) item { Text(tr("لا توجد أسئلة مسجَّلة بعد."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(unanswered, key = { "u_" + it.id }) { u ->
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(u.question, style = MaterialTheme.typography.bodyMedium)
                            Text("×" + u.count, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDeleteUnanswered(u.id) }) { Icon(Icons.Filled.Delete, tr("حذف"), tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemoSelfLearningScreen(
    onBack: () -> Unit,
    autoLearnedExamples: List<TrainedExample>,
    autoLearnEnabled: Boolean,
    trainedExamples: List<TrainedExample>,
    onAutoLearnedExamplesChange: (List<TrainedExample>) -> Unit,
    onAutoLearnEnabledChange: (Boolean) -> Unit,
    onDemoteLearnedExample: (String) -> Unit,
    onPromoteToTrained: (TrainedExample) -> Unit,
    onLoadRemoteLearned: ((List<com.salman.herbalencyclopedia.data.repository.RemoteLearned>) -> Unit) -> Unit = {},
    onDeleteLearnedForever: (String, String, (Boolean) -> Unit) -> Unit = { _, _, _ -> },
    onModerateLearned: (String, Boolean, (Boolean) -> Unit) -> Unit = { _, _, _ -> },
    onWipeLearned: ((Boolean) -> Unit) -> Unit = {},
    onWipeTrained: ((Boolean) -> Unit) -> Unit = {},
    onWipeWebKnowledge: ((Boolean) -> Unit) -> Unit = {},
    onWipeAll: ((Boolean) -> Unit) -> Unit = {}
) {
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = { GlassTopBar(title = { Text(tr("تعلّم سيمو الذاتي")) }, navigationIcon = { GlassIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("رجوع")) } }) }
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                AiSelfLearningDevTools(
                    autoLearnedExamples = autoLearnedExamples,
                    autoLearnEnabled = autoLearnEnabled,
                    trainedExamples = trainedExamples,
                    onAutoLearnedExamplesChange = onAutoLearnedExamplesChange,
                    onAutoLearnEnabledChange = onAutoLearnEnabledChange,
                    onDemoteLearnedExample = onDemoteLearnedExample,
                    onPromoteToTrained = onPromoteToTrained
                )
            }
            item {
                SemoRadicalWipeCard(
                    onLoadRemoteLearned = onLoadRemoteLearned,
                    onDeleteLearnedForever = onDeleteLearnedForever,
                    onModerateLearned = onModerateLearned,
                    onWipeLearned = onWipeLearned,
                    onWipeTrained = onWipeTrained,
                    onWipeWebKnowledge = onWipeWebKnowledge,
                    onWipeAll = onWipeAll
                )
            }
        }
    }
}

@Composable
private fun SemoRadicalWipeCard(
    onLoadRemoteLearned: ((List<com.salman.herbalencyclopedia.data.repository.RemoteLearned>) -> Unit) -> Unit,
    onDeleteLearnedForever: (String, String, (Boolean) -> Unit) -> Unit,
    onModerateLearned: (String, Boolean, (Boolean) -> Unit) -> Unit,
    onWipeLearned: ((Boolean) -> Unit) -> Unit,
    onWipeTrained: ((Boolean) -> Unit) -> Unit,
    onWipeWebKnowledge: ((Boolean) -> Unit) -> Unit,
    onWipeAll: ((Boolean) -> Unit) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var remote by remember { mutableStateOf<List<com.salman.herbalencyclopedia.data.repository.RemoteLearned>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Pair<String, ((Boolean) -> Unit) -> Unit>?>(null) }
    val deletingText = tr("جارٍ الحذف…")
    val deletedAllText = tr("تم الحذف نهائياً.")
    val deletedOneText = tr("تم حذف الحالة نهائياً.")
    val deleteFailedText = tr("فشل الحذف: تأكد من الإنترنت ومن تسجيل دخول المطوّر.")
    val approvedText = tr("\u062a\u0645 \u0627\u0644\u0627\u0639\u062a\u0645\u0627\u062f")
    val rejectedText = tr("\u062a\u0645 \u0627\u0644\u0631\u0641\u0636")
    val moderationFailedText = tr("\u0641\u0644 \u0627\u0644\u0627\u062c\u0631\u0627\u0621. \u062a\u0627\u0643\u062f \u0645\u0646 \u0627\u0644\u0627\u0646\u062a\u0631\u0646\u062a \u0648\u0645\u0646 \u062f\u062e\u0648\u0644 \u0627\u0644\u0645\u062a\u0648\u0631.")
    val labelLearned = tr("كل الحالات المتعلَّمة")
    val labelTrained = tr("كل الحالات المدرَّبة يدوياً")
    val labelWeb = tr("كل ما تعلّمه سيمو من الإنترنت (أعشاب، أسماء بديلة، أسئلة بلا جواب)")
    val labelAll = tr("كل ذاكرة سيمو (متعلَّم + مدرَّب + إنترنت)")

    fun norm(t: String) = com.salman.herbalencyclopedia.data.ai.normalize(t)
    fun load() {
        loading = true
        onLoadRemoteLearned { list -> remote = list; loading = false; status = null }
    }
    val q = norm(query.trim()).removePrefix("ال")
    val shown = remote.orEmpty().filter {
        q.isEmpty() || norm(it.pattern).contains(q) || norm(it.response).contains(q)
    }

    confirm?.let { (label, action) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(tr("تأكيد الحذف الجذري")) },
            text = { Text(tr("سيتم حذف $label نهائياً من Firebase ومن هذا الجهاز، ولا يمكن التراجع.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    status = deletingText
                    action { ok ->
                        status = if (ok) deletedAllText else deleteFailedText
                        if (remote != null) load()
                    }
                }) { Text(tr("حذف نهائي"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(tr("إلغاء")) } }
        )
    }

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(tr("حذف جذري من Firebase"), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            Text(
                tr("الحذف العادي أعلاه لا يمسح Firebase، فتعود الحالة مع أول مزامنة. من هنا يُحذف المستند نفسه."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(tr("ابحث (مثال: بقدونس)")) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(onClick = { load() }, enabled = !loading) {
                Text(if (loading) tr("جارٍ التحميل…") else tr("تحميل ما في Firebase"))
            }
            remote?.let { all ->
                Text(tr("في Firebase ${all.size} حالة، المطابق للبحث ${shown.size}"), style = MaterialTheme.typography.labelMedium)
                shown.take(60).forEach { r ->
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)) {
                        Column(Modifier.padding(10.dp)) {
                            Text(tr("س: ${r.pattern}"), style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            Text(tr("ج: ${r.response}"), style = MaterialTheme.typography.bodySmall, maxLines = 4)
                            Text("👍${r.upvotes}  👎${r.downvotes}  👤${r.voters}  [${r.status}]", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (r.status != "approved") {
                                TextButton(onClick = {
                                    onModerateLearned(r.id, true) { ok ->
                                        status = if (ok) approvedText else moderationFailedText
                                        if (ok) load()
                                    }
                                }) { Text(tr("\u0627\u0639\u062a\u0645\u0627\u062f")) }
                            }
                            if (r.status != "rejected") {
                                TextButton(onClick = {
                                    onModerateLearned(r.id, false) { ok ->
                                        status = if (ok) rejectedText else moderationFailedText
                                        if (ok) load()
                                    }
                                }) { Text(tr("\u0631\u0641\u0636"), color = MaterialTheme.colorScheme.error) }
                            }
                            TextButton(onClick = {
                                status = deletingText
                                onDeleteLearnedForever(r.id, r.pattern) { ok ->
                                    status = if (ok) deletedOneText else deleteFailedText
                                    if (ok) remote = remote?.filterNot { it.id == r.id }
                                }
                            }) { Text(tr("حذف نهائي"), color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            HorizontalDivider()
            TextButton(onClick = { confirm = labelLearned to onWipeLearned }) { Text(tr("مسح كل الحالات المتعلَّمة")) }
            TextButton(onClick = { confirm = labelTrained to onWipeTrained }) { Text(tr("مسح كل الحالات المدرَّبة")) }
            TextButton(onClick = { confirm = labelWeb to onWipeWebKnowledge }) { Text(tr("مسح معرفة الإنترنت")) }
            Button(
                onClick = { confirm = labelAll to onWipeAll },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) { Text(tr("مسح كل ذاكرة سيمو")) }
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun AiAssistantDevTools(
    herbs: List<Herb>,
    similarityThreshold: Float,
    searchThreshold: Float,
    extraStopWords: Set<String>,
    onSimilarityChange: (Float) -> Unit,
    onSearchThresholdChange: (Float) -> Unit,
    onExtraStopWordsChange: (Set<String>) -> Unit,
    onReset: () -> Unit
) {
    var stopWordsText by remember(extraStopWords) { mutableStateOf(extraStopWords.joinToString(", ")) }
    var testQuestion by remember { mutableStateOf("") }
    var testHerbIds by remember { mutableStateOf(setOf<String>()) }
    var testAnswer by remember { mutableStateOf<String?>(null) }

    var lexiconReady by remember { mutableStateOf(DictionaryLexicon.isReady) }
    var lexiconAttempted by remember { mutableStateOf(DictionaryLexicon.loadAttempted) }
    LaunchedEffect(Unit) {
        while (!lexiconAttempted) {
            kotlinx.coroutines.delay(300)
            lexiconReady = DictionaryLexicon.isReady
            lexiconAttempted = DictionaryLexicon.loadAttempted
        }
    }

    AdminCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Psychology, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(tr("سيمو المساعد (تدريب/ضبط)"), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            Text(
                tr("المساعد يعمل محلياً بالكامل من بيانات الموسوعة نفسها، بلا اتصال إنترنت وبلا أي حظر أو قيد على الإجابات. عدّل العتبات هنا لتحسين دقّة \"تدريبه\" فوراً."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when {
                        lexiconReady -> Icons.Filled.CheckCircle
                        lexiconAttempted -> Icons.Filled.ErrorOutline
                        else -> Icons.Filled.HourglassEmpty
                    },
                    contentDescription = null,
                    tint = when {
                        lexiconReady -> MaterialTheme.colorScheme.primary
                        lexiconAttempted -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        lexiconReady ->
                            tr("قاموس المرادفات المحلي جاهز (${DictionaryLexicon.loadedWordCount} كلمة، Rabih Dictionary + Arabic WordNet)")
                        lexiconAttempted ->
                            tr("فشل تحميل قاموس المرادفات المحلي: ") + (DictionaryLexicon.lastError?.let { tr(it) } ?: tr("خطأ غير معروف"))
                        else ->
                            tr("جارٍ تحميل قاموس المرادفات المحلي…")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (lexiconAttempted && !lexiconReady) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("حساسية تجميع النقاط المتشابهة: ${(similarityThreshold * 100).roundToIntPct()}%"), style = MaterialTheme.typography.labelLarge)
                Slider(value = similarityThreshold, onValueChange = onSimilarityChange, valueRange = 0.05f..0.95f)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("حساسية البحث الحر عن إجابة: ${(searchThreshold * 100).roundToIntPct()}%"), style = MaterialTheme.typography.labelLarge)
                Slider(value = searchThreshold, onValueChange = onSearchThresholdChange, valueRange = 0.02f..0.9f)
            }

            OutlinedTextField(
                value = stopWordsText,
                onValueChange = { stopWordsText = it },
                label = { Text(tr("كلمات إيقاف إضافية (مفصولة بفاصلة)")) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    onExtraStopWordsChange(stopWordsText.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet())
                }) { Text(tr("حفظ الكلمات")) }
                TextButton(onClick = onReset) { Text(tr("إعادة الضبط الافتراضي")) }
            }

            HorizontalDivider()

            Text(tr("اختبار حيّ"), style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            LazyColumn(Modifier.heightIn(max = 130.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(herbs, key = { it.id }) { herb ->
                    FilterChip(
                        selected = herb.id in testHerbIds,
                        onClick = { testHerbIds = if (herb.id in testHerbIds) testHerbIds - herb.id else testHerbIds + herb.id },
                        label = { Text(herb.name) },
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
            OutlinedTextField(
                value = testQuestion,
                onValueChange = { testQuestion = it },
                label = { Text(tr("جرّب سؤالاً")) },
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    TextButton(enabled = testQuestion.isNotBlank() && testHerbIds.isNotEmpty(), onClick = {
                        val selectedHerbs = herbs.filter { it.id in testHerbIds }
                        testAnswer = HerbAssistant.answer(testQuestion, selectedHerbs)
                    }) { Text(tr("اسأل")) }
                }
            )
            if (testAnswer != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                ) {
                    Text(testAnswer.orEmpty(), Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun Float.roundToIntPct(): Int = this.roundToInt()

@Composable
private fun AiTrainingDevTools(
    synonyms: Map<String, String>,
    trainedExamples: List<TrainedExample>,
    trainedThreshold: Float,
    onSynonymsChange: (Map<String, String>) -> Unit,
    onTrainedExamplesChange: (List<TrainedExample>) -> Unit,
    onTrainedThresholdChange: (Float) -> Unit
) {
    var newSynonymWord by remember { mutableStateOf("") }
    var newSynonymMeaning by remember { mutableStateOf("") }
    var newPattern by remember { mutableStateOf("") }
    var newResponse by remember { mutableStateOf("") }

    AdminCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.School, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(tr("تدريب سيمو المخصّص"), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            Text(
                tr("علّم سيمو كلمات ومرادفات جديدة، أو درّبه على حالات وأسئلة بعينها بردٍ تكتبه أنت بنفسك — يُستخدم فوراً في كل محادثة قادمة."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("حساسية مطابقة الحالات المدرَّبة: ${(trainedThreshold * 100).roundToIntPct()}%"), style = MaterialTheme.typography.labelLarge)
                Slider(value = trainedThreshold, onValueChange = onTrainedThresholdChange, valueRange = 0.1f..0.95f)
                Text(
                    tr("كلما قلّت النسبة، كفى تشابه أبسط بين سؤال المستخدم والمثال المدرَّب ليُستخدم رده مباشرة."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            Text(tr("مرادفات (كلمات جديدة يفهمها سيمو)"), style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            if (synonyms.isEmpty()) {
                Text(tr("لا توجد مرادفات مضافة بعد."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    synonyms.forEach { (word, meaning) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("$word  ⇦  $meaning", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            GlassIconButton(onClick = { onSynonymsChange(synonyms - word) }, size = 32.dp) {
                                Icon(Icons.Filled.Delete, tr("حذف"), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newSynonymWord,
                    onValueChange = { newSynonymWord = it },
                    label = { Text(tr("كلمة جديدة")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = newSynonymMeaning,
                    onValueChange = { newSynonymMeaning = it },
                    label = { Text(tr("تُفهم كـ")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            TextButton(
                enabled = newSynonymWord.isNotBlank() && newSynonymMeaning.isNotBlank(),
                onClick = {
                    onSynonymsChange(synonyms + (newSynonymWord.trim() to newSynonymMeaning.trim()))
                    newSynonymWord = ""; newSynonymMeaning = ""
                }
            ) { Text(tr("إضافة مرادف")) }

            HorizontalDivider()

            Text(tr("حالات مدرَّبة (سؤال ← رد مخصّص)"), style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            if (trainedExamples.isEmpty()) {
                Text(tr("لا توجد حالات مدرَّبة بعد."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    trainedExamples.forEach { example ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)
                        ) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Text(tr("س: ${example.pattern}"), style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                    Text(tr("ج: ${example.response}"), style = MaterialTheme.typography.bodySmall)
                                }
                                GlassIconButton(onClick = { onTrainedExamplesChange(trainedExamples - example) }, size = 32.dp) {
                                    Icon(Icons.Filled.Delete, tr("حذف"), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
            OutlinedTextField(
                value = newPattern,
                onValueChange = { newPattern = it },
                label = { Text(tr("سؤال نموذجي")) },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newResponse,
                onValueChange = { newResponse = it },
                label = { Text(tr("الرد المطلوب")) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
            TextButton(
                enabled = newPattern.isNotBlank() && newResponse.isNotBlank(),
                onClick = {
                    onTrainedExamplesChange(trainedExamples + TrainedExample(newPattern.trim(), newResponse.trim()))
                    newPattern = ""; newResponse = ""
                }
            ) { Text(tr("إضافة حالة")) }
        }
    }
}

@Composable
private fun AiSelfLearningDevTools(
    autoLearnedExamples: List<TrainedExample>,
    autoLearnEnabled: Boolean,
    trainedExamples: List<TrainedExample>,
    onAutoLearnedExamplesChange: (List<TrainedExample>) -> Unit,
    onAutoLearnEnabledChange: (Boolean) -> Unit,
    onDemoteLearnedExample: (String) -> Unit,
    onPromoteToTrained: (TrainedExample) -> Unit
) {
    AdminCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(tr("تعلّم سيمو الذاتي"), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            Text(
                tr("كل حالة هنا وُلدت تلقائياً من إجابة سيمو الفعلية على بيانات الموسوعة بعد أن قيّمها مستخدم بـ 👍 في الدردشة — يعتمد سيمو على الموسوعة أولاً، ثم يراكم فوقها خبرة حقيقية من استخدامه."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tr("تفعيل التعلّم الذاتي"), style = MaterialTheme.typography.labelLarge)
                    Text(
                        tr("عند التعطيل، يتوقف سيمو عن حفظ أي حالات جديدة ولا يستخدم القديمة منها في الردود."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoLearnEnabled, onCheckedChange = onAutoLearnEnabledChange)
            }

            HorizontalDivider()

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("الحالات المتعلَّمة (${autoLearnedExamples.size})"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                )
                if (autoLearnedExamples.isNotEmpty()) {
                    TextButton(onClick = {
                        autoLearnedExamples.forEach { onDemoteLearnedExample(it.pattern) }
                        onAutoLearnedExamplesChange(emptyList())
                    }) { Text(tr("مسح الكل")) }
                }
            }

            if (autoLearnedExamples.isEmpty()) {
                Text(
                    tr("لم يتعلّم سيمو أي حالة بعد. ستظهر هنا تلقائياً أول مرة يُقيّم فيها مستخدم إجابة بحث حر بـ 👍."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    autoLearnedExamples.forEach { example ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f)
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text(tr("س: ${example.pattern}"), style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                Text(tr("ج: ${example.response}"), style = MaterialTheme.typography.bodySmall)
                                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                                    TextButton(
                                        enabled = example !in trainedExamples,
                                        onClick = { onPromoteToTrained(example) }
                                    ) { Text(tr("ترقية لتدريب دائم")) }
                                    TextButton(onClick = {
                                        onDemoteLearnedExample(example.pattern)
                                        onAutoLearnedExamplesChange(autoLearnedExamples - example)
                                    }) {
                                        Text(tr("حذف"), color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun backupJson(categories: List<Category>, herbs: List<Herb>, blends: List<com.salman.herbalencyclopedia.data.model.Blend>): String {
    val root = org.json.JSONObject()
    root.put("categories", org.json.JSONArray().apply { categories.forEach { put(org.json.JSONObject().apply { put("id",it.id); put("name",it.name); put("icon",it.icon ?: "") }) } })
    root.put("herbs", org.json.JSONArray().apply { herbs.forEach { put(org.json.JSONObject().apply { put("id",it.id); put("name",it.name); put("categoryId",it.categoryId ?: ""); put("benefits",it.benefits); put("warnings",it.warnings); put("harms",it.harms); put("usage",it.usage); put("notes",it.notes); put("imageUrl",it.imageUrl ?: ""); put("scientificName", it.scientificName) }) } })
    root.put("blends", org.json.JSONArray().apply {
        blends.forEach {
            put(org.json.JSONObject().apply {
                put("id", it.id)
                put("name", it.name)
                put("herbIds", org.json.JSONArray(it.herbIds))
                put("benefits", it.benefits)
                put("usage", it.usage)
                put("warnings", it.warnings)
                put("notes", it.notes)
                put("imageUrl", it.imageUrl ?: "")
            })
        }
    })
    return root.toString(2)
}
private fun csvText(herbs: List<Herb>): String {
    fun e(s:String) = "\"" + s.replace("\"", "\"\"") + "\""

    return "\uFEFF" + buildString { appendLine("name,category_id,benefits,warnings,harms,usage,notes,image_url"); herbs.forEach { appendLine(listOf(it.name,it.categoryId ?: "",it.benefits,it.warnings,it.harms,it.usage,it.notes,it.imageUrl ?: "").joinToString(",", transform=::e)) } }
}
private fun shareApp(context: Context, shareText: String, chooserTitle: String) { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, shareText) }, chooserTitle)) }

private fun shareFile(context: Context, fileName: String, mimeType: String, text: String, chooserTitle: String) {
    val exportsDir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
    val file = java.io.File(exportsDir, fileName)
    file.writeText(text, Charsets.UTF_8)
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle))
}
