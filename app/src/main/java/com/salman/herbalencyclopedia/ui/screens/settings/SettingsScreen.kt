package com.salman.herbalencyclopedia.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.NotInterested
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Favorite
import com.salman.herbalencyclopedia.ui.theme.staggeredEntrance
import androidx.compose.material3.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.Manifest
import android.os.Build
import com.salman.herbalencyclopedia.data.model.AppUpdateInfo
import com.salman.herbalencyclopedia.data.update.UpdateDownloadState
import com.salman.herbalencyclopedia.ui.UpdateCheckState
import com.salman.herbalencyclopedia.ui.components.GlassIconButton
import com.salman.herbalencyclopedia.ui.components.GlassTopBar
import com.salman.herbalencyclopedia.ui.components.LocalBottomBarInset
import com.salman.herbalencyclopedia.ui.theme.AppMotion
import com.salman.herbalencyclopedia.ui.theme.PerformanceMode
import com.salman.herbalencyclopedia.ui.theme.ThemePalette
import com.salman.herbalencyclopedia.ui.util.AppLanguage
import com.salman.herbalencyclopedia.ui.util.tr
import androidx.compose.material.icons.filled.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.salman.herbalencyclopedia.BuildConfig

private val fontScaleLabels = listOf("عادي", "متوسط", "كبير", "أكبر", "الأكبر")
private val fontScaleSizes = listOf(14.sp, 16.sp, 18.sp, 20.sp, 23.sp)

private const val UI_ENGINEERING_BUILD_TAG = "UI engineering pass • 2026-09"

private enum class SettingsSheet { THEME, PALETTE, FONT, LANGUAGE, PERFORMANCE, GLASS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    isLoggedIn: Boolean,
    isAdmin: Boolean,
    darkMode: Boolean?,
    dynamicColor: Boolean,
    fontScale: Int,
    themePalette: com.salman.herbalencyclopedia.ui.theme.ThemePalette,
    performanceMode: PerformanceMode,
    appLanguage: AppLanguage,
    updateState: UpdateCheckState,
    downloadState: UpdateDownloadState,
    onBack: () -> Unit,
    onDarkModeChange: (Boolean?) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onFontScaleChange: (Int) -> Unit,
    onThemePaletteChange: (com.salman.herbalencyclopedia.ui.theme.ThemePalette) -> Unit,
    onPerformanceModeChange: (PerformanceMode) -> Unit,
    onAppLanguageChange: suspend (AppLanguage) -> Unit,
    onLoginClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onHelpClick: () -> Unit,
    onSupportClick: () -> Unit,
    onPrivacyPolicyClick: () -> Unit,
    onTermsClick: () -> Unit,
    onAdminToolsClick: () -> Unit,
    onAdminFeedbackClick: () -> Unit,
    onCheckForUpdate: (android.content.Context) -> Unit,
    onDownloadUpdate: (android.content.Context, AppUpdateInfo) -> Unit,
    onInstallUpdate: (android.content.Context) -> Unit,
    onCancelDownload: (android.content.Context) -> Unit = {},
    onFavoritesClick: () -> Unit = {},
    onSemoClick: () -> Unit = {},
    onClearFavorites: () -> Unit = {},
    glassLevel: Int = 3,
    onGlassLevelChange: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val colors = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current
    val currentVersionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "—"
    }
    val scope = rememberCoroutineScope()
    var isChangingLanguage by remember { mutableStateOf(false) }
    val handleLanguageChange: (AppLanguage) -> Unit = { language ->
        if (!isChangingLanguage) {
            isChangingLanguage = true
            scope.launch {
                onAppLanguageChange(language)
                (context as? android.app.Activity)?.recreate()
            }
        }
    }
    LaunchedEffect(Unit) {
        if (updateState == UpdateCheckState.Idle) onCheckForUpdate(context)
    }
    var query by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf<SettingsSheet?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val q = query.trim()
    fun show(vararg texts: String) = q.isEmpty() || texts.any { it.contains(q, ignoreCase = true) }

    val tTheme = tr("وضع العرض")
    val tAccent = tr("ألوان ديناميكية")
    val tFont = tr("حجم النص")
    val tLang = tr("لغة التطبيق")
    val tGlass = tr("مستوى الزجاج")
    val glassLabels = listOf(tr("بلا"), tr("خفيف"), tr("متوسط"), tr("عالٍ"), tr("أقصى"))
    val tPerf = tr("وضع الأداء")
    val tFav = tr("المفضلة")
    val tSimo = tr("سيمو")
    val tPrivacy = tr("سياسة الخصوصية")
    val tTerms = tr("الشروط والأحكام")
    val tHelp = tr("المساعدة")
    val tSupport = tr("الدعم الفني")
    val tVersion = tr("تحديث التطبيق")
    val tClear = tr("مسح المفضلة")
    val tAppearance = tr("المظهر")
    val tContent = tr("المحتوى")
    val tPrivacyGroup = tr("الخصوصية والأمان")
    val tAbout = tr("حول")
    val themeValue = when (darkMode) { null -> tr("يتبع النظام"); true -> tr("داكن"); false -> tr("فاتح") }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            GlassTopBar(
                title = { Text(tr("الإعدادات")) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("رجوع"))
                    }
                }
            )
        }
    ) { padding ->
        com.salman.herbalencyclopedia.ui.util.ResponsiveScreenContent(
            windowInfo = com.salman.herbalencyclopedia.ui.util.rememberWindowSizeInfo(),
            modifier = Modifier.padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + LocalBottomBarInset.current),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "header") {
                    SettingsHeaderCard(currentVersionName, Modifier.staggeredEntrance(0))
                }
                item(key = "search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, null, tint = colors.accent) },
                        placeholder = { Text(tr("ابحث في الإعدادات")) },
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.cardLow,
                            unfocusedContainerColor = colors.cardLow,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedBorderColor = colors.accent.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth().staggeredEntrance(1)
                    )
                }
                if (show(tTheme, tAccent, tFont, tLang, tPerf, tGlass, tAppearance)) {
                    item(key = "appearance") {
                        SettingsGroup(tAppearance, Modifier.staggeredEntrance(2)) {
                            val rows = buildList<@Composable () -> Unit> {
                                if (show(tTheme)) add { SettingsRow(Icons.Filled.Brightness6, Color(0xFF7C4DFF), tTheme, null, themeValue) { sheet = SettingsSheet.THEME } }
                                if (show(tAccent)) add { SettingsRow(Icons.Filled.Palette, Color(0xFFEC407A), tr("لون التمييز"), null, themePalette.label) { sheet = SettingsSheet.PALETTE } }
                                if (show(tFont)) add { SettingsRow(Icons.Filled.FormatSize, Color(0xFF00838F), tFont, null, tr(fontScaleLabels[fontScale])) { sheet = SettingsSheet.FONT } }
                                if (show(tLang)) add { SettingsRow(Icons.Filled.Translate, Color(0xFF1E88E5), tLang, null, appLanguage.nativeName) { sheet = SettingsSheet.LANGUAGE } }
                                if (show(tGlass)) add { SettingsRow(Icons.Filled.BlurOn, Color(0xFF5E7CE2), tGlass, null, glassLabels[glassLevel.coerceIn(0, 4)]) { sheet = SettingsSheet.GLASS } }
                                if (show(tPerf)) add { SettingsRow(Icons.Filled.Speed, Color(0xFF00897B), tPerf, null, tr(performanceMode.label)) { sheet = SettingsSheet.PERFORMANCE } }
                            }
                            rows.forEachIndexed { i, row ->
                                if (i > 0) SettingsDivider()
                                row()
                            }
                        }
                    }
                }
                if (show(tFav, tSimo, tContent)) {
                    item(key = "content") {
                        SettingsGroup(tContent, Modifier.staggeredEntrance(3)) {
                            if (show(tFav)) SettingsRow(Icons.Filled.Favorite, Color(0xFFE53935), tFav, null, null, onFavoritesClick)
                            if (show(tFav) && show(tSimo)) SettingsDivider()
                            if (show(tSimo)) SettingsRow(Icons.Filled.AutoAwesome, Color(0xFF5C6BC0), tSimo, tr("المساعد الذكي للأعشاب"), null, onSemoClick)
                        }
                    }
                }
                if (show(tPrivacy, tTerms, tPrivacyGroup)) {
                    item(key = "privacy") {
                        SettingsGroup(tPrivacyGroup, Modifier.staggeredEntrance(4)) {
                            if (show(tPrivacy)) SettingsRow(Icons.Filled.PrivacyTip, Color(0xFF6A1B9A), tPrivacy, null, null, onPrivacyPolicyClick)
                            if (show(tPrivacy) && show(tTerms)) SettingsDivider()
                            if (show(tTerms)) SettingsRow(Icons.Filled.Gavel, Color(0xFF8D6E63), tTerms, null, null, onTermsClick)
                        }
                    }
                }
                if (show(tHelp, tSupport, tVersion, tAbout)) {
                    item(key = "about") {
                        SettingsGroup(tAbout, Modifier.staggeredEntrance(5)) {
                            if (show(tHelp)) SettingsRow(Icons.AutoMirrored.Filled.HelpOutline, Color(0xFF2E7D32), tHelp, null, null, onHelpClick)
                            if (show(tHelp) && show(tSupport)) SettingsDivider()
                            if (show(tSupport)) SettingsRow(Icons.Filled.SupportAgent, Color(0xFF25D366), tSupport, null, null, onSupportClick)
                            if (BuildConfig.HAS_ADMIN) {
                                if (isAdmin) {
                                    SettingsDivider()
                                    SettingsRow(Icons.Filled.AdminPanelSettings, Color(0xFF1565C0), tr("أدوات الإدارة"), null, null, onAdminToolsClick)
                                    SettingsDivider()
                                    SettingsRow(Icons.Filled.Inbox, Color(0xFF00838F), tr("ملاحظات المستخدمين"), null, null, onAdminFeedbackClick)
                                }
                                SettingsDivider()
                                if (isLoggedIn) {
                                    SettingsRow(Icons.AutoMirrored.Filled.Logout, Color(0xFFC62828), tr("تسجيل الخروج"), null, null, onLogoutClick)
                                } else {
                                    SettingsRow(Icons.Filled.Login, Color(0xFF00695C), tr("تسجيل الدخول"), null, null, onLoginClick)
                                }
                            }
                        }
                    }
                }
                if (show(tVersion)) {
                    item(key = "update") {
                        SettingsGroup(tVersion, Modifier.staggeredEntrance(6)) {
                            UpdateRow(
                                currentVersionName = currentVersionName,
                                updateState = updateState,
                                downloadState = downloadState,
                                onCheckForUpdate = { onCheckForUpdate(context) },
                                onDownloadUpdate = { info -> onDownloadUpdate(context, info) },
                                onInstallUpdate = { onInstallUpdate(context) },
                                onCancelDownload = { onCancelDownload(context) }
                            )
                        }
                    }
                }
                if (show(tClear)) {
                    item(key = "danger") {
                        SettingsGroup(null, Modifier.staggeredEntrance(7)) {
                            SettingsRow(
                                icon = Icons.Filled.DeleteSweep,
                                tint = colors.danger,
                                title = tClear,
                                subtitle = null,
                                value = null,
                                danger = true,
                                onClick = { confirmClear = true }
                            )
                        }
                    }
                }
                item(key = "footer") {
                    Text(
                        tr("© جميع الحقوق محفوظة — تطوير المعالج الفيزيائي سلمان"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }

    sheet?.let { current ->
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.cardHigh
        ) {
            Column(Modifier.padding(bottom = 24.dp)) {
                when (current) {
                    SettingsSheet.THEME -> ThemeModeSelector(darkMode = darkMode, onDarkModeChange = onDarkModeChange)
                    SettingsSheet.PALETTE -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            SwitchRow(
                                icon = Icons.Filled.Palette,
                                iconTint = Color(0xFF7C4DFF),
                                title = tAccent,
                                subtitle = tr("استخدام ألوان الخلفية (Material You)"),
                                checked = dynamicColor,
                                onCheckedChange = onDynamicColorChange
                            )
                            SettingsDivider()
                        }
                        val dynamicEffective = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        PaletteRow(enabled = !dynamicEffective, selected = themePalette, onSelect = onThemePaletteChange)
                    }
                    SettingsSheet.FONT -> FontScaleRow(fontScale = fontScale, onFontScaleChange = onFontScaleChange)
                    SettingsSheet.LANGUAGE -> LanguageSelector(selected = appLanguage, isChanging = isChangingLanguage, onSelect = handleLanguageChange)
                    SettingsSheet.PERFORMANCE -> PerformanceModeSelector(selected = performanceMode, onSelect = onPerformanceModeChange)
                    SettingsSheet.GLASS -> GlassLevelPicker(
                        level = glassLevel.coerceIn(0, 4),
                        labels = glassLabels,
                        title = tGlass,
                        onLevelChange = onGlassLevelChange
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = colors.cardHigh,
            title = { Text(tClear) },
            text = { Text(tr("سيتم حذف كل الأعشاب المحفوظة في المفضلة. لا يمكن التراجع عن هذا الإجراء.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearFavorites()
                }) { Text(tr("حذف"), color = colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(tr("إلغاء")) }
            }
        )
    }
}

@Composable
private fun GlassLevelPicker(level: Int, labels: List<String>, title: String, onLevelChange: (Int) -> Unit) {
    val colors = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(labels[level], color = colors.accent, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = level.toFloat(),
            onValueChange = { onLevelChange(it.roundToInt().coerceIn(0, 4)) },
            valueRange = 0f..4f,
            steps = 3
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(colors.accent, colors.simoStart, colors.simoEnd)))
        ) {
            com.salman.herbalencyclopedia.ui.components.GlassSurface(
                Modifier.align(Alignment.Center).fillMaxWidth(0.7f).height(56.dp),
                RoundedCornerShape(16.dp),
                elevated = true
            ) {
                Text(title, Modifier.align(Alignment.Center), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SettingsHeaderCard(version: String, modifier: Modifier = Modifier) {
    val colors = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current
    com.salman.herbalencyclopedia.ui.components.GlassSurface(modifier.fillMaxWidth(), RoundedCornerShape(28.dp), elevated = true) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(colors.accent, colors.accentSoft.copy(alpha = 0.7f)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Spa, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(tr("موسوعة الأعشاب الطبية"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("v$version", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current
    Column(modifier) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.cardLow.copy(alpha = 0.94f))
                .border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(20.dp)),
            content = content
        )
    }
}

@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    subtitle: String?,
    value: String?,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val colors = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = if (danger) 0.14f else 0.9f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (danger) tint else Color.White, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = if (danger) colors.danger else MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.width(6.dp))
        }
        if (!danger) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
internal fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 6.dp, bottom = 10.dp)
        )
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(vertical = 6.dp)) { content() }
        }
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 18.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    )
}

@Composable
internal fun IconBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ThemeModeSelector(darkMode: Boolean?, onDarkModeChange: (Boolean?) -> Unit) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon = Icons.Filled.Brightness6, tint = Color(0xFFFF8F00))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(tr("وضع العرض"), fontWeight = FontWeight.SemiBold)
                Text(
                    when (darkMode) { null -> tr("يتبع النظام"); true -> tr("داكن"); false -> tr("فاتح") },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeOptionChip(
                selected = darkMode == null,
                icon = Icons.Filled.Contrast,
                label = tr("النظام"),
                modifier = Modifier.weight(1f)
            ) { onDarkModeChange(null) }
            ThemeOptionChip(
                selected = darkMode == false,
                icon = Icons.Filled.LightMode,
                label = tr("فاتح"),
                modifier = Modifier.weight(1f)
            ) { onDarkModeChange(false) }
            ThemeOptionChip(
                selected = darkMode == true,
                icon = Icons.Filled.DarkMode,
                label = tr("داكن"),
                modifier = Modifier.weight(1f)
            ) { onDarkModeChange(true) }
        }
    }
}

@Composable
private fun LanguageSelector(selected: AppLanguage, isChanging: Boolean, onSelect: (AppLanguage) -> Unit) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon = Icons.Filled.Translate, tint = Color(0xFF00897B))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(tr("لغة التطبيق"), fontWeight = FontWeight.SemiBold)
                Text(

                    tr("يترجم محتوى التطبيق تلقائياً عبر ترجمة جوجل"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LanguageOptionCard(
                selected = selected == AppLanguage.ARABIC,
                loading = isChanging && selected != AppLanguage.ARABIC,
                label = AppLanguage.ARABIC.nativeName,
                modifier = Modifier.weight(1f),
                enabled = !isChanging
            ) { onSelect(AppLanguage.ARABIC) }
            LanguageOptionCard(
                selected = selected == AppLanguage.ENGLISH,
                loading = isChanging && selected != AppLanguage.ENGLISH,
                label = AppLanguage.ENGLISH.nativeName,
                modifier = Modifier.weight(1f),
                enabled = !isChanging
            ) { onSelect(AppLanguage.ENGLISH) }
        }
    }
}

@Composable
private fun LanguageOptionCard(
    selected: Boolean,
    loading: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier.height(56.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            } else if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ThemeOptionChip(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        modifier = modifier
    )
}

@Composable
internal fun SwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, tint = iconTint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        Switch(
            checked = checked,
            onCheckedChange = {
                haptic.performHapticFeedback(
                    if (it) androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn
                    else androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOff
                )
                onCheckedChange(it)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FontScaleRow(fontScale: Int, onFontScaleChange: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon = Icons.Filled.FormatSize, tint = Color(0xFF00838F))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("حجم النص"), fontWeight = FontWeight.SemiBold)
                Text(tr(fontScaleLabels[fontScale]), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                tr("أبج"),
                fontSize = fontScaleSizes[fontScale],
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(10.dp))
        val sliderInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

        Slider(
            value = fontScale.toFloat(),
            onValueChange = { onFontScaleChange(it.roundToInt()) },
            valueRange = 0f..4f,
            steps = 3,
            interactionSource = sliderInteraction,
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = sliderInteraction,
                    thumbSize = androidx.compose.ui.unit.DpSize(26.dp, 26.dp),
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                )
            },
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    modifier = Modifier.height(10.dp),
                    thumbTrackGapSize = 4.dp,
                    trackInsideCornerSize = 2.dp,
                    colors = SliderDefaults.colors(
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        activeTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
                        inactiveTickColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    )
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteRow(
    enabled: Boolean,
    selected: ThemePalette,
    onSelect: (ThemePalette) -> Unit
) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon = Icons.Filled.Palette, tint = Color(0xFFAD1457))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("لوحة الألوان"), fontWeight = FontWeight.SemiBold)
                Text(
                    if (enabled) tr("اختر لون الهوية اليدوي") else tr("متاحة عند إيقاف الألوان الديناميكية"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.4f),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ThemePalette.entries.forEach { palette ->
                PaletteSwatch(
                    palette = palette,
                    selected = enabled && palette == selected,
                    enabled = enabled,
                    onClick = { onSelect(palette) }
                )
            }
        }
    }
}

@Composable
private fun PaletteSwatch(
    palette: ThemePalette,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {

    val isNone = palette == ThemePalette.NONE
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(if (isNone) Color(0xFFE0E0E0) else palette.swatch)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.35f),
                shape = CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when {
            selected -> Icon(
                Icons.Filled.Check,
                contentDescription = tr(palette.label),
                tint = if (isNone) Color(0xFF616161) else Color.White,
                modifier = Modifier.size(18.dp)
            )
            isNone -> Icon(
                Icons.Filled.NotInterested,
                contentDescription = tr(palette.label),
                tint = Color(0xFF757575),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PerformanceModeSelector(
    selected: PerformanceMode,
    onSelect: (PerformanceMode) -> Unit
) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon = Icons.Filled.Speed, tint = Color(0xFF00897B))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(tr("وضع الأداء"), fontWeight = FontWeight.SemiBold)
                Text(
                    selected.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PerformanceModeCard(
                mode = PerformanceMode.HIGH_QUALITY,
                icon = Icons.Filled.AutoAwesome,
                selected = selected == PerformanceMode.HIGH_QUALITY,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(PerformanceMode.HIGH_QUALITY) }
            )
            PerformanceModeCard(
                mode = PerformanceMode.ECO,
                icon = Icons.Filled.BatteryChargingFull,
                selected = selected == PerformanceMode.ECO,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(PerformanceMode.ECO) }
            )
        }
    }
}

@Composable
private fun PerformanceModeCard(
    mode: PerformanceMode,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(tr(mode.label), fontWeight = FontWeight.SemiBold, color = content, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, tint = iconTint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            Icons.Filled.ChevronLeft,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun UpdateRow(
    currentVersionName: String,
    updateState: UpdateCheckState,
    downloadState: UpdateDownloadState,
    onCheckForUpdate: () -> Unit,
    onDownloadUpdate: (AppUpdateInfo) -> Unit,
    onInstallUpdate: () -> Unit,
    onCancelDownload: () -> Unit = {}
) {

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {  }
    val context = LocalContext.current
    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                    )
                )
            )
            .border(
                BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                RoundedCornerShape(20.dp)
            )
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("تحديث التطبيق"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text(
                    tr("الإصدار الحالي: $currentVersionName"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    UI_ENGINEERING_BUILD_TAG,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        AnimatedContent(
            targetState = updateState,

            transitionSpec = { fadeIn(tween(220, easing = AppMotion.Smooth)) togetherWith fadeOut(tween(150, easing = AppMotion.Smooth)) },
            label = "updateCheckState"
        ) { state ->
            when (state) {
                is UpdateCheckState.Idle -> {
                    OutlinedButton(
                        onClick = onCheckForUpdate,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("التحقق من التحديثات"))
                    }
                }
                is UpdateCheckState.Checking -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(tr("جارٍ التحقق من وجود تحديث..."), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is UpdateCheckState.UpToDate -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("التطبيق محدّث لأحدث إصدار"), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onCheckForUpdate) { Text(tr("إعادة التحقق")) }
                    }
                }
                is UpdateCheckState.Error -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(state.message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onCheckForUpdate) { Text(tr("إعادة المحاولة")) }
                    }
                }
                is UpdateCheckState.Available -> {
                    val info = state.info
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                            .border(
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    "v${info.versionName}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                tr("يتوفر تحديث جديد"),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (info.mandatory) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.errorContainer)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        tr("إجباري"),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        if (info.releaseNotes.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                info.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        AnimatedContent(
                            targetState = downloadState,

                            transitionSpec = { fadeIn(tween(220, easing = AppMotion.Smooth)) togetherWith fadeOut(tween(150, easing = AppMotion.Smooth)) },
                            label = "updateDownloadState"
                        ) { dState ->
                            when (dState) {
                                is UpdateDownloadState.Idle -> {
                                    Button(
                                        onClick = {
                                            requestNotificationPermissionIfNeeded()
                                            onDownloadUpdate(info)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(tr("تحميل التحديث"))
                                    }
                                }
                                is UpdateDownloadState.Downloading -> {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator(
                                                    progress = { dState.progress / 100f },
                                                    modifier = Modifier.size(36.dp),
                                                    strokeWidth = 3.dp
                                                )
                                                Text(
                                                    "${dState.progress}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    tr("جارٍ التحميل بالخلفية..."),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    tr("يمكنك إغلاق هذه الشاشة — سيصلك إشعار عند الانتهاء"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            TextButton(onClick = onCancelDownload) { Text(tr("إلغاء")) }
                                        }
                                    }
                                }
                                is UpdateDownloadState.ReadyToInstall -> {
                                    Column {
                                        Button(
                                            onClick = onInstallUpdate,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                                        ) {
                                            Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(tr("تثبيت الآن"))
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            tr("التحديث جاهز — يمكنك أيضاً الضغط على الإشعار للتثبيت"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                is UpdateDownloadState.Failed -> {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Filled.ErrorOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                dState.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = { onDownloadUpdate(info) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Text(tr("إعادة المحاولة"))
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
}
