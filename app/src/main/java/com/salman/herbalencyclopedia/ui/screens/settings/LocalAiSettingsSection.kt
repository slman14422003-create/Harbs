package com.salman.herbalencyclopedia.ui.screens.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateDraw
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.salman.herbalencyclopedia.data.ai.local.LocalModelSpec
import com.salman.herbalencyclopedia.BuildConfig
import com.salman.herbalencyclopedia.data.ai.local.LocalLlmEvalRunner
import com.salman.herbalencyclopedia.data.ai.local.LocalLlmManager
import com.salman.herbalencyclopedia.data.ai.local.LocalLlmModels
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.ui.theme.AppMotion
import com.salman.herbalencyclopedia.ui.theme.PerformanceMode
import com.salman.herbalencyclopedia.ui.theme.rememberPressScale
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed
import com.salman.herbalencyclopedia.ui.util.tr
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.util.Locale

private enum class HeroKind { BLOCKED, IDLE, PARTIAL, DOWNLOADING, READY }

private fun formatSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) String.format(Locale.US, "%.1f GB", mb / 1024.0) else String.format(Locale.US, "%.0f MB", mb)
}

@Composable
fun LocalAiSettingsSection(performanceMode: PerformanceMode, isAdmin: Boolean, herbs: List<Herb>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by LocalLlmManager.status.collectAsState()
    val showAdvanced = BuildConfig.HAS_ADMIN && isAdmin
    val recommended = remember(status.hasToken) { LocalLlmManager.recommendedSpec(context) }
    val selectedSpec = LocalLlmModels.byId(status.modelId)
    val spec = selectedSpec
    val totalRam = remember { LocalLlmManager.totalRamBytes(context) }
    val specState by produceState(
        initialValue = LocalLlmModels.all to emptySet<String>(),
        status.phase, status.installedBytes, status.transfer == null
    ) {
        value = withContext(Dispatchers.IO) {
            val list = LocalLlmManager.availableSpecs()
            list to list.filter { LocalLlmManager.isInstalled(it) }.map { it.id }.toSet()
        }
    }
    val specs = specState.first
    val installedIds = specState.second
    val reason = remember(performanceMode, status.enabled, status.modelId, spec.id) {
        LocalLlmManager.supportReason(context, !performanceMode.isHighQuality, spec)
    }
    val partial = if (spec.id == status.modelId) status.partialBytes else 0L
    val totalSize = spec.approxSizeMb * 1024L * 1024L
    val metered = remember(status.phase) {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.isActiveNetworkMetered == true
        }.getOrDefault(false)
    }

    var tokenText by remember { mutableStateOf(LocalLlmManager.userToken()) }
    var tokenVisible by remember { mutableStateOf(false) }
    var evalRunning by remember { mutableStateOf(false) }
    var advancedOpen by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var detailsOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    fun beginDownload() {
        LocalLlmManager.startDownload()
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        beginDownload()
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) LocalLlmManager.importModel(uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        if (uri != null) LocalLlmManager.exportModel(uri)
    }

    fun openLink(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun shareModel() {
        runCatching {
            val file = LocalLlmManager.modelFile(spec)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, spec.fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun requestDownload() {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else beginDownload()
    }

    val kind = when {
        status.phase == LocalLlmManager.Phase.DOWNLOADING -> HeroKind.DOWNLOADING
        status.phase == LocalLlmManager.Phase.INSTALLED -> HeroKind.READY
        reason != null -> HeroKind.BLOCKED
        partial > 0L -> HeroKind.PARTIAL
        else -> HeroKind.IDLE
    }
    val currentStep = when (kind) {
        HeroKind.DOWNLOADING -> 2
        HeroKind.READY -> if (status.enabled) 4 else 3
        else -> 0
    }

    SettingsSection(title = tr("الذكاء المحلي (تجريبي)")) {
        Column(
            Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon = Icons.Filled.AutoAwesome, tint = Color(0xFF2E7D32))
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text(tr("ذكاء سيمو بدون إنترنت"), style = MaterialTheme.typography.titleSmall)
                    Text(
                        tr("يجعل ردود سيمو أسلس وأوضح، ويعمل على جهازك مباشرة."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(kind = kind, enabled = status.enabled)
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                modifier = Modifier.fillMaxWidth().animateContentSize()
            ) {
                AnimatedContent(
                    targetState = kind,
                    transitionSpec = {
                        (fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 10 }) togetherWith fadeOut(tween(160))
                    },
                    label = "localAiHero"
                ) { heroKind ->
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (heroKind) {
                            HeroKind.BLOCKED -> {
                                Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(34.dp))
                                Text(tr("هذه الميزة غير متاحة الآن"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    tr(reason ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                            HeroKind.IDLE -> {
                                PulsingIcon(icon = Icons.Filled.CloudDownload)
                                Text(tr("حمّل الذكاء مرة واحدة فقط"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    tr("بعد انتهاء التنزيل يعمل سيمو بشكل أسلس بدون أي اتصال بالإنترنت."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    InfoPill(Icons.Filled.Storage, tr("الحجم") + " " + formatSize(totalSize))
                                    InfoPill(Icons.Filled.Wifi, tr("يُفضّل شبكة Wi-Fi"))
                                    InfoPill(Icons.Filled.Notifications, tr("يكمل في الخلفية"))
                                }
                                BouncyButton(onClick = { requestDownload() }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("تنزيل وتفعيل"))
                                }
                            }
                            HeroKind.PARTIAL -> {
                                val frac = if (totalSize > 0L) (partial.toFloat() / totalSize).coerceIn(0f, 1f) else 0f
                                DownloadRing(fraction = frac, caption = tr("متوقف"))
                                Text(
                                    tr("التنزيل متوقف، وسيكمل من حيث توقف دون إعادة البدء."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BouncyButton(onClick = { requestDownload() }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("متابعة التنزيل"))
                                    }
                                    BouncyButton(onClick = { LocalLlmManager.deleteModel() }, outlined = true) {
                                        Icon(Icons.Filled.Delete, null, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            HeroKind.DOWNLOADING -> {
                                val total = if (status.totalBytes > 0L) status.totalBytes else totalSize
                                val frac = if (total > 0L) (status.downloadedBytes.toFloat() / total).coerceIn(0f, 1f) else 0f
                                DownloadRing(fraction = frac, caption = tr("جارٍ التنزيل"), animateSpin = true)
                                Text(
                                    formatSize(status.downloadedBytes) + " / " + formatSize(total),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val remainingText = remainingLabel(total - status.downloadedBytes, status.speedBytesPerSec)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    InfoPill(Icons.Filled.CloudDownload, formatSize(status.speedBytesPerSec) + "/s")
                                    InfoPill(Icons.Filled.Info, remainingText)
                                }
                                Text(
                                    tr("يمكنك مغادرة هذه الشاشة أو إغلاق التطبيق، فالتنزيل يكمل في الخلفية ويظهر تقدّمه في الإشعارات."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                BouncyButton(onClick = { LocalLlmManager.cancelDownload() }, outlined = true, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Filled.Pause, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("إيقاف مؤقت"))
                                }
                            }
                            HeroKind.READY -> {
                                ReadyBadge()
                                Text(tr("الذكاء جاهز على جهازك"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    tr("المساحة المستخدمة") + ": " + formatSize(status.installedBytes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(tr("تشغيل الذكاء بدون إنترنت"), fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (status.enabled) tr("يعمل الآن تلقائياً مع كل سؤال") else tr("متوقف حالياً"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = status.enabled,
                                        enabled = reason == null,
                                        onCheckedChange = { LocalLlmManager.setEnabled(it) }
                                    )
                                }
                                if (reason != null) {
                                    Text(tr(reason), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                                status.diagnostic?.let { d ->
                                    Text(
                                        tr("تعذّر تشغيل الذكاء في آخر محاولة، وسيستخدم سيمو الردود العادية من الموسوعة."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    TextButton(onClick = { detailsOpen = !detailsOpen }) {
                                        Text(if (detailsOpen) tr("إخفاء التفاصيل التقنية") else tr("عرض التفاصيل التقنية"))
                                    }
                                    AnimatedVisibility(
                                        visible = detailsOpen,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(Modifier.padding(10.dp)) {
                                                Text(d, style = MaterialTheme.typography.labelSmall)
                                                TextButton(onClick = { clipboard.setText(AnnotatedString(d)) }) {
                                                    Text(tr("نسخ"))
                                                }
                                            }
                                        }
                                    }
                                }
                                BouncyButton(onClick = { showDeleteConfirm = true }, outlined = true, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Filled.Delete, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("حذف من الجهاز لتوفير المساحة"))
                                }
                            }
                        }
                    }
                }
            }

            status.transfer?.let { TransferCard(it) }

            if (status.phase != LocalLlmManager.Phase.DOWNLOADING && status.transfer == null) {
                ModelPicker(
                    specs = specs,
                    selectedId = spec.id,
                    recommendedId = recommended.id,
                    installedIds = installedIds,
                    totalRamBytes = totalRam,
                    onSelect = { LocalLlmManager.selectModel(it) }
                )
            }

            if (spec.requiresToken && status.phase == LocalLlmManager.Phase.NOT_INSTALLED && status.transfer == null) {
                TokenCard(
                    spec = spec,
                    tokenText = tokenText,
                    visible = tokenVisible,
                    hasBaked = status.hasToken && !status.hasUserToken,
                    onToggleVisible = { tokenVisible = !tokenVisible },
                    onChange = { tokenText = it; LocalLlmManager.setToken(it) },
                    onPaste = {
                        val clip = clipboard.getText()?.text.orEmpty().trim()
                        if (clip.isNotEmpty()) { tokenText = clip; LocalLlmManager.setToken(clip) }
                    },
                    onGetToken = { openLink("https://huggingface.co/settings/tokens") },
                    onLicense = { openLink(spec.licenseUrl.ifBlank { "https://huggingface.co/" + spec.url.substringAfter("huggingface.co/").substringBefore("/resolve") }) }
                )
            }

            if (status.phase != LocalLlmManager.Phase.DOWNLOADING && status.transfer == null) {
                ShareRow(
                    installed = status.phase == LocalLlmManager.Phase.INSTALLED,
                    onImport = { importLauncher.launch(arrayOf("*/*")) },
                    onExport = { exportLauncher.launch(spec.fileName) },
                    onShare = { shareModel() }
                )
            }

            AnimatedVisibility(
                visible = metered && (kind == HeroKind.IDLE || kind == HeroKind.PARTIAL),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                NoteCard(
                    icon = Icons.Filled.Wifi,
                    text = tr("أنت تستخدم بيانات الجوال الآن، والتنزيل كبير الحجم. يُفضّل الاتصال بشبكة Wi-Fi أولاً."),
                    warning = true
                )
            }

            AnimatedVisibility(
                visible = status.errorCode != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val message = when (status.errorCode) {
                    LocalLlmManager.ERR_OFFLINE -> "لا يوجد اتصال بالإنترنت، تحقق من الشبكة ثم أعد المحاولة"
                    LocalLlmManager.ERR_TOKEN_MISSING -> "هذا النموذج يتطلب مفتاح Hugging Face. أدخله في حقل المفتاح أعلاه ثم اضغط تنزيل"
                    LocalLlmManager.ERR_TOKEN_REJECTED -> "المفتاح غير صحيح أو منتهي. أنشئ مفتاحاً جديداً من نوع Read وأدخله من جديد"
                    LocalLlmManager.ERR_LICENSE -> "المفتاح سليم لكن لم يُقبل ترخيص النموذج بعد. اضغط «قبول الترخيص» ووافق في الصفحة ثم أعد المحاولة"
                    LocalLlmManager.ERR_AUTH -> "رُفض الوصول إلى ملف النموذج، تحقق من المفتاح وأعد المحاولة"
                    LocalLlmManager.ERR_NOT_FOUND -> "رابط هذا النموذج لم يعد متاحاً على الخادم. جرّب نموذجاً آخر أو استورده من ملف"
                    LocalLlmManager.ERR_IMPORT_INVALID -> "الملف المختار ليس نموذجاً صالحاً. اختر ملفاً بامتداد .litertlm"
                    LocalLlmManager.ERR_IMPORT_FAILED -> "تعذّر استيراد الملف، تأكد من وجوده وأعد المحاولة"
                    LocalLlmManager.ERR_EXPORT_FAILED -> "تعذّر تصدير النموذج، جرّب مكان حفظ آخر"
                    LocalLlmManager.ERR_SPACE -> "المساحة غير كافية على الجهاز، احذف بعض الملفات ثم أعد المحاولة"
                    LocalLlmManager.ERR_NETWORK -> "انقطع التنزيل، اضغط متابعة وسيكمل من حيث توقف"
                    LocalLlmManager.ERR_SIZE -> "الملف المحمّل غير مكتمل، أعد المحاولة"
                    LocalLlmManager.ERR_CRASHED -> "توقف التشغيل أثناء تحميل النموذج، فعُطّل الذكاء المحلي تلقائياً. أعد التفعيل أو جرّب لاحقاً"
                    else -> "حدث خطأ غير متوقع"
                }
                NoteCard(icon = Icons.Filled.Warning, text = tr(message), warning = true)
            }

            StepsTimeline(current = currentStep)

            FaqBlock()

            if (showAdvanced) {
                AdvancedBlock(
                    open = advancedOpen,
                    onToggle = { advancedOpen = !advancedOpen },
                    canEval = status.phase == LocalLlmManager.Phase.INSTALLED && herbs.isNotEmpty() && !evalRunning,
                    evalRunning = evalRunning,
                    onEval = {
                        evalRunning = true
                        scope.launch {
                            val report = LocalLlmEvalRunner.run(context, herbs)
                            evalRunning = false
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            context.startActivity(Intent.createChooser(send, null))
                        }
                    }
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tr("حذف الذكاء من الجهاز؟")) },
            text = { Text(tr("سيُحذف الملف المنزّل وتتوفر المساحة، ويمكنك تنزيله مجدداً في أي وقت.")) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    LocalLlmManager.deleteModel()
                }) { Text(tr("حذف"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(tr("إلغاء")) } }
        )
    }
}

@Composable
private fun remainingLabel(remainingBytes: Long, speed: Long): String {
    if (speed <= 0L || remainingBytes <= 0L) return tr("جارٍ الحساب…")
    val seconds = remainingBytes / speed
    return when {
        seconds < 60L -> tr("أقل من دقيقة")
        seconds < 3600L -> tr("المتبقي") + " " + (seconds / 60L + 1L) + " " + tr("دقيقة")
        else -> tr("المتبقي") + " " + String.format(Locale.US, "%.1f", seconds / 3600.0) + " " + tr("ساعة")
    }
}

@Composable
private fun StatusPill(kind: HeroKind, enabled: Boolean) {
    val label = when (kind) {
        HeroKind.BLOCKED -> tr("غير متاح")
        HeroKind.IDLE -> tr("غير مفعّل")
        HeroKind.PARTIAL -> tr("متوقف")
        HeroKind.DOWNLOADING -> tr("جارٍ التنزيل")
        HeroKind.READY -> if (enabled) tr("يعمل") else tr("جاهز")
    }
    val color by animateColorAsState(
        targetValue = when (kind) {
            HeroKind.READY -> if (enabled) Color(0xFF2E7D32) else Color(0xFF1565C0)
            HeroKind.DOWNLOADING -> Color(0xFFEF6C00)
            HeroKind.BLOCKED -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(300),
        label = "pillColor"
    )
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.14f)) {
        AnimatedContent(targetState = label, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "pillText") { text ->
            Text(
                text,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun PulsingIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val smooth = rememberSmoothMotionAllowed()
    val primary = MaterialTheme.colorScheme.primary
    val glow = if (smooth) {
        val t = rememberInfiniteTransition(label = "idleGlow")
        val v by t.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(tween(1500, easing = AppMotion.Smooth), RepeatMode.Reverse),
            label = "idleGlowScale"
        )
        v
    } else 1f
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
        Box(
            Modifier
                .size(64.dp)
                .scale(glow)
                .clip(CircleShape)
                .background(primary.copy(alpha = 0.16f))
        )
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(primary, MaterialTheme.colorScheme.tertiary))),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun ReadyBadge() {
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.2f,
        animationSpec = AppMotion.bouncy(),
        label = "readyScale"
    )
    Box(
        Modifier
            .size(60.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(Color(0xFF2E7D32).copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(38.dp))
    }
}

@Composable
private fun InfoPill(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun NoteCard(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, warning: Boolean) {
    val tint = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(shape = RoundedCornerShape(16.dp), color = tint.copy(alpha = 0.10f), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun BouncyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressScale by rememberPressScale(source)
    val scaled = modifier.scale(pressScale)
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            modifier = scaled,
            enabled = enabled,
            interactionSource = source,
            shape = RoundedCornerShape(16.dp),
            content = content
        )
    } else {
        Button(
            onClick = onClick,
            modifier = scaled,
            enabled = enabled,
            interactionSource = source,
            shape = RoundedCornerShape(16.dp),
            content = content
        )
    }
}

@Composable
private fun DownloadRing(fraction: Float, caption: String, animateSpin: Boolean = false) {
    val animated by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(700, easing = AppMotion.Smooth),
        label = "ringFraction"
    )
    val smooth = rememberSmoothMotionAllowed()
    val spin = if (animateSpin && smooth) {
        val t = rememberInfiniteTransition(label = "ringSpin")
        val v by t.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing)),
            label = "ringSpinValue"
        )
        v
    } else 0f
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val track = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(150.dp)) {
        Canvas(Modifier.size(150.dp)) {
            val stroke = 13.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            if (animateSpin) {
                rotateDraw(spin) {
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Color.Transparent, primary.copy(alpha = 0.22f), Color.Transparent)),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke * 1.9f, cap = StrokeCap.Round)
                    )
                }
            }
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            rotateDraw(-90f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(primary, tertiary, primary)),
                    startAngle = 0f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                String.format(Locale.US, "%d%%", (animated * 100f).toInt()),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StepsTimeline(current: Int) {
    val titles = listOf(
        tr("اضغط «تنزيل وتفعيل»"),
        tr("اسمح بالإشعارات"),
        tr("استمر باستخدام هاتفك"),
        tr("جاهز للعمل")
    )
    val details = listOf(
        tr("خطوة واحدة فقط، ولا تحتاج إلى أي إعدادات إضافية."),
        tr("حتى ترى تقدّم التنزيل وتوقفه مؤقتاً من شريط الإشعارات."),
        tr("التنزيل يكمل في الخلفية حتى لو خرجت من التطبيق أو أطفأت الشاشة."),
        tr("يعمل الذكاء على جهازك مباشرة وبدون إنترنت.")
    )
    val smooth = rememberSmoothMotionAllowed()
    val pulse = if (smooth) {
        val t = rememberInfiniteTransition(label = "stepPulse")
        val v by t.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900, easing = AppMotion.Smooth), RepeatMode.Reverse),
            label = "stepPulseValue"
        )
        v
    } else 0.7f
    val primary = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.surfaceVariant
    val lineInactive = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)

    Column(Modifier.fillMaxWidth()) {
        Text(tr("كيف يتم التنزيل؟"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        titles.forEachIndexed { i, title ->
            val done = current > i
            val active = current == i
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val container by animateColorAsState(
                        targetValue = if (done) primary else if (active) primary.copy(alpha = 0.18f) else inactive,
                        animationSpec = tween(400),
                        label = "stepColor$i"
                    )
                    val markerScale by animateFloatAsState(
                        targetValue = if (active) 1.12f else 1f,
                        animationSpec = AppMotion.bouncy(),
                        label = "stepScale$i"
                    )
                    Box(
                        Modifier
                            .size(28.dp)
                            .scale(markerScale)
                            .clip(CircleShape)
                            .background(container)
                            .then(if (active) Modifier.border(2.dp, primary.copy(alpha = pulse), CircleShape) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        if (done) {
                            Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                        } else {
                            Text(
                                (i + 1).toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (i < titles.lastIndex) {
                        val line by animateColorAsState(
                            targetValue = if (done) primary else lineInactive,
                            animationSpec = tween(500),
                            label = "stepLine$i"
                        )
                        Box(Modifier.width(2.dp).weight(1f).background(line))
                    }
                }
                Column(Modifier.padding(bottom = 14.dp).weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (active || done) FontWeight.SemiBold else FontWeight.Normal
                    )
                    Text(
                        details[i],
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FaqBlock() {
    var open by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (open) 180f else 0f, animationSpec = tween(300), label = "faqArrow")
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = !open }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(tr("أسئلة شائعة"), modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Icon(Icons.Filled.ExpandMore, null, modifier = Modifier.rotate(rotation))
            }
            AnimatedVisibility(visible = open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    FaqItem(
                        tr("ما هذا الذكاء؟"),
                        tr("نموذج ذكاء صغير يُحفظ على جهازك ويساعد سيمو على كتابة الإجابة بأسلوب سلس. المعلومات نفسها تبقى من الموسوعة فقط.")
                    )
                    FaqItem(
                        tr("هل يستهلك الإنترنت؟"),
                        tr("فقط أثناء التنزيل لمرة واحدة. بعدها يعمل بدون أي اتصال.")
                    )
                    FaqItem(
                        tr("ماذا لو انقطع التنزيل؟"),
                        tr("لا تقلق، اضغط متابعة وسيكمل من حيث توقف بدون إعادة البدء.")
                    )
                    FaqItem(
                        tr("هل يبطّئ هاتفي؟"),
                        tr("يعمل فقط أثناء ردّ سيمو ويُفرَّغ من الذاكرة بعد الخروج من الشاشة. ويمكنك إيقافه أو حذفه في أي وقت.")
                    )
                }
            }
        }
    }
}

@Composable
private fun FaqItem(question: String, answer: String) {
    Column {
        Text(question, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(answer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AdvancedBlock(
    open: Boolean,
    onToggle: () -> Unit,
    canEval: Boolean,
    evalRunning: Boolean,
    onEval: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onToggle() }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Tune, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(tr("خيارات المطوّر"), modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            }
            AnimatedVisibility(visible = open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    OutlinedButton(enabled = canEval, onClick = onEval) {
                        Text(if (evalRunning) tr("جارٍ الاختبار...") else tr("اختبار مقارنة النماذج (30 سؤالاً)"))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelPicker(
    specs: List<LocalModelSpec>,
    selectedId: String,
    recommendedId: String,
    installedIds: Set<String>,
    totalRamBytes: Long,
    onSelect: (String) -> Unit
) {
    val ramGb = String.format(Locale.US, "%.1f", totalRamBytes / (1024.0 * 1024.0 * 1024.0))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("اختر النموذج"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            tr("مرتّبة من الأخف إلى الأقوى حسب استهلاك الذاكرة (الرام). ذاكرة هاتفك") + ": " + ramGb + " GB",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        specs.forEach { m ->
            val selected = m.id == selectedId
            val fits = totalRamBytes <= 0L || totalRamBytes >= m.minTotalRamMb * 1024L * 1024L
            val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(if (selected) 1.5.dp else 1.dp, border.copy(alpha = if (selected) 1f else 0.5f), RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelect(m.id) }
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected, onClick = { onSelect(m.id) })
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(m.label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            tr("الحجم") + " " + formatSize(m.approxSizeMb * 1024L * 1024L) + "  ·  " +
                                tr("يحتاج رام") + " " + String.format(Locale.US, "%.1f", m.minTotalRamMb / 1024.0) + "+ GB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (m.id == recommendedId) Tag(tr("مقترح لهاتفك"), Color(0xFF2E7D32))
                            if (m.id in installedIds) Tag(tr("مثبّت"), Color(0xFF1565C0))
                            if (m.requiresToken) Tag(tr("يحتاج مفتاح"), Color(0xFFEF6C00))
                            if (m.isCustom) Tag(tr("مستورد"), Color(0xFF6A1B9A))
                            if (!fits) Tag(tr("ذاكرتك لا تكفي"), MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.14f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun TokenCard(
    spec: LocalModelSpec,
    tokenText: String,
    visible: Boolean,
    hasBaked: Boolean,
    onToggleVisible: () -> Unit,
    onChange: (String) -> Unit,
    onPaste: () -> Unit,
    onGetToken: () -> Unit,
    onLicense: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFEF6C00).copy(alpha = 0.10f),
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Key, null, tint = Color(0xFFEF6C00), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("هذا النموذج يحتاج مفتاح تنزيل"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            }
            Text(
                tr("نموذج") + " " + spec.label + " " + tr("مقيّد بترخيص Gemma على Hugging Face. أنشئ مفتاحاً مجانياً (نوع Read)، ووافق على ترخيص النموذج مرة واحدة، ثم الصق المفتاح هنا."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (hasBaked && tokenText.isBlank()) {
                Text(
                    tr("يوجد مفتاح افتراضي مدمج في التطبيق وسيُستخدم، ويمكنك إدخال مفتاحك الخاص بدلاً منه."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedTextField(
                value = tokenText,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Hugging Face Token (hf_...)") },
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = onToggleVisible) {
                        Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, null, modifier = Modifier.size(20.dp))
                    }
                }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPaste, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.ContentPaste, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("لصق"), maxLines = 1)
                }
                OutlinedButton(onClick = onGetToken, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Text(tr("الحصول على مفتاح"), maxLines = 1)
                }
            }
            OutlinedButton(onClick = onLicense, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text(tr("قبول ترخيص النموذج"))
            }
        }
    }
}

@Composable
private fun ShareRow(installed: Boolean, onImport: () -> Unit, onExport: () -> Unit, onShare: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("استيراد وتصدير النماذج"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            tr("شارك النموذج المنزّل مع هاتف آخر بدون إنترنت، أو استورد ملف نموذج (.litertlm) وصلك من شخص آخر."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Filled.FileDownload, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("استيراد"), maxLines = 1)
            }
            if (installed) {
                OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.FileUpload, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("تصدير"), maxLines = 1)
                }
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.Share, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("مشاركة"), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TransferCard(t: LocalLlmManager.Transfer) {
    val frac = if (t.totalBytes > 0L) (t.doneBytes.toFloat() / t.totalBytes).coerceIn(0f, 1f) else 0f
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (t.isImport) tr("جارٍ استيراد النموذج…") else tr("جارٍ تصدير النموذج…"),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall
            )
            if (t.totalBytes > 0L) LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                formatSize(t.doneBytes) + (if (t.totalBytes > 0L) " / " + formatSize(t.totalBytes) else ""),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                tr("أبقِ التطبيق مفتوحاً حتى ينتهي النسخ."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
