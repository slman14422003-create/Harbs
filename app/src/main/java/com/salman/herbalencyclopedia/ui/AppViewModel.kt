package com.salman.herbalencyclopedia.ui

import com.salman.herbalencyclopedia.data.model.UnansweredQuestion
import com.salman.herbalencyclopedia.data.model.WebHerb
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salman.herbalencyclopedia.BuildConfig
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.HerbCategoryLookup
import com.salman.herbalencyclopedia.data.ai.TrainedExample
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.BlockedUser
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Feedback
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.model.TranslationInfo
import com.salman.herbalencyclopedia.data.translate.Provenance
import com.salman.herbalencyclopedia.data.repository.AppContainer
import com.salman.herbalencyclopedia.data.repository.HerbRepository
import com.salman.herbalencyclopedia.data.repository.PreferencesRepository
import com.salman.herbalencyclopedia.data.sync.CatalogMerger
import com.salman.herbalencyclopedia.data.sync.CatalogSyncPlanner
import com.salman.herbalencyclopedia.data.sync.SingleFlightRunner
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
import com.salman.herbalencyclopedia.data.image.AndroidBase64Codec
import com.salman.herbalencyclopedia.data.image.AppImageStorage
import com.salman.herbalencyclopedia.data.image.InlineImageMigrationRunner
import com.salman.herbalencyclopedia.data.image.InlineImageTarget
import com.salman.herbalencyclopedia.data.image.StorageMigrationBackend
import com.salman.herbalencyclopedia.data.remote.CatalogFile
import com.salman.herbalencyclopedia.data.remote.FetchDiagnostics
import com.salman.herbalencyclopedia.data.remote.FetchLog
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

private const val TRANSLATION_BATCH_SIZE = 8

class AppViewModel(private val container: AppContainer) : ViewModel() {

    companion object {
        private const val DEVICE_PING_INTERVAL_MS = 30 * 60 * 1000L
        private const val FEEDBACK_SEND_TIMEOUT_MS = 8_000L
        private const val FEEDBACK_FLUSH_TIMEOUT_MS = 8_000L

        private const val CATALOG_SYNC_TIMEOUT_MS = 40_000L

        private const val MAX_CATALOG_SYNC_ATTEMPTS = 3

        private const val CATALOG_SYNC_RETRY_DELAY_MS = 1_500L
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

    private val _webHerbs = MutableStateFlow<List<WebHerb>>(emptyList())

    /** Approved web herbs only (administrators additionally see the pending queue). */
    val webHerbs: StateFlow<List<WebHerb>> = _webHerbs.asStateFlow()

    /** Semo chat state; survives navigation because the ViewModel outlives the screen. */
    val semoConversation = com.salman.herbalencyclopedia.ui.screens.semo.SemoConversation()

    private var webHerbsJob: Job? = null
    private var learnedJob: Job? = null

    // Declared before init{} on purpose: property initializers run in textual order.
    private val syncRequestLock = Any()
    private var queuedSyncRequest: CatalogSyncRequest? = null

    // Catalog sync state. Must stay above init{}: init starts the meta listener synchronously.
    /** Newest herb `updated_at` (ms) covered by the cache on disk; 0 = cache has no delta baseline yet. */
    @Volatile private var catalogMaxUpdatedAt = 0L
    @Volatile private var catalogLastSyncAt = 0L
    private var catalogMetaJob: Job? = null

    /** One sync at a time; requests that arrive during a run are merged into exactly one follow-up run. */
    private val catalogSyncRunner = SingleFlightRunner {
        val request = synchronized(syncRequestLock) { queuedSyncRequest.also { queuedSyncRequest = null } }
        if (request != null) runCatalogSync(request)
    }

    private val lastDevicePingAt = java.util.concurrent.atomic.AtomicLong(0L)
    private val pingInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    private val pingFailureReported = java.util.concurrent.atomic.AtomicBoolean(false)
    private val flushingFeedback = java.util.concurrent.atomic.AtomicBoolean(false)
    private val feedbackQueue by lazy { com.salman.herbalencyclopedia.data.repository.FeedbackQueue(container.appContext) }

    /** (Re)starts the web-herb listener if it is not running. Safe to call repeatedly, e.g. when the network returns. */
    private fun startWebHerbsListener() {
        if (webHerbsJob?.isActive == true) return
        webHerbsJob = viewModelScope.launch {
            val repo = container.semoWebHerbRepository
            val source = if (BuildConfig.HAS_ADMIN && container.authRepository.isAdmin) repo.observePendingForAdmin() else repo.observeAll()
            source
                .catch { android.util.Log.e("AppViewModel", "web herbs listener stopped", it) }
                .collect { list -> _webHerbs.value = list }
        }
    }

    private fun startLearnedListener() {
        if (learnedJob?.isActive == true) return
        learnedJob = viewModelScope.launch {
            combine(
                container.preferencesRepository.aiAutoLearnedExamples,
                container.semoLearningRepository.observeSharedLearnedExamples()
            ) { local, shared -> local to shared }
                .catch { android.util.Log.e("AppViewModel", "learned answers listener stopped", it) }
                .collect { (local, shared) ->
                    val merged = HerbAssistant.mergeLearnedExamples(local, shared)
                    if (merged !== local) {
                        container.preferencesRepository.setAiAutoLearnedExamples(merged)
                    }
                }
        }
    }

    private val _searchHits = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** herbId -> number of times opened from search (real analytics; empty until data exists). */
    val searchHits: StateFlow<Map<String, Long>> = _searchHits.asStateFlow()

    fun loadSearchHits() {
        viewModelScope.launch {
            try {
                _searchHits.value = container.herbStatsRepository.fetchTop()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("AppViewModel", "search stats unavailable", e)
            }
        }
    }

    fun recordSearchHit(herbId: String) {
        viewModelScope.launch { container.herbStatsRepository.recordSearchHit(herbId) }
    }

    fun contributeWebHerb(herb: WebHerb) {
        viewModelScope.launch { container.semoWebHerbRepository.contribute(herb) }
    }

    fun logUnansweredQuestion(question: String) {
        viewModelScope.launch { container.semoWebHerbRepository.logUnanswered(question) }
    }

    val unansweredQuestions: StateFlow<List<UnansweredQuestion>> =
        container.semoWebHerbRepository.observeUnanswered()
            .catch { android.util.Log.e("AppViewModel", "unanswered listener stopped", it) }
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

    init {
        lastDevicePingAt.set(
            container.appContext.getSharedPreferences("install", android.content.Context.MODE_PRIVATE)
                .getLong("last_ping_at", 0L)
        )
        pingDeviceIfDue()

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
                if (input.language == AppLanguage.ARABIC) {
                    HerbCategoryLookup.categoryNames = input.categories.associate { it.id to it.name }
                    _uiState.value = if (isFirstEmission) {
                        isFirstEmission = false
                        _uiState.value.copy(categories = input.categories, herbs = input.herbs, blends = input.blends)
                    } else {
                        _uiState.value.copy(
                            categories = input.categories,
                            herbs = input.herbs,
                            blends = input.blends,
                            isLoading = false
                        )
                    }
                } else {
                    val loadingAfter = if (isFirstEmission && input.herbs.isEmpty()) _uiState.value.isLoading else false
                    isFirstEmission = false
                    val categories = withContext(Dispatchers.Default) { translateCategories(input.categories, input.language) }
                    HerbCategoryLookup.categoryNames = categories.associate { it.id to it.name }
                    _uiState.value = _uiState.value.copy(categories = categories, isLoading = loadingAfter)

                    val done = ArrayList<Herb>(input.herbs.size)
                    for (batch in input.herbs.chunked(TRANSLATION_BATCH_SIZE)) {
                        done += withContext(Dispatchers.Default) { translateHerbs(batch, input.language) }
                        _uiState.value = _uiState.value.copy(
                            herbs = done + input.herbs.drop(done.size),
                            isLoading = loadingAfter
                        )
                    }

                    val blends = withContext(Dispatchers.Default) { translateBlends(input.blends, input.language) }
                    _uiState.value = _uiState.value.copy(blends = blends, isLoading = loadingAfter)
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
                catalogMaxUpdatedAt = cached.maxHerbUpdatedAt
                catalogLastSyncAt = cached.lastSyncAt
                _uiState.value = _uiState.value.copy(isLoading = false, error = null)
            } else {
                _syncProgress.value = SyncProgress(fraction = SYNC_START_FRACTION, firstRun = true)
            }
            syncJob = coroutineContext[Job]
            syncCatalogFromServer(
                showLoading = cached == null,
                fromServer = cached == null
            )
        }

        if (isAdmin) startAdminLiveSync() else startCatalogMetaListener()

        startLearnedListener()
        startWebHerbsListener()
        loadSearchHits()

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

    // ---------------------------------------------------------------------------------------------
    // Catalog sync (see CatalogSyncPlanner for the decision rules)
    // ---------------------------------------------------------------------------------------------

    private data class CatalogSyncRequest(
        val showLoading: Boolean,
        val fromServer: Boolean,
        val knownRemote: CatalogSyncPlanner.RemoteMeta?
    )

    private suspend fun syncCatalogFromServer(
        showLoading: Boolean,
        fromServer: Boolean = false,
        knownRemote: CatalogSyncPlanner.RemoteMeta? = null
    ) {
        synchronized(syncRequestLock) {
            val previous = queuedSyncRequest
            queuedSyncRequest = if (previous == null) {
                CatalogSyncRequest(showLoading, fromServer, knownRemote)
            } else {
                CatalogSyncRequest(
                    showLoading = previous.showLoading || showLoading,
                    fromServer = previous.fromServer || fromServer,
                    knownRemote = knownRemote ?: previous.knownRemote
                )
            }
        }
        catalogSyncRunner.run()
    }

    /** Lightweight listener on meta/catalog (public users). Server-confirmed changes trigger a delta sync. */
    private fun startCatalogMetaListener() {
        if (catalogMetaJob?.isActive == true) return
        catalogMetaJob = viewModelScope.launch {
            container.herbRepository.observeCatalogMeta()
                .distinctUntilChanged()
                .catch { android.util.Log.e("AppViewModel", "catalog meta listener stopped", it) }
                .collect { meta ->
                    syncCatalogFromServer(
                        showLoading = false,
                        fromServer = false,
                        knownRemote = meta
                    )
                }
        }
    }

    private fun stopCatalogMetaListener() {
        catalogMetaJob?.cancel()
        catalogMetaJob = null
    }

    private suspend fun runCatalogSync(request: CatalogSyncRequest) {
        if (request.showLoading) _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        _syncProgress.value = _syncProgress.value.copy(
            fraction = maxOf(_syncProgress.value.fraction, SYNC_START_FRACTION),
            failed = false
        )
        herbsProgressApplied = 0f
        val startedAt = android.os.SystemClock.elapsedRealtime()
        val remote = request.knownRemote ?: withTimeoutOrNull(VERSION_CHECK_TIMEOUT_MS) {
            container.herbRepository.fetchCatalogMeta()
        }
        val storedVersion = runCatching { container.preferencesRepository.getCatalogVersion() }.getOrNull()
        val plan = CatalogSyncPlanner.plan(
            local = CatalogSyncPlanner.LocalState(
                hasCompleteCache = _rawHerbs.value.isNotEmpty() && !request.showLoading,
                storedVersion = storedVersion,
                maxHerbUpdatedAtMs = catalogMaxUpdatedAt,
                lastSyncAtMs = catalogLastSyncAt
            ),
            remote = remote,
            nowMs = System.currentTimeMillis(),
            forceFull = request.fromServer
        )
        when (plan) {
            is CatalogSyncPlanner.Plan.NoChange -> {
                FetchLog.add(container.appContext, FetchLog.Source.FIREBASE, true, "مزامنة الكتالوج: لا تغيير", "version = ${remote?.version} · استخدام النسخة المحفوظة")
                finishSyncUi()
            }
            is CatalogSyncPlanner.Plan.Offline -> {
                FetchLog.add(container.appContext, FetchLog.Source.FIREBASE, false, "مزامنة الكتالوج: الخادم غير متاح", "يتم عرض البيانات المحفوظة وستُعاد المحاولة عند عودة الاتصال")
                finishSyncUi()
            }
            is CatalogSyncPlanner.Plan.Delta -> {
                when (val outcome = applyDeltaSync(plan.sinceMs, remote, startedAt)) {
                    DeltaOutcome.Applied -> finishSyncUi()
                    DeltaOutcome.NeedsFull -> fullCatalogSync(remote, startedAt, "عدد الأعشاب لا يطابق الخادم")
                    is DeltaOutcome.Failed -> {
                        FetchLog.add(container.appContext, FetchLog.Source.FIREBASE, false, "فشلت المزامنة التفاضلية", FetchDiagnostics.describeThrowable(outcome.error))
                        // The previous data stays on screen; the next listener event / network return retries.
                        finishSyncUi()
                    }
                }
            }
            is CatalogSyncPlanner.Plan.Full -> fullCatalogSync(remote, startedAt, plan.reason.name)
        }
    }

    private fun finishSyncUi() {
        _syncProgress.value = _syncProgress.value.copy(fraction = 1f, failed = false)
        _uiState.value = _uiState.value.copy(isLoading = false, error = null)
    }

    private sealed class DeltaOutcome {
        object Applied : DeltaOutcome()
        object NeedsFull : DeltaOutcome()
        data class Failed(val error: Throwable) : DeltaOutcome()
    }

    private suspend fun applyDeltaSync(
        sinceMs: Long,
        remote: CatalogSyncPlanner.RemoteMeta?,
        startedAt: Long
    ): DeltaOutcome {
        val repo = container.herbRepository
        val changed = fetchPart { repo.fetchHerbsChangedSince(sinceMs) }
            .getOrElse { return DeltaOutcome.Failed(it) }
        // Without a verified count the merge could silently keep deleted herbs, so nothing is committed.
        val remoteCount = repo.fetchHerbCountFromServer()
            ?: return DeltaOutcome.Failed(IllegalStateException("remote herb count unavailable"))
        val merged = CatalogMerger.merge(_rawHerbs.value, changed.map { it.herb }) { it.id }
        if (CatalogSyncPlanner.needsFullResync(merged.size, remoteCount)) return DeltaOutcome.NeedsFull

        val categories = fetchPart { repo.fetchCategories(true) }.getOrElse { return DeltaOutcome.Failed(it) }
        val blendsResult = fetchPart { repo.fetchBlends(true) }
        val blends = blendsResult.getOrNull() ?: _rawBlends.value

        val newMax = CatalogSyncPlanner.maxAfterDelta(catalogMaxUpdatedAt, changed.mapNotNull { it.updatedAtMs })
        commitCatalog(merged, categories, blends, newMax, remote?.version)
        com.salman.herbalencyclopedia.data.remote.FetchLog.add(
            container.appContext,
            com.salman.herbalencyclopedia.data.remote.FetchLog.Source.FIREBASE,
            true,
            "مزامنة تفاضلية للكتالوج",
            "تغيّر ${changed.size} · الإجمالي ${merged.size} · version = ${remote?.version} · " +
                (android.os.SystemClock.elapsedRealtime() - startedAt) + "ms"
        )
        if (blendsResult.isFailure) scheduleBlendsRetry()
        return DeltaOutcome.Applied
    }

    private suspend fun commitCatalog(
        herbs: List<Herb>,
        categories: List<Category>,
        blends: List<Blend>,
        maxUpdatedAt: Long,
        version: Long?
    ) {
        _rawCategories.value = categories
        _rawHerbs.value = herbs
        _rawBlends.value = blends
        if (herbs.isNotEmpty()) {
            runCatching {
                container.preferencesRepository.saveCatalogCache(herbs, categories, blends, maxUpdatedAt)
                catalogMaxUpdatedAt = maxUpdatedAt
                catalogLastSyncAt = System.currentTimeMillis()
                if (version != null) container.preferencesRepository.setCatalogVersion(version)
            }.onFailure { android.util.Log.w("AppViewModel", "catalog cache save failed", it) }
        }
    }

    private suspend fun fullCatalogSync(
        remote: CatalogSyncPlanner.RemoteMeta?,
        syncStartedAt: Long,
        reason: String
    ) {
        var categories: List<Category>? = null
        var herbs: List<Herb>? = null
        var herbsMaxStamp = 0L
        var blends: List<Blend>? = null
        var lastError: Throwable? = null
        var blendsError: Throwable? = null
        val remoteVersion = remote?.version

        for (attempt in 1..MAX_CATALOG_SYNC_ATTEMPTS) {
            coroutineScope {
                val jobs = mutableListOf<Deferred<Unit>>()
                if (categories == null) jobs += async {
                    fetchPart { container.herbRepository.fetchCategories(true) }
                        .onSuccess { categories = it; advanceProgress(SYNC_WEIGHT_CATEGORIES) }
                        .onFailure { lastError = it }
                    Unit
                }
                if (herbs == null) jobs += async {
                    fetchPart { container.herbRepository.fetchAllHerbsStamped(true) { loaded, total -> advanceHerbsProgress(loaded, total) } }
                        .onSuccess { fetched ->
                            herbs = fetched.herbs
                            herbsMaxStamp = fetched.maxUpdatedAtMs
                            finishHerbsProgress()
                        }
                        .onFailure { lastError = it }
                    Unit
                }
                if (blends == null) jobs += async {
                    fetchPart { container.herbRepository.fetchBlends(true) }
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
            commitCatalog(
                finalHerbs, finalCategories, finalBlends,
                CatalogSyncPlanner.baselineAfterFull(herbsMaxStamp), remoteVersion
            )
            com.salman.herbalencyclopedia.data.remote.FetchLog.add(
                container.appContext,
                com.salman.herbalencyclopedia.data.remote.FetchLog.Source.FIREBASE,
                true,
                "مزامنة كاملة للكتالوج من فايربيس",
                "أعشاب ${finalHerbs.size} · تصنيفات ${finalCategories.size} · خلطات ${finalBlends.size}" +
                    " · version = $remoteVersion · " + (android.os.SystemClock.elapsedRealtime() - syncStartedAt) + "ms" +
                    " · السبب: $reason" +
                    (blendsError?.let { "\nتعذّر جلب الخلطات: " + FetchDiagnostics.describeThrowable(it) } ?: "")
            )
            finishSyncUi()
            if (blends == null) scheduleBlendsRetry()
            return
        }

        val hasLocalData = _rawHerbs.value.isNotEmpty()
        com.salman.herbalencyclopedia.data.remote.FetchLog.add(
            container.appContext,
            com.salman.herbalencyclopedia.data.remote.FetchLog.Source.FIREBASE,
            false,
            "فشلت مزامنة الكتالوج من فايربيس",
            (lastError?.let { FetchDiagnostics.describeThrowable(it) } ?: "انتهت المهلة دون رد من الخادم") +
                "\n" + (android.os.SystemClock.elapsedRealtime() - syncStartedAt) + "ms" +
                (if (hasLocalData) " · يتم عرض البيانات المحفوظة" else " · لا توجد بيانات محفوظة")
        )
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

    private var imageMigrationJob: Job? = null

    /**
     * Admin only. Moves every `data:image` value of herbs and blends into Firebase Storage, one record at a time
     * (see [InlineImageMigrationRunner] for the guarantees). Safe to run repeatedly: finished records are skipped.
     */
    fun migrateInlineImages(onResult: (Boolean, String?) -> Unit) {
        if (imageMigrationJob?.isActive == true) {
            onResult(false, "image migration is already running")
            return
        }
        imageMigrationJob = viewModelScope.launch {
            val outcome = runCatching {
                check(container.authRepository.isAdmin) { "administrator sign-in required" }
                val targets = _rawHerbs.value
                    .filter { it.imageUrl?.startsWith("data:image/") == true }
                    .map { InlineImageTarget("herbs", it.id, it.imageUrl.orEmpty()) } +
                    _rawBlends.value
                        .filter { it.imageUrl?.startsWith("data:image/") == true }
                        .map { InlineImageTarget("blends", it.id, it.imageUrl.orEmpty()) }
                val runner = InlineImageMigrationRunner(
                    backend = StorageMigrationBackend(AppImageStorage.uploader, container.herbRepository),
                    base64 = AndroidBase64Codec
                )
                val report = runner.run(targets)
                report.failures.forEach {
                    android.util.Log.w("AppViewModel", "image migration failed for ${it.target.collection}/${it.target.id}: ${it.result}")
                }
                if (report.migrated > 0) container.herbRepository.bumpCatalogVersion()
                report
            }
            outcome
                .onSuccess { report -> onResult(report.allSucceeded, report.describe()) }
                .onFailure { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    onResult(false, HerbRepository.describeError(e))
                }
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
                    _rawBlends.value,
                    catalogMaxUpdatedAt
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

    /** Translates [fields] (name -> Arabic text) and records provenance + originals for the UI. */
    private suspend fun translateFields(fields: Map<String, String>): Pair<Map<String, String>, TranslationInfo> {
        val repo = container.translationRepository
        val results = coroutineScope { fields.map { (k, v) -> k to async { repo.translateDetailed(v) } }.map { it.first to it.second.await() } }
        val texts = results.associate { (k, r) -> k to r.text }
        val machine = results.filter { it.second.isMachine }.map { it.first }.toSet()
        val originals = results.filter { it.second.provenance != Provenance.ORIGINAL }.associate { (k, r) -> k to r.original }
        return texts to TranslationInfo(machine, originals)
    }

    private suspend fun translateHerbs(herbs: List<Herb>, language: AppLanguage): List<Herb> {
        if (language == AppLanguage.ARABIC || herbs.isEmpty()) return herbs
        return coroutineScope {
            herbs.map { herb ->
                async {
                    val (t, info) = translateFields(mapOf(
                        TranslationInfo.F_NAME to herb.name, TranslationInfo.F_BENEFITS to herb.benefits,
                        TranslationInfo.F_USAGE to herb.usage, TranslationInfo.F_WARNINGS to herb.warnings,
                        TranslationInfo.F_HARMS to herb.harms, TranslationInfo.F_NOTES to herb.notes
                    ))
                    herb.copy(
                        name = t.getValue(TranslationInfo.F_NAME), benefits = t.getValue(TranslationInfo.F_BENEFITS),
                        usage = t.getValue(TranslationInfo.F_USAGE), warnings = t.getValue(TranslationInfo.F_WARNINGS),
                        harms = t.getValue(TranslationInfo.F_HARMS), notes = t.getValue(TranslationInfo.F_NOTES),
                        translation = info.takeIf { it.originals.isNotEmpty() }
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
        return coroutineScope {
            blends.map { blend ->
                async {
                    val (t, info) = translateFields(mapOf(
                        TranslationInfo.F_NAME to blend.name, TranslationInfo.F_BENEFITS to blend.benefits,
                        TranslationInfo.F_USAGE to blend.usage, TranslationInfo.F_WARNINGS to blend.warnings,
                        TranslationInfo.F_NOTES to blend.notes
                    ))
                    blend.copy(
                        name = t.getValue(TranslationInfo.F_NAME), benefits = t.getValue(TranslationInfo.F_BENEFITS),
                        usage = t.getValue(TranslationInfo.F_USAGE), warnings = t.getValue(TranslationInfo.F_WARNINGS),
                        notes = t.getValue(TranslationInfo.F_NOTES),
                        translation = info.takeIf { it.originals.isNotEmpty() }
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

    fun moderateLearned(docId: String, approve: Boolean, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            onDone(container.semoLearningRepository.moderate(docId, approve))
        }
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

    fun importCatalogFromJson(json: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val outcome = runCatching {
                val data = withContext(Dispatchers.Default) { CatalogFile.parse(json.trim().removePrefix("\uFEFF")) }
                container.preferencesRepository.saveCatalogCache(data.herbs, data.categories, data.blends)
                data
            }
            outcome
                .onSuccess { data ->
                    _rawCategories.value = data.categories
                    _rawHerbs.value = data.herbs
                    _rawBlends.value = data.blends
                    // An imported file carries no updated_at stamps: force one full resync before any delta.
                    catalogMaxUpdatedAt = 0L
                    _syncProgress.value = _syncProgress.value.copy(fraction = 1f, failed = false)
                    _uiState.value = _uiState.value.copy(isLoading = false, error = null)
                    onResult(true, null)
                }
                .onFailure { onResult(false, FetchDiagnostics.describeThrowable(it)) }
        }
    }

    fun toggleFavorite(herbId: String) {
        viewModelScope.launch { container.preferencesRepository.toggleFavorite(herbId) }
    }

    fun login(email: String, password: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = container.authRepository.login(email, password)
            isLoggedIn = result.success
            isAdmin = result.isAdmin
            if (result.isAdmin) {
                stopCatalogMetaListener()
                startAdminLiveSync()
            }
            restartWebHerbsListener()
            onResult(result.success, result.message)
        }
    }

    fun logout() {
        container.authRepository.logout()
        isLoggedIn = false
        isAdmin = false
        stopAdminLiveSync()
        startCatalogMetaListener()
        restartWebHerbsListener()
    }

    private fun restartWebHerbsListener() {
        webHerbsJob?.cancel()
        _webHerbs.value = emptyList()
        startWebHerbsListener()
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


    private fun installId(): String {
        val prefs = container.appContext.getSharedPreferences("install", android.content.Context.MODE_PRIVATE)
        val existing = prefs.getString("id", null)
        if (existing != null) return existing
        val created = java.util.UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString("id", created).apply()
        return created
    }

    private suspend fun identityUid(): String {
        val signedIn = container.authRepository.currentUser?.uid
        if (signedIn != null) return signedIn
        return withTimeoutOrNull(5000) { container.authRepository.ensureAnonymousUid() }
            ?: error("no authenticated identity available")
    }

    fun pingDeviceIfDue() {
        if (BuildConfig.HAS_ADMIN) return
        val now = System.currentTimeMillis()
        val last = lastDevicePingAt.get().let { if (it > now) 0L else it }
        if (now - last < DEVICE_PING_INTERVAL_MS) return
        // Only one ping may be in flight; concurrent callers (init, network callback, resume) are dropped.
        if (!pingInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val prefs = container.appContext.getSharedPreferences("install", android.content.Context.MODE_PRIVATE)
                val first = !prefs.getBoolean("registered", false)
                val result = runCatching {
                    val deviceId = identityUid()
                    container.deviceStatsRepository.pingDevice(deviceId, BuildConfig.FLAVOR, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, first)
                }
                val failure = result.exceptionOrNull()
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                if (failure == null) {
                    lastDevicePingAt.set(now)
                    prefs.edit().putLong("last_ping_at", now).apply()
                    if (first) prefs.edit().putBoolean("registered", true).apply()
                    flushPendingFeedback()
                } else if (pingFailureReported.compareAndSet(false, true)) {
                    runCatching {
                        container.crashLogRepository.report(
                            RuntimeException("device ping failed: " + failure.javaClass.simpleName + ": " + (failure.message ?: ""), failure),
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE,
                            BuildConfig.FLAVOR,
                            Build.MODEL ?: "",
                            Build.VERSION.RELEASE ?: ""
                        )
                    }
                }
            } finally {
                pingInFlight.set(false)
            }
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
            }.onFailure { e ->
                deviceStatsError = "تعذّر جلب إحصائية الأجهزة: " + (e.message ?: e.javaClass.simpleName).take(160)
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
                .onFailure { e -> deviceGrowthError = "تعذّر جلب بيانات نمو الأجهزة: " + (e.message ?: e.javaClass.simpleName).take(160) }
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
                .onFailure { e ->
                    val partial = e as? com.salman.herbalencyclopedia.data.repository.PartialDeleteException
                    if (partial != null) refreshCrashLogs()
                    onResult(false, if (partial != null) "توقّف المسح قبل اكتماله: حُذف ${partial.deleted} سجلاً فقط." else "تعذّر مسح سجل الأعطال.")
                }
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

    private enum class FeedbackOutcome { SENT, QUEUED, REJECTED }

    /**
     * Honest feedback pipeline: the item is persisted first, then sent with an idempotent id.
     * onDone(true, null) means the server acknowledged it. onDone(false, message) means it was NOT
     * delivered; the message says whether it stays queued for automatic retry or was rejected.
     */
    fun submitFeedback(
        targetType: String,
        targetId: String,
        targetName: String,
        message: String,
        senderName: String?,
        onDone: (Boolean, String?) -> Unit
    ) {
        val text = message.trim()
        if (text.isEmpty()) {
            onDone(false, "\u0627\u0643\u062a\u0628 \u0645\u0644\u0627\u062d\u0638\u062a\u0643 \u0623\u0648\u0644\u0627\u064b.")
            return
        }
        viewModelScope.launch {
            val item = feedbackQueue.add(targetType, targetId, targetName, text, senderName)
            when (sendPendingFeedback(item, FEEDBACK_SEND_TIMEOUT_MS)) {
                FeedbackOutcome.SENT -> onDone(true, null)
                FeedbackOutcome.QUEUED -> onDone(false, "\u062a\u0639\u0630\u0651\u0631 \u0627\u0644\u0625\u0631\u0633\u0627\u0644 \u0627\u0644\u0646. \u062d\u0641\u0638\u062a \u0645\u0644\u0627\u062d\u0638\u062a\u0643 \u0639\u0644\u0649 \u062c\u0647\u0627\u0632\u0643 \u0648\u0633\u062a\u064f\u0631\u0633\u064e\u0644 \u062a\u0644\u0642\u0627\u0626\u064a\u0627\u064b \u0639\u0646\u062f \u062a\u0648\u0641\u0631 \u0627\u0644\u0627\u062a\u0635\u0627\u0644.")
                FeedbackOutcome.REJECTED -> onDone(false, "\u0631\u0641\u0636 \u0627\u0644\u062e\u064e\u062f\u0645 \u0627\u0644\u0645\u0644\u0627\u062d\u0638\u0629 \u0648\u0644\u0645 \u062a\u064f\u0631\u0633\u064e\u0644.")
            }
        }
    }

    private suspend fun sendPendingFeedback(
        item: com.salman.herbalencyclopedia.data.repository.PendingFeedback,
        timeoutMs: Long
    ): FeedbackOutcome {
        val uid = container.authRepository.currentUser?.uid
            ?: withTimeoutOrNull(5000) { container.authRepository.ensureAnonymousUid() }
            ?: return FeedbackOutcome.QUEUED
        return try {
            val done = withTimeoutOrNull(timeoutMs) {
                container.feedbackRepository.submitPending(item, uid)
                true
            }
            if (done == true) {
                feedbackQueue.remove(item.id)
                FeedbackOutcome.SENT
            } else {
                FeedbackOutcome.QUEUED
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (com.salman.herbalencyclopedia.data.repository.isPermanentFirestoreError(e)) {
                android.util.Log.w("AppViewModel", "feedback rejected by server", e)
                feedbackQueue.remove(item.id)
                FeedbackOutcome.REJECTED
            } else {
                android.util.Log.w("AppViewModel", "feedback send failed, kept in queue", e)
                FeedbackOutcome.QUEUED
            }
        }
    }

    fun flushPendingFeedback() {
        if (!flushingFeedback.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                for (item in feedbackQueue.all()) {
                    if (sendPendingFeedback(item, FEEDBACK_FLUSH_TIMEOUT_MS) == FeedbackOutcome.QUEUED) break
                }
            } finally {
                flushingFeedback.set(false)
            }
        }
    }

    fun onNetworkAvailable() {
        if (!BuildConfig.HAS_ADMIN) pingDeviceIfDue()
        flushPendingFeedback()
        // Recovery after reconnection: restart Semo listeners that gave up after bounded retries.
        startLearnedListener()
        startWebHerbsListener()
        if (!isAdmin) startCatalogMetaListener()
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
