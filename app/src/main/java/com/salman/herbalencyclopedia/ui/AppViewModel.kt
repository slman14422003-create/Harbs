package com.salman.herbalencyclopedia.ui

import com.salman.herbalencyclopedia.data.model.UnansweredQuestion
import com.salman.herbalencyclopedia.data.model.WebHerb
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salman.herbalencyclopedia.BuildConfig
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.HerbCategoryLookup
import com.salman.herbalencyclopedia.data.ai.TrainedExample
import com.salman.herbalencyclopedia.data.model.AppUpdateConfig
import com.salman.herbalencyclopedia.data.model.AppUpdateInfo
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.BlockedUser
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Feedback
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.repository.AppContainer
import com.salman.herbalencyclopedia.data.repository.HerbRepository
import com.salman.herbalencyclopedia.data.repository.PreferencesRepository
import com.salman.herbalencyclopedia.data.update.UpdateDownloadService
import com.salman.herbalencyclopedia.data.update.UpdateDownloadState
import com.salman.herbalencyclopedia.data.update.UpdateDownloadStatus
import com.salman.herbalencyclopedia.data.update.UpdateNotifier
import com.salman.herbalencyclopedia.ui.util.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await
import com.salman.herbalencyclopedia.data.image.GithubImageUploader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class UiState(
    val herbs: List<Herb> = emptyList(),
    val categories: List<Category> = emptyList(),
    val blends: List<Blend> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data object Checking : UpdateCheckState()
    data object UpToDate : UpdateCheckState()
    data class Available(val info: AppUpdateInfo) : UpdateCheckState()
    data class Error(val message: String) : UpdateCheckState()
}

class AppViewModel(private val container: AppContainer) : ViewModel() {

    companion object {

        private const val CATALOG_SYNC_TIMEOUT_MS = 40_000L

        private const val MAX_CATALOG_SYNC_ATTEMPTS = 3

        private const val CATALOG_SYNC_RETRY_DELAY_MS = 1_500L
        private const val CATALOG_FORCE_REFRESH_MS = 7L * 24 * 60 * 60 * 1000
        private const val VERSION_CHECK_TIMEOUT_MS = 8_000L
        private const val CATALOG_CACHE_SAVE_DELAY_MS = 1_500L
        private const val SYNC_START_FRACTION = 0.03f
        private const val SYNC_WEIGHT_CATEGORIES = 0.15f
        private const val SYNC_WEIGHT_HERBS = 0.62f
        private const val SYNC_WEIGHT_BLENDS = 0.15f
        private const val SYNC_MAX_BEFORE_DONE = 0.97f
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _rawCategories = MutableStateFlow<List<Category>>(emptyList())
    private val _rawHerbs = MutableStateFlow<List<Herb>>(emptyList())
    private val _rawBlends = MutableStateFlow<List<Blend>>(emptyList())

    private val _syncProgress = MutableStateFlow(SyncProgress())
    val syncProgress: StateFlow<SyncProgress> = _syncProgress.asStateFlow()

    private var syncJob: Job? = null
    private var adminSyncJob: Job? = null

    private var blendsSyncJob: Job? = null

    val favoriteIds: StateFlow<Set<String>> = container.preferencesRepository.favoriteIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val webHerbs: StateFlow<List<WebHerb>> = container.semoWebHerbRepository.observeAll()
        .catch {  }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun contributeWebHerb(herb: WebHerb) {
        viewModelScope.launch { container.semoWebHerbRepository.contribute(herb) }
    }

    fun logUnansweredQuestion(question: String) {
        viewModelScope.launch { container.semoWebHerbRepository.logUnanswered(question) }
    }

    val unansweredQuestions: StateFlow<List<UnansweredQuestion>> =
        container.semoWebHerbRepository.observeUnanswered()
            .catch { }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun promoteWebHerb(web: WebHerb, onDone: (Boolean, String?) -> Unit) {
        val herb = web.copy(approved = true).toHerb()
        if (herb == null) { onDone(false, null); return }
        viewModelScope.launch {
            try {
                container.herbRepository.addHerb(herb.copy(id = ""))
                container.semoWebHerbRepository.delete(web.id)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    fun approveWebHerb(id: String) { viewModelScope.launch { container.semoWebHerbRepository.approve(id) } }
    fun deleteWebHerb(id: String) { viewModelScope.launch { container.semoWebHerbRepository.delete(id) } }
    fun deleteUnanswered(id: String) { viewModelScope.launch { container.semoWebHerbRepository.deleteUnanswered(id) } }

    val appLanguage: StateFlow<AppLanguage> = container.preferencesRepository.appLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppLanguage.ARABIC)

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch { container.preferencesRepository.setAppLanguage(language) }
    }

    var isLoggedIn by mutableStateOf(container.authRepository.isAdmin)
        private set
    var isAdmin by mutableStateOf(container.authRepository.isAdmin)
        private set

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    val downloadState: StateFlow<UpdateDownloadState> = UpdateDownloadStatus.state

    private val _updateConfig = MutableStateFlow(AppUpdateConfig())
    val updateConfigState: StateFlow<AppUpdateConfig> = _updateConfig.asStateFlow()

    private suspend fun readAppVersion(context: Context): Pair<Int, String> = withContext(Dispatchers.IO) {
        val pkgInfo = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val versionName = pkgInfo?.versionName ?: "0.0.0"
        val versionCode = if (Build.VERSION.SDK_INT >= 28) {
            (pkgInfo?.longVersionCode ?: 0L).toInt()
        } else {
            @Suppress("DEPRECATION") (pkgInfo?.versionCode ?: 0)
        }
        versionCode to versionName
    }

    fun checkForUpdate(context: Context) {
        if (_updateState.value == UpdateCheckState.Checking) return
        viewModelScope.launch {
            _updateState.value = UpdateCheckState.Checking
            val (versionCode, versionName) = readAppVersion(context)
            val result = runCatching { container.updateRepository.checkForUpdate(versionCode, versionName) }
            _updateState.value = result.fold(
                onSuccess = { info -> if (info != null) UpdateCheckState.Available(info) else UpdateCheckState.UpToDate },
                onFailure = { e -> UpdateCheckState.Error(e.localizedMessage ?: "تعذّر التحقق من التحديثات") }
            )
        }
    }

    private fun checkForUpdateSilently() {
        viewModelScope.launch {
            val context = container.appContext
            val (versionCode, versionName) = readAppVersion(context)
            val info = runCatching { container.updateRepository.checkForUpdate(versionCode, versionName) }
                .getOrNull() ?: return@launch

            if (_updateState.value !is UpdateCheckState.Checking) {
                _updateState.value = UpdateCheckState.Available(info)
            }

            val lastNotified = runCatching { container.preferencesRepository.getLastNotifiedUpdateVersion() }.getOrNull()
            if (lastNotified != info.versionName) {
                UpdateNotifier.notifyUpdateAvailable(context, info)
                runCatching { container.preferencesRepository.setLastNotifiedUpdateVersion(info.versionName) }
            }
        }
    }

    private var lastUpdateInfo: AppUpdateInfo? = null

    fun downloadUpdate(context: Context, info: AppUpdateInfo) {
        lastUpdateInfo = info
        val apkUrl = info.apkUrl
        if (apkUrl == null) {
            val opened = openInBrowser(context, info.releasePageUrl)
            UpdateDownloadStatus.update(
                if (opened) UpdateDownloadState.ReadyToInstall
                else UpdateDownloadState.Failed("تعذّر فتح رابط التحميل")
            )
            return
        }

        val candidates = container.updateRepository.downloadCandidates(
            apkUrl, info.useProxyFallback, info.customProxyBaseUrl
        )
        UpdateDownloadService.start(context, candidates, info.versionName)
    }

    fun cancelDownload(context: Context) {
        UpdateDownloadService.cancel(context)
    }

    fun installUpdate(context: Context) {
        val file = UpdateDownloadStatus.downloadedApk
        if (file == null || !file.exists()) {

            lastUpdateInfo?.let { openInBrowser(context, it.apkUrl ?: it.releasePageUrl) }
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settingsIntent) }
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { UpdateDownloadStatus.update(UpdateDownloadState.Failed("تعذّر فتح مثبّت التطبيقات")) }
    }

    private fun openInBrowser(context: Context, url: String): Boolean {
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
    }

    fun loadUpdateConfig() {
        viewModelScope.launch {
            _updateConfig.value = runCatching { container.updateRepository.fetchConfig() }
                .getOrDefault(AppUpdateConfig())
        }
    }

    fun saveUpdateConfig(config: AppUpdateConfig, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            runCatching { container.updateRepository.saveConfig(config) }
                .onSuccess {
                    _updateConfig.value = config
                    onResult(true, "تم حفظ إعدادات التحديث")
                }
                .onFailure { onResult(false, it.localizedMessage ?: "حدث خطأ أثناء الحفظ") }
        }
    }

    private val _adminUpdateTestState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val adminUpdateTestState: StateFlow<UpdateCheckState> = _adminUpdateTestState.asStateFlow()

    fun testUpdateConfig(context: Context, config: AppUpdateConfig) {
        if (_adminUpdateTestState.value == UpdateCheckState.Checking) return
        viewModelScope.launch {
            _adminUpdateTestState.value = UpdateCheckState.Checking
            val (versionCode, versionName) = readAppVersion(context)
            val result = runCatching {
                container.updateRepository.checkForUpdate(config, versionCode, versionName)
            }
            _adminUpdateTestState.value = result.fold(
                onSuccess = { info -> if (info != null) UpdateCheckState.Available(info) else UpdateCheckState.UpToDate },
                onFailure = { e -> UpdateCheckState.Error(e.localizedMessage ?: "تعذّر التحقق من التحديثات") }
            )
        }
    }

    init {

        checkForUpdateSilently()

        if (!BuildConfig.HAS_ADMIN) {
            viewModelScope.launch {
                runCatching {
                    val uid = container.authRepository.ensureAnonymousUid()
                    uid?.let { container.deviceStatsRepository.pingDevice(it, BuildConfig.FLAVOR, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE) }
                }
            }
        }

        if (BuildConfig.FLAVOR == "public") {
            viewModelScope.launch {
                container.maintenanceRepository.observe().collect { config ->
                    maintenanceEnabled = config.enabled
                    maintenanceMessage = config.message
                }
            }
        } else {

            viewModelScope.launch {
                container.maintenanceRepository.observe().collect { config ->
                    maintenanceAdminStatusEnabled = config.enabled
                    maintenanceAdminStatusMessage = config.message
                }
            }
        }

        viewModelScope.launch {
            var isFirstEmission = true
            var lastLanguage: AppLanguage? = null
            combine(
                _rawCategories,
                _rawHerbs,
                _rawBlends,
                container.preferencesRepository.appLanguage
            ) { categories, herbs, blends, language ->
                CatalogInput(categories, herbs, blends, language)
            }.collectLatest { input ->
                val languageChanged = lastLanguage != null && lastLanguage != input.language
                lastLanguage = input.language
                if (languageChanged) _uiState.value = _uiState.value.copy(isLoading = true)

                if (input.language != AppLanguage.ARABIC && input.herbs.isNotEmpty()) {
                    HerbCategoryLookup.categoryNames = input.categories.associate { it.id to it.name }
                    _uiState.value = _uiState.value.copy(
                        categories = input.categories,
                        herbs = input.herbs,
                        blends = input.blends,
                        isLoading = false
                    )
                }
                val translated = withContext(Dispatchers.Default) {
                    Triple(
                        translateCategories(input.categories, input.language),
                        translateHerbs(input.herbs, input.language),
                        translateBlends(input.blends, input.language)
                    )
                }
                val (categories, herbs, blends) = translated
                HerbCategoryLookup.categoryNames = categories.associate { it.id to it.name }
                _uiState.value = if (isFirstEmission) {
                    isFirstEmission = false
                    _uiState.value.copy(categories = categories, herbs = herbs, blends = blends)
                } else {
                    _uiState.value.copy(
                        categories = categories,
                        herbs = herbs,
                        blends = blends,
                        isLoading = false
                    )
                }
            }
        }

        viewModelScope.launch {

            val cached = runCatching { container.preferencesRepository.loadCachedCatalog() }
                .getOrNull()?.takeIf { it.herbs.isNotEmpty() }
            if (cached != null) {
                _rawCategories.value = cached.categories
                _rawHerbs.value = cached.herbs
                _rawBlends.value = cached.blends
                _uiState.value = _uiState.value.copy(isLoading = false, error = null)
            } else {
                _syncProgress.value = SyncProgress(fraction = SYNC_START_FRACTION, firstRun = true)
            }
            syncJob = coroutineContext[Job]
            syncCatalogFromServer(
                showLoading = cached == null,
                fromServer = cached == null,
                skipIfUnchanged = cached != null,
                cachedSyncAt = cached?.lastSyncAt ?: 0L
            )
        }

        if (isAdmin) startAdminLiveSync()

        viewModelScope.launch {
            combine(
                container.preferencesRepository.aiAutoLearnedExamples,
                container.semoLearningRepository.observeSharedLearnedExamples()
            ) { local, shared -> local to shared }
                .catch {  }
                .collect { (local, shared) ->
                    val merged = HerbAssistant.mergeLearnedExamples(local, shared)
                    if (merged !== local) {
                        container.preferencesRepository.setAiAutoLearnedExamples(merged)
                    }
                }
        }

        viewModelScope.launch {
            container.semoTrainedRepository.observeSharedTrainedExamples()
                .catch {  }
                .collect { shared ->
                    if (shared == null) {

                        if (BuildConfig.HAS_ADMIN) {
                            val local = container.preferencesRepository.aiTrainedExamples.first()
                            if (local.isNotEmpty()) {
                                container.semoTrainedRepository.publish(local)
                            }
                        }
                        return@collect
                    }
                    val local = container.preferencesRepository.aiTrainedExamples.first()
                    if (shared != local) {
                        container.preferencesRepository.setAiTrainedExamples(shared)
                    }
                }
        }

        viewModelScope.launch {
            container.semoTrainedRepository.observeLearnedWipeStamp()
                .catch { }
                .collect { stamp ->
                    val seen = container.preferencesRepository.getLearnedWipeSeen()
                    if (stamp > seen) {
                        container.preferencesRepository.setAiAutoLearnedExamples(emptyList())
                        container.preferencesRepository.setLearnedWipeSeen(stamp)
                    }
                }
        }
    }

private suspend fun syncCatalogFromServer(
        showLoading: Boolean,
        fromServer: Boolean = false,
        skipIfUnchanged: Boolean = false,
        cachedSyncAt: Long = 0L
    ) {
        if (showLoading) _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        _syncProgress.value = _syncProgress.value.copy(
            fraction = maxOf(_syncProgress.value.fraction, SYNC_START_FRACTION),
            failed = false
        )

        herbsProgressApplied = 0f
        val remoteVersion: Long? = withTimeoutOrNull(VERSION_CHECK_TIMEOUT_MS) {
            runCatching { container.herbRepository.fetchCatalogVersion() }.getOrNull()
        }
        if (skipIfUnchanged && remoteVersion != null) {
            val localVersion = runCatching { container.preferencesRepository.getCatalogVersion() }.getOrNull()
            val fresh = System.currentTimeMillis() - cachedSyncAt < CATALOG_FORCE_REFRESH_MS
            if (localVersion != null && localVersion == remoteVersion && fresh) {
                _syncProgress.value = _syncProgress.value.copy(fraction = 1f, failed = false)
                _uiState.value = _uiState.value.copy(isLoading = false, error = null)
                return
            }
        }

        var categories: List<Category>? = null
        var herbs: List<Herb>? = null
        var blends: List<Blend>? = null
        var lastError: Throwable? = null
        var blendsError: Throwable? = null
        val hadLocalHerbs = _rawHerbs.value.isNotEmpty()

        for (attempt in 1..MAX_CATALOG_SYNC_ATTEMPTS) {

            val useServer = fromServer
            coroutineScope {
                val jobs = mutableListOf<Deferred<Unit>>()
                if (categories == null) jobs += async {
                    fetchPart { container.herbRepository.fetchCategories(useServer) }
                        .onSuccess { categories = it; advanceProgress(SYNC_WEIGHT_CATEGORIES) }
                        .onFailure { lastError = it }
                    Unit
                }
                if (herbs == null) jobs += async {
                    fetchPart { container.herbRepository.fetchHerbsPaged(useServer) { loaded, total -> advanceHerbsProgress(loaded, total) } }
                        .onSuccess { list ->

                            if (list.isEmpty() && !useServer && !hadLocalHerbs) {
                                lastError = IllegalStateException("empty catalog from cache")
                            } else {
                                herbs = list
                                finishHerbsProgress()
                            }
                        }
                        .onFailure { lastError = it }
                    Unit
                }
                if (blends == null) jobs += async {
                    fetchPart { container.herbRepository.fetchBlends(useServer) }
                        .onSuccess { blends = it; advanceProgress(SYNC_WEIGHT_BLENDS) }
                        .onFailure { blendsError = it }
                    Unit
                }
                jobs.awaitAll()
            }
            if (categories != null && herbs != null && blends != null) break

            val blendsPermanent = blendsError?.let { !HerbRepository.isTransientError(it) } == true
            if (categories != null && herbs != null && (blendsPermanent || attempt >= 2)) break
            val blockingFailure = lastError
            if (blockingFailure != null && !HerbRepository.isTransientError(blockingFailure)) break
            if (attempt < MAX_CATALOG_SYNC_ATTEMPTS) delay(CATALOG_SYNC_RETRY_DELAY_MS * attempt)
        }

        val finalCategories = categories
        val finalHerbs = herbs
        if (finalCategories != null && finalHerbs != null) {
            val finalBlends = blends ?: _rawBlends.value
            _rawCategories.value = finalCategories
            _rawHerbs.value = finalHerbs
            _rawBlends.value = finalBlends
            if (finalHerbs.isNotEmpty()) {
                runCatching {
                    container.preferencesRepository.saveCatalogCache(finalHerbs, finalCategories, finalBlends)
                    if (remoteVersion != null) container.preferencesRepository.setCatalogVersion(remoteVersion)
                }
            }
            _syncProgress.value = _syncProgress.value.copy(fraction = 1f, failed = false)
            _uiState.value = _uiState.value.copy(isLoading = false, error = null)
            if (blends == null) scheduleBlendsRetry()
            return
        }

        val hasLocalData = _rawHerbs.value.isNotEmpty()
        val message = lastError?.let { HerbRepository.describeError(it) }
            ?: "تعذّر الاتصال بالخادم خلال مدة معقولة. تحقق من اتصال الإنترنت وحاول مرة أخرى."
        _syncProgress.value = _syncProgress.value.copy(failed = !hasLocalData)
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            error = if (hasLocalData) null else message
        )
    }

    private suspend fun <T> fetchPart(block: suspend () -> T): Result<T> {
        val result = withTimeoutOrNull(CATALOG_SYNC_TIMEOUT_MS) { runCatching { block() } }
        return result ?: Result.failure(java.util.concurrent.TimeoutException())
    }

    private var herbsProgressApplied = 0f

    private fun advanceHerbsProgress(loaded: Int, total: Int) {
        val ratio = if (total > 0) {
            (loaded.toFloat() / total).coerceIn(0f, 1f)
        } else {
            (1f - 1f / (1f + loaded / 40f)).coerceIn(0f, 0.9f)
        }
        val target = SYNC_WEIGHT_HERBS * ratio
        val delta = target - herbsProgressApplied
        if (delta > 0f) {
            herbsProgressApplied = target
            advanceProgress(delta)
        }
    }

    private fun finishHerbsProgress() {
        val delta = SYNC_WEIGHT_HERBS - herbsProgressApplied
        if (delta > 0f) {
            herbsProgressApplied = SYNC_WEIGHT_HERBS
            advanceProgress(delta)
        }
    }

    private var blendsRetryJob: Job? = null

    private fun scheduleBlendsRetry() {
        if (blendsRetryJob?.isActive == true) return
        blendsRetryJob = viewModelScope.launch {
            for (waitMs in longArrayOf(5_000L, 15_000L, 45_000L)) {
                delay(waitMs)
                val result = fetchPart { container.herbRepository.fetchBlends(true) }
                val list = result.getOrNull()
                if (list != null) {
                    _rawBlends.value = list
                    scheduleCatalogCacheSave()
                    return@launch
                }
                val error = result.exceptionOrNull()
                if (error != null && !HerbRepository.isTransientError(error)) return@launch
            }
        }
    }

    fun migrateInlineImages(onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val outcome = runCatching {
                val token = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                    ?.getIdToken(false)?.await()?.token
                    ?: error("not signed in")
                val targets = _rawHerbs.value
                    .filter { it.imageUrl?.startsWith("data:image") == true }
                    .map { Triple("herbs", it.id, it.imageUrl.orEmpty()) } +
                    _rawBlends.value
                        .filter { it.imageUrl?.startsWith("data:image") == true }
                        .map { Triple("blends", it.id, it.imageUrl.orEmpty()) }
                var moved = 0
                var failed = 0
                for ((collection, id, dataUrl) in targets) {
                    val bytes = withContext(Dispatchers.Default) {
                        runCatching {
                            android.util.Base64.decode(dataUrl.substringAfter("base64,"), android.util.Base64.DEFAULT)
                        }.getOrNull()
                    }
                    val url = bytes?.let { GithubImageUploader.upload(it, token) }
                    if (url != null) {
                        runCatching { container.herbRepository.setImageUrl(collection, id, url) }
                            .onSuccess { moved++ }
                            .onFailure { failed++ }
                    } else {
                        failed++
                    }
                }
                if (moved > 0) container.herbRepository.bumpCatalogVersion()
                Triple(targets.size, moved, failed)
            }
            outcome
                .onSuccess { (total, moved, failed) ->
                    onResult(failed == 0, "$moved / $total" + if (failed > 0) " ($failed failed)" else "")
                }
                .onFailure { onResult(false, HerbRepository.describeError(it)) }
        }
    }

    private fun advanceProgress(weight: Float) {
        val current = _syncProgress.value
        _syncProgress.value = current.copy(fraction = (current.fraction + weight).coerceAtMost(SYNC_MAX_BEFORE_DONE))
    }

    private var catalogCacheJob: Job? = null

    private fun scheduleCatalogCacheSave() {
        catalogCacheJob?.cancel()
        catalogCacheJob = viewModelScope.launch {
            delay(CATALOG_CACHE_SAVE_DELAY_MS)
            runCatching {
                container.preferencesRepository.saveCatalogCache(
                    _rawHerbs.value,
                    _rawCategories.value,
                    _rawBlends.value
                )
            }
        }
    }

    private fun startAdminLiveSync() {
        if (adminSyncJob?.isActive == true) return
        viewModelScope.launch { runCatching { container.herbRepository.ensureVersionDoc() } }
        adminSyncJob = viewModelScope.launch {
            combine(
                container.herbRepository.observeCategories(),
                container.herbRepository.observeHerbs()
            ) { categories, herbs -> categories to herbs }
                .distinctUntilChanged()
                .catch { e ->
                    _uiState.value = _uiState.value.copy(error = HerbRepository.describeError(e))
                }
                .collect { (categories, herbs) ->
                    _rawCategories.value = categories
                    _rawHerbs.value = herbs
                    _uiState.value = _uiState.value.copy(isLoading = false, error = null)
                    scheduleCatalogCacheSave()
                }
        }

        blendsSyncJob = viewModelScope.launch {
            container.herbRepository.observeBlends()
                .distinctUntilChanged()
                .catch {  }
                .collect { blends ->
                    _rawBlends.value = blends
                    scheduleCatalogCacheSave()
                }
        }
    }

    private fun stopAdminLiveSync() {
        adminSyncJob?.cancel()
        adminSyncJob = null
        blendsSyncJob?.cancel()
        blendsSyncJob = null
    }

    private suspend fun translateHerbs(herbs: List<Herb>, language: AppLanguage): List<Herb> {
        if (language == AppLanguage.ARABIC || herbs.isEmpty()) return herbs
        val translator = container.translationRepository
        return coroutineScope {
            herbs.map { herb ->
                async {
                    herb.copy(
                        name = translator.translate(herb.name, "en"),
                        benefits = translator.translate(herb.benefits, "en"),
                        usage = translator.translate(herb.usage, "en"),
                        warnings = translator.translate(herb.warnings, "en"),
                        harms = translator.translate(herb.harms, "en"),
                        notes = translator.translate(herb.notes, "en")
                    )
                }
            }.awaitAll()
        }
    }

    private suspend fun translateCategories(categories: List<Category>, language: AppLanguage): List<Category> {
        if (language == AppLanguage.ARABIC || categories.isEmpty()) return categories
        val translator = container.translationRepository
        return coroutineScope {
            categories.map { category ->
                async { category.copy(name = translator.translate(category.name, "en")) }
            }.awaitAll()
        }
    }

    private suspend fun translateBlends(blends: List<Blend>, language: AppLanguage): List<Blend> {
        if (language == AppLanguage.ARABIC || blends.isEmpty()) return blends
        val translator = container.translationRepository
        return coroutineScope {
            blends.map { blend ->
                async {
                    blend.copy(
                        name = translator.translate(blend.name, "en"),
                        benefits = translator.translate(blend.benefits, "en"),
                        usage = translator.translate(blend.usage, "en"),
                        warnings = translator.translate(blend.warnings, "en"),
                        notes = translator.translate(blend.notes, "en")
                    )
                }
            }.awaitAll()
        }
    }

    fun contributeSemoLearning(question: String, response: String) {
        viewModelScope.launch { container.semoLearningRepository.contribute(question, response) }
    }

    fun demoteSemoLearning(question: String) {
        viewModelScope.launch { container.semoLearningRepository.demote(question) }
    }

    fun publishTrainedExamples(examples: List<TrainedExample>) {
        viewModelScope.launch { container.semoTrainedRepository.publish(examples) }
    }

    fun loadRemoteLearned(onResult: (List<com.salman.herbalencyclopedia.data.repository.RemoteLearned>) -> Unit) {
        viewModelScope.launch { onResult(container.semoLearningRepository.listAll()) }
    }

    fun deleteLearnedForever(docId: String, pattern: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = container.semoLearningRepository.deleteForever(docId)
            if (ok) {
                val cur = container.preferencesRepository.aiAutoLearnedExamples.first()
                container.preferencesRepository.setAiAutoLearnedExamples(cur.filterNot { it.pattern == pattern })
            }
            onDone(ok)
        }
    }

    fun wipeLearned(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val deleted = container.semoLearningRepository.deleteAll()
            val marked = deleted >= 0 && container.semoTrainedRepository.markLearnedWipe()
            if (deleted >= 0) container.preferencesRepository.setAiAutoLearnedExamples(emptyList())
            onDone(deleted >= 0 && marked)
        }
    }

    fun wipeTrained(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = container.semoTrainedRepository.publish(emptyList())
            if (ok) container.preferencesRepository.setAiTrainedExamples(emptyList())
            onDone(ok)
        }
    }

    fun wipeWebKnowledge(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val a = container.semoWebHerbRepository.deleteAllWebHerbs()
            val b = container.semoWebHerbRepository.deleteAllUnanswered()
            onDone(a >= 0 && b >= 0)
        }
    }

    fun wipeAllSemoMemory(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val l = container.semoLearningRepository.deleteAll() >= 0 && container.semoTrainedRepository.markLearnedWipe()
            if (l) container.preferencesRepository.setAiAutoLearnedExamples(emptyList())
            val t = container.semoTrainedRepository.publish(emptyList())
            if (t) container.preferencesRepository.setAiTrainedExamples(emptyList())
            val w = container.semoWebHerbRepository.deleteAllWebHerbs() >= 0 &&
                container.semoWebHerbRepository.deleteAllUnanswered() >= 0
            onDone(l && t && w)
        }
    }

    fun refresh() {
        if (syncJob?.isActive == true) return
        _syncProgress.value = _syncProgress.value.copy(failed = false)
        syncJob = viewModelScope.launch { syncCatalogFromServer(showLoading = true, fromServer = true) }
    }

    fun toggleFavorite(herbId: String) {
        viewModelScope.launch { container.preferencesRepository.toggleFavorite(herbId) }
    }

    fun login(email: String, password: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = container.authRepository.login(email, password)
            isLoggedIn = result.success
            isAdmin = result.isAdmin
            if (result.isAdmin) startAdminLiveSync()
            onResult(result.success, result.message)
        }
    }

    fun logout() {
        container.authRepository.logout()
        isLoggedIn = false
        isAdmin = false
        stopAdminLiveSync()
    }

    fun addHerb(herb: Herb, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                container.herbRepository.addHerb(herb)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    fun updateHerb(herb: Herb, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                container.herbRepository.updateHerb(herb)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    fun deleteHerb(id: String, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                container.herbRepository.deleteHerb(id)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    fun addBlend(blend: Blend, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                container.herbRepository.addBlend(blend)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    fun updateBlend(blend: Blend, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                container.herbRepository.updateBlend(blend)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    fun deleteBlend(id: String, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            try {
                container.herbRepository.deleteBlend(id)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    private var lastDevicePingAt = 0L

    fun pingDeviceIfDue() {
        if (BuildConfig.HAS_ADMIN) return
        val now = System.currentTimeMillis()
        if (now - lastDevicePingAt < 30 * 60 * 1000L) return
        lastDevicePingAt = now
        viewModelScope.launch {
            val ok = runCatching {
                val uid = container.authRepository.ensureAnonymousUid() ?: error("no uid")
                container.deviceStatsRepository.pingDevice(uid, BuildConfig.FLAVOR, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
            }
            if (ok.isFailure) lastDevicePingAt = 0L
        }
    }

    var deviceStatsLoading by mutableStateOf(false)
        private set
    var deviceStatsTotal by mutableStateOf<Long?>(null)
        private set
    var deviceStatsActive7d by mutableStateOf<Long?>(null)
        private set
    var deviceStatsError by mutableStateOf<String?>(null)
        private set

    fun refreshDeviceStats() {
        viewModelScope.launch {
            deviceStatsLoading = true
            deviceStatsError = null
            runCatching {
                val total = container.deviceStatsRepository.totalDeviceCount()
                val active = container.deviceStatsRepository.activeDeviceCount(sinceDays = 7)
                total to active
            }.onSuccess { (total, active) ->
                deviceStatsTotal = total
                deviceStatsActive7d = active
            }.onFailure {
                deviceStatsError = "تعذّر جلب إحصائية الأجهزة."
            }
            deviceStatsLoading = false
        }
    }

    var deviceGrowthLoading by mutableStateOf(false)
        private set
    var deviceGrowth by mutableStateOf<List<Pair<String, Int>>>(emptyList())
        private set
    var deviceGrowthError by mutableStateOf<String?>(null)
        private set

    fun refreshDeviceGrowth() {
        viewModelScope.launch {
            deviceGrowthLoading = true
            deviceGrowthError = null
            runCatching { container.deviceStatsRepository.dailyNewDeviceCounts(days = 14) }
                .onSuccess { deviceGrowth = it }
                .onFailure { deviceGrowthError = "تعذّر جلب بيانات نمو الأجهزة." }
            deviceGrowthLoading = false
        }
    }

    var crashLogsLoading by mutableStateOf(false)
        private set
    var crashLogs by mutableStateOf<List<com.salman.herbalencyclopedia.data.repository.CrashLog>>(emptyList())
        private set
    var crashLogsError by mutableStateOf<String?>(null)
        private set

    fun refreshCrashLogs() {
        viewModelScope.launch {
            crashLogsLoading = true
            crashLogsError = null
            runCatching { container.crashLogRepository.recentCrashes() }
                .onSuccess { crashLogs = it }
                .onFailure { crashLogsError = "تعذّر جلب سجل الأعطال." }
            crashLogsLoading = false
        }
    }

    fun clearCrashLogs(onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            runCatching { container.crashLogRepository.clearAll() }
                .onSuccess { crashLogs = emptyList(); onResult(true, null) }
                .onFailure { onResult(false, "تعذّر مسح سجل الأعطال.") }
        }
    }

    var maintenanceEnabled by mutableStateOf(false)
        private set
    var maintenanceMessage by mutableStateOf("")
        private set

    var maintenanceAdminStatusEnabled by mutableStateOf(false)
        private set
    var maintenanceAdminStatusMessage by mutableStateOf("")
        private set

    fun saveMaintenanceConfig(enabled: Boolean, message: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            runCatching {
                container.maintenanceRepository.save(
                    com.salman.herbalencyclopedia.data.repository.MaintenanceConfig(enabled, message)
                )
            }.onSuccess {

                onResult(true, null)
            }.onFailure {
                onResult(false, "تعذّر حفظ إعدادات الصيانة.")
            }
        }
    }

    private val _feedbackList = MutableStateFlow<List<Feedback>>(emptyList())
    val feedbackList: StateFlow<List<Feedback>> = _feedbackList.asStateFlow()

    private val _feedbackLoading = MutableStateFlow(false)
    val feedbackLoading: StateFlow<Boolean> = _feedbackLoading.asStateFlow()

    private val _feedbackError = MutableStateFlow<String?>(null)
    val feedbackError: StateFlow<String?> = _feedbackError.asStateFlow()

    private var feedbackJob: Job? = null

    fun submitFeedback(
        targetType: String,
        targetId: String,
        targetName: String,
        message: String,
        senderName: String?,
        onDone: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val senderUid = container.authRepository.ensureAnonymousUid()
                if (senderUid == null) {

                    onDone(false, "يحتاج إرسال أول ملاحظة من هذا الجهاز اتصالاً بالإنترنت. تحقق من الاتصال وحاول مجدداً.")
                    return@launch
                }
                container.feedbackRepository.submitFeedback(targetType, targetId, targetName, message, senderName, senderUid)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    fun loadFeedback() {
        if (feedbackJob?.isActive == true) return
        _feedbackLoading.value = true
        feedbackJob = viewModelScope.launch {
            container.feedbackRepository.observeFeedback()
                .catch { e ->
                    _feedbackLoading.value = false
                    _feedbackError.value = HerbRepository.describeError(e)
                }
                .collect { list ->
                    _feedbackLoading.value = false
                    _feedbackError.value = null
                    _feedbackList.value = list
                }
        }
    }

    fun deleteFeedback(id: String, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            try {
                container.feedbackRepository.deleteFeedback(id)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    private val _blockedUsers = MutableStateFlow<List<BlockedUser>>(emptyList())

    val blockedUsers: StateFlow<List<BlockedUser>> = _blockedUsers.asStateFlow()

    private var blockedUsersJob: Job? = null

    fun loadBlockedUsers() {
        if (blockedUsersJob?.isActive == true) return
        blockedUsersJob = viewModelScope.launch {
            container.feedbackRepository.observeBlockedUsers()
                .catch {  }
                .collect { list -> _blockedUsers.value = list }
        }
    }

    fun blockUser(uid: String, senderName: String?, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            try {
                container.feedbackRepository.blockUser(uid, senderName)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    fun unblockUser(uid: String, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            try {
                container.feedbackRepository.unblockUser(uid)
                onDone(true, null)
            } catch (e: Exception) {
                onDone(false, HerbRepository.describeError(e))
            }
        }
    }

    fun addCategory(name: String, onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch { runCatching { container.herbRepository.addCategory(name) }.onSuccess { onResult(true, null) }.onFailure { onResult(false, HerbRepository.describeError(it)) } }
    }

    fun deleteCategory(id: String, onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch { runCatching { container.herbRepository.deleteCategory(id) }.onSuccess { onResult(true, null) }.onFailure { onResult(false, HerbRepository.describeError(it)) } }
    }

    fun updateCategory(id: String, name: String, onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch { runCatching { container.herbRepository.updateCategory(id, name) }.onSuccess { onResult(true, null) }.onFailure { onResult(false, HerbRepository.describeError(it)) } }
    }

    fun deleteAllHerbs(onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch { runCatching { container.herbRepository.deleteAllHerbs() }.onSuccess { onResult(true, null) }.onFailure { onResult(false, HerbRepository.describeError(it)) } }
    }

    fun deleteAllData(onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch { runCatching { container.herbRepository.deleteAllData() }.onSuccess { onResult(true, null) }.onFailure { onResult(false, HerbRepository.describeError(it)) } }
    }

    fun clearFavorites() { viewModelScope.launch { container.preferencesRepository.clearFavorites() } }

    fun restoreBackup(json: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch { runCatching { container.herbRepository.restoreBackup(json) }.onSuccess { onResult(true, null) }.onFailure { onResult(false, HerbRepository.describeError(it)) } }
    }

    fun testConnection(onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch { runCatching { container.herbRepository.testConnection() }.onSuccess { onResult(true, "الاتصال يعمل بشكل طبيعي") }.onFailure { onResult(false, HerbRepository.describeError(it)) } }
    }

}

data class SyncProgress(
    val fraction: Float = 0f,
    val firstRun: Boolean = false,
    val failed: Boolean = false
)

private data class CatalogInput(
    val categories: List<Category>,
    val herbs: List<Herb>,
    val blends: List<Blend>,
    val language: AppLanguage
)
