package com.salman.herbalencyclopedia.data.ai.local

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.Build
import com.salman.herbalencyclopedia.data.ai.hasActiveInternetConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

object LocalLlmManager {

    enum class Phase { NOT_INSTALLED, DOWNLOADING, INSTALLED }

    data class Status(
        val phase: Phase = Phase.NOT_INSTALLED,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val errorCode: String? = null,
        val enabled: Boolean = false,
        val modelId: String = LocalLlmModels.default.id,
        val installedBytes: Long = 0L,
        val hasToken: Boolean = false,
        val diagnostic: String? = null,
        val partialBytes: Long = 0L,
        val speedBytesPerSec: Long = 0L,
        val hasUserToken: Boolean = false,
        val transfer: Transfer? = null
    )

    /** نسخ ملف نموذج من/إلى ملفات الجهاز (استيراد أو تصدير). */
    data class Transfer(val isImport: Boolean, val doneBytes: Long, val totalBytes: Long)

    private const val MIN_AVAILABLE_RAM_BYTES = 250L * 1024 * 1024
    private const val MIN_VALID_FILE_BYTES = 20L * 1024 * 1024
    /** أقصى انتظار لانتهاء توليد جارٍ قبل إغلاق المحرك. */
    private const val CLOSE_WAIT_MS = 20_000L

    const val ERR_OFFLINE = "offline"
    const val ERR_AUTH = "auth"
    const val ERR_SPACE = "space"
    const val ERR_NETWORK = "network"
    const val ERR_SIZE = "size"
    const val ERR_OTHER = "other"
    const val ERR_CRASHED = "crashed"
    const val ERR_TOKEN_MISSING = "token_missing"
    const val ERR_TOKEN_REJECTED = "token_rejected"
    const val ERR_LICENSE = "license"
    const val ERR_NOT_FOUND = "not_found"
    const val ERR_IMPORT_INVALID = "import_invalid"
    const val ERR_IMPORT_FAILED = "import_failed"
    const val ERR_EXPORT_FAILED = "export_failed"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadMutex = Mutex()
    private val downloader = LocalLlmDownloader()
    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    @Volatile private var appContext: Context? = null
    @Volatile private var store: LocalLlmStore? = null
    @Volatile private var engine: LocalLlmEngine? = null
    private var downloadJob: Job? = null

    /** عدد عمليات التوليد الجارية على النموذج؛ لا يُغلق المحرك الأصلي ما دام أكبر من صفر. */
    private val activeUses = AtomicInteger(0)
    @Volatile private var idleJob: Job? = null

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        val created = LocalLlmStore(context.applicationContext)
        store = created
        if (created.loadInProgress) {
            created.loadInProgress = false
            created.enabled = false
            created.gpuDisabled = true
            _status.value = _status.value.copy(errorCode = ERR_CRASHED)
        }
        scope.launch { refresh() }
    }

    fun budget(): LocalLlmGate.Budget =
        appContext?.let { LocalLlmGate.budget(it) } ?: LocalLlmGate.HIGH

    private fun systemLowMemory(): Boolean {
        val am = appContext?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return try {
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            info.lowMemory
        } catch (e: Exception) {
            false
        }
    }

    private fun ctx(): Context = appContext ?: throw IllegalStateException("LocalLlmManager not initialised")

    fun selectedSpec(): LocalModelSpec = LocalLlmModels.byId(store?.modelId)

    fun totalRamBytes(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem
    }

    fun recommendedSpec(context: Context): LocalModelSpec =
        LocalLlmModels.recommendedFor(totalRamBytes(context), token().isNotBlank())

    /** كل النماذج مرتبة من الأضعف للأقوى، ثم النماذج المستوردة من ملفات المستخدم. */
    fun availableSpecs(): List<LocalModelSpec> {
        val dir = File(appContext?.filesDir ?: return LocalLlmModels.all, "local_llm")
        val known = LocalLlmModels.all.map { it.fileName }.toSet()
        val custom = (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".litertlm") && it.name !in known && it.length() >= MIN_VALID_FILE_BYTES }
            .sortedBy { it.length() }
            .map { LocalLlmModels.custom(it.name, it.length()) }
        return LocalLlmModels.all + custom
    }

    fun modelFile(spec: LocalModelSpec): File = File(File(ctx().filesDir, "local_llm"), spec.fileName)

    fun partFile(spec: LocalModelSpec): File = File(File(ctx().filesDir, "local_llm"), spec.fileName + ".part")

    fun isInstalled(spec: LocalModelSpec): Boolean {
        val f = modelFile(spec)
        return f.exists() && f.length() >= MIN_VALID_FILE_BYTES
    }

    fun installedBytes(spec: LocalModelSpec): Long = if (isInstalled(spec)) modelFile(spec).length() else 0L

    fun supportReason(context: Context, ecoMode: Boolean, spec: LocalModelSpec = selectedSpec()): String? {
        if (!LocalLlmGate.isSupportedAbi()) return "الجهاز غير مدعوم: يتطلب معالج ARM بـ64 بت"
        if (LocalLlmGate.isWeakDevice(context)) return "الجهاز ضعيف الذاكرة"
        if (LocalLlmGate.totalRamMb(context) < spec.minTotalRamMb) {
            return "ذاكرة الجهاز لا تكفي لهذا النموذج (يحتاج نحو " + String.format(java.util.Locale.US, "%.1f", spec.minTotalRamMb / 1024.0) + " غيغابايت). اختر نموذجاً أخف"
        }
        if (ecoMode) return "غير متاح في وضع الأداء الاقتصادي"
        return null
    }

    fun refresh() {
        val st = store ?: return
        val spec = LocalLlmModels.byId(st.modelId)
        val current = _status.value
        val downloading = current.phase == Phase.DOWNLOADING
        _status.value = current.copy(
            phase = if (downloading) Phase.DOWNLOADING else if (isInstalled(spec)) Phase.INSTALLED else Phase.NOT_INSTALLED,
            enabled = st.enabled,
            modelId = spec.id,
            installedBytes = installedBytes(spec),
            hasToken = token().isNotBlank(),
            hasUserToken = userToken().isNotBlank(),
            partialBytes = if (isInstalled(spec)) 0L else partFile(spec).let { if (it.exists()) it.length() else 0L }
        )
    }

    fun setEnabled(value: Boolean) {
        store?.enabled = value
        if (!value) release()
        scope.launch { refresh() }
    }

    fun selectModel(id: String) {
        val st = store ?: return
        if (st.modelId == id) return
        cancelDownload()
        release()
        st.modelId = id
        _status.value = _status.value.copy(errorCode = null, downloadedBytes = 0L, totalBytes = 0L)
        scope.launch { refresh() }
    }

    fun setToken(token: String) {
        store?.hfToken = token
        scope.launch { refresh() }
    }

    /** المفتاح الذي أدخله المستخدم فقط (لا يشمل المفتاح المدمج وقت البناء). */
    fun userToken(): String = store?.hfToken ?: ""

    fun token(): String = (store?.hfToken ?: "").ifBlank { LocalLlmSecrets.HF_TOKEN }

    fun startDownload() {
        val st = store ?: return
        if (_status.value.phase == Phase.DOWNLOADING) return
        val spec = LocalLlmModels.byId(st.modelId)
        if (spec.isCustom || spec.url.isBlank()) return
        if (spec.requiresToken && token().isBlank()) {
            _status.value = _status.value.copy(errorCode = ERR_TOKEN_MISSING)
            return
        }
        if (!hasActiveInternetConnection(ctx())) {
            _status.value = _status.value.copy(errorCode = ERR_OFFLINE)
            return
        }
        _status.value = _status.value.copy(
            phase = Phase.DOWNLOADING,
            errorCode = null,
            downloadedBytes = if (partFile(spec).exists()) partFile(spec).length() else 0L,
            totalBytes = spec.approxSizeMb * 1024L * 1024L,
            speedBytesPerSec = 0L
        )
        LocalLlmDownloadService.start(ctx())
        downloadJob = scope.launch {
            try {
                var lastTs = System.currentTimeMillis()
                var lastBytes = _status.value.downloadedBytes
                downloader.download(spec, token(), modelFile(spec)) { done, total ->
                    val now = System.currentTimeMillis()
                    val dt = now - lastTs
                    var speed = _status.value.speedBytesPerSec
                    if (dt >= 1000L) {
                        val instant = ((done - lastBytes) * 1000L / dt).coerceAtLeast(0L)
                        speed = if (speed == 0L) instant else (speed * 0.7 + instant * 0.3).toLong()
                        lastTs = now
                        lastBytes = done
                    }
                    _status.value = _status.value.copy(downloadedBytes = done, totalBytes = total, speedBytesPerSec = speed)
                }
                _status.value = _status.value.copy(phase = Phase.NOT_INSTALLED, errorCode = null, speedBytesPerSec = 0L)
                st.enabled = true
                refresh()
            } catch (e: CancellationException) {
                _status.value = _status.value.copy(phase = Phase.NOT_INSTALLED, speedBytesPerSec = 0L)
                refresh()
                throw e
            } catch (e: LocalLlmDownloader.DownloadException) {
                val code = when (e.kind) {
                    LocalLlmDownloader.DownloadException.Kind.AUTH -> when {
                        token().isBlank() -> ERR_TOKEN_MISSING
                        e.httpCode == 403 -> ERR_LICENSE
                        else -> ERR_TOKEN_REJECTED
                    }
                    LocalLlmDownloader.DownloadException.Kind.NO_SPACE -> ERR_SPACE
                    LocalLlmDownloader.DownloadException.Kind.NETWORK -> ERR_NETWORK
                    LocalLlmDownloader.DownloadException.Kind.SIZE_MISMATCH -> ERR_SIZE
                    LocalLlmDownloader.DownloadException.Kind.HTTP -> if (e.httpCode == 404) ERR_NOT_FOUND else ERR_NETWORK
                }
                _status.value = _status.value.copy(phase = Phase.NOT_INSTALLED, errorCode = code, speedBytesPerSec = 0L)
                refresh()
            } catch (e: Throwable) {
                _status.value = _status.value.copy(phase = Phase.NOT_INSTALLED, errorCode = ERR_OTHER, speedBytesPerSec = 0L)
                refresh()
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun deleteModel() {
        val st = store ?: return
        val spec = LocalLlmModels.byId(st.modelId)
        cancelDownload()
        release()
        scope.launch {
            runCatching { modelFile(spec).delete() }
            runCatching { partFile(spec).delete() }
            st.enabled = false
            if (spec.isCustom) st.modelId = recommendedSpec(ctx()).id
            _status.value = _status.value.copy(
                phase = Phase.NOT_INSTALLED, errorCode = null, downloadedBytes = 0L, totalBytes = 0L, speedBytesPerSec = 0L
            )
            refresh()
        }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        ctx().contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun sourceSize(uri: Uri): Long = runCatching {
        ctx().contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
        }
    }.getOrNull() ?: -1L

    private fun setTransfer(t: Transfer?, error: String? = _status.value.errorCode) {
        _status.value = _status.value.copy(transfer = t, errorCode = error)
    }

    /** يستورد ملف نموذج (.litertlm) من ملفات الجهاز، ويحدّده ويفعّله عند النجاح. */
    fun importModel(uri: Uri) {
        if (_status.value.transfer != null || _status.value.phase == Phase.DOWNLOADING) return
        val st = store ?: return
        scope.launch {
            val rawName = displayName(uri)?.substringAfterLast('/')?.trim().orEmpty()
            val safeName = rawName.replace(Regex("[^A-Za-z0-9._\\-]"), "_")
            if (safeName.isBlank() || !safeName.lowercase().endsWith(".litertlm")) {
                setTransfer(null, ERR_IMPORT_INVALID)
                return@launch
            }
            val known = LocalLlmModels.all.firstOrNull { it.fileName.equals(safeName, ignoreCase = true) }
            val spec = known ?: LocalLlmModels.custom(safeName)
            val dir = File(ctx().filesDir, "local_llm").apply { mkdirs() }
            val target = File(dir, spec.fileName)
            val part = File(dir, spec.fileName + ".part")
            val total = sourceSize(uri)
            if (total in 0 until MIN_VALID_FILE_BYTES) {
                setTransfer(null, ERR_IMPORT_INVALID)
                return@launch
            }
            if (total > 0 && downloader.freeBytes(dir) < total + 150L * 1024 * 1024) {
                setTransfer(null, ERR_SPACE)
                return@launch
            }
            cancelDownload()
            release()
            setTransfer(Transfer(true, 0L, total), null)
            try {
                ctx().contentResolver.openInputStream(uri)?.use { input ->
                    java.io.FileOutputStream(part).use { out ->
                        val buffer = ByteArray(256 * 1024)
                        var done = 0L
                        var last = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            done += read
                            val now = System.currentTimeMillis()
                            if (now - last >= 300L) {
                                last = now
                                setTransfer(Transfer(true, done, total))
                            }
                        }
                        out.flush()
                    }
                } ?: throw IOException("open")
                if (part.length() < MIN_VALID_FILE_BYTES) {
                    part.delete()
                    setTransfer(null, ERR_IMPORT_INVALID)
                    return@launch
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) throw IOException("rename")
                st.modelId = spec.id
                st.enabled = true
                setTransfer(null, null)
                refresh()
            } catch (e: CancellationException) {
                runCatching { part.delete() }
                setTransfer(null)
                throw e
            } catch (e: Throwable) {
                runCatching { part.delete() }
                setTransfer(null, if (e.message?.contains("ENOSPC", true) == true) ERR_SPACE else ERR_IMPORT_FAILED)
            }
        }
    }

    /** ينسخ النموذج المثبّت إلى مكان يختاره المستخدم (ملفات الجهاز أو السحابة). */
    fun exportModel(uri: Uri) {
        if (_status.value.transfer != null) return
        val spec = selectedSpec()
        if (!isInstalled(spec)) return
        val source = modelFile(spec)
        scope.launch {
            val total = source.length()
            setTransfer(Transfer(false, 0L, total), null)
            try {
                ctx().contentResolver.openOutputStream(uri, "w")?.use { out ->
                    source.inputStream().use { input ->
                        val buffer = ByteArray(256 * 1024)
                        var done = 0L
                        var last = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            done += read
                            val now = System.currentTimeMillis()
                            if (now - last >= 300L) {
                                last = now
                                setTransfer(Transfer(false, done, total))
                            }
                        }
                        out.flush()
                    }
                } ?: throw IOException("open")
                setTransfer(null, null)
            } catch (e: CancellationException) {
                setTransfer(null)
                throw e
            } catch (e: Throwable) {
                runCatching { ctx().contentResolver.delete(uri, null, null) }
                setTransfer(null, ERR_EXPORT_FAILED)
            }
        }
    }

    /**
     * Called when eco mode is on or the device is too weak: stop everything heavy.
     * The saved enabled flag is only cleared on weak devices so an eco toggle never loses the user's choice.
     */
    fun onFeatureUnavailable(context: Context, disable: Boolean = LocalLlmGate.isWeakDevice(context)) {
        val st = store ?: return
        if (_status.value.phase == Phase.DOWNLOADING) cancelDownload()
        if (disable && st.enabled) st.enabled = false
        release()
        scope.launch { refresh() }
    }

    fun clearError() {
        _status.value = _status.value.copy(errorCode = null)
    }

    fun isUsable(context: Context, ecoMode: Boolean): Boolean {
        val st = store ?: return false
        if (!st.enabled) return false
        if (!LocalLlmGate.isAvailable(context, ecoMode)) return false
        if (supportReason(context, ecoMode) != null) return false
        return isInstalled(LocalLlmModels.byId(st.modelId))
    }

    private fun hasMemoryHeadroom(spec: LocalModelSpec): Boolean {
        val am = ctx().getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return true
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        // availMem يقيس المتاح حالياً فقط، والنظام يحرّر ذاكرة التطبيقات الخلفية عند الحاجة،
        // لذلك نرفض فقط إذا كان النظام نفسه في وضع نقص الذاكرة والمتاح أقل من المطلوب.
        val needed = maxOf(MIN_AVAILABLE_RAM_BYTES, spec.approxSizeMb * 1024L * 1024L * 6 / 10)
        return !(info.lowMemory && info.availMem < needed)
    }

    suspend fun loadIfNeeded(): LocalLlmEngine? = withContext(Dispatchers.IO) {
        loadMutex.withLock {
            idleJob?.cancel()
            val current = engine
            if (current != null && current.isLoaded) {
                activeUses.incrementAndGet()
                return@withLock current
            }
            val spec = selectedSpec()
            if (!isInstalled(spec)) return@withLock null
            if (!hasMemoryHeadroom(spec)) {
                // نمنح النظام لحظة لتحرير ذاكرة الخلفية ثم نعيد المحاولة مرة واحدة
                kotlinx.coroutines.delay(1500)
                if (!hasMemoryHeadroom(spec)) {
                    report("low_memory")
                    return@withLock null
                }
            }
            try {
                val created = current ?: LiteRtLmEngine(ctx())
                store?.loadInProgress = true
                created.load(modelFile(spec).absolutePath, spec.preferGpu && store?.gpuDisabled != true, budget().maxTokens)
                store?.loadInProgress = false
                engine = created
                activeUses.incrementAndGet()
                created
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                store?.loadInProgress = false
                report("load_error: " + (e.message ?: e.javaClass.simpleName))
                engine?.release()
                engine = null
                null
            }
        }
    }

    fun report(reason: String?) {
        _status.value = _status.value.copy(diagnostic = reason)
    }

    /** يجب استدعاؤها مرة لكل loadIfNeeded() ناجح، بعد انتهاء التوليد (حتى عند الفشل أو الإلغاء). */
    fun endUse() {
        if (activeUses.decrementAndGet() <= 0) {
            activeUses.set(0)
            idleJob?.cancel()
            if (systemLowMemory()) {
                release()
                return
            }
            val idleMs = budget().idleUnloadMs
            idleJob = scope.launch {
                delay(idleMs)
                if (activeUses.get() == 0) release()
            }
        }
    }

    /**
     * تفريغ النموذج من الذاكرة بأمان: لا يحجب الواجهة أبداً، ولا يغلق المحرك الأصلي أثناء توليد جارٍ
     * (كان الإغلاق وسط التوليد، ومن الخيط الرئيسي، سبب التعليق). نفصل المحرك فوراً ثم نغلقه
     * بعد انتهاء الاستخدام، وأي تحميل جديد ينتظر انتهاء الإغلاق.
     */
    fun release() {
        val detached = engine ?: return
        engine = null
        scope.launch {
            loadMutex.withLock {
                val deadline = System.currentTimeMillis() + CLOSE_WAIT_MS
                while (activeUses.get() > 0 && System.currentTimeMillis() < deadline) delay(200)
                runCatching { detached.release() }
            }
        }
    }
}
