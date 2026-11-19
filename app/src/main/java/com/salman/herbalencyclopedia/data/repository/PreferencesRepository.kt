package com.salman.herbalencyclopedia.data.repository

import android.content.Context
import com.salman.herbalencyclopedia.BuildConfig
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.salman.herbalencyclopedia.data.ai.AiConfig
import com.salman.herbalencyclopedia.data.ai.TrainedExample
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import com.salman.herbalencyclopedia.ui.theme.PerformanceMode
import com.salman.herbalencyclopedia.ui.theme.ThemePalette
import com.salman.herbalencyclopedia.ui.theme.recommendedPerformanceMode
import com.salman.herbalencyclopedia.ui.util.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "herbal_prefs")

private const val AI_ENTRY_SEP = "\u241F"

data class CatalogSnapshot(
    val herbs: List<Herb>,
    val categories: List<Category>,
    val blends: List<Blend>,

    val lastSyncAt: Long
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val FAVORITES = stringSetPreferencesKey("favorite_herb_ids")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val FONT_SCALE = intPreferencesKey("font_scale")
        val GLASS_LEVEL = intPreferencesKey("glass_level")
        val AMOLED = androidx.datastore.preferences.core.booleanPreferencesKey("amoled")
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val RECENT_HERBS = stringPreferencesKey("recent_herbs")
        val HERBS_TAB = androidx.datastore.preferences.core.intPreferencesKey("herbs_tab")
        val PERFORMANCE_MODE = stringPreferencesKey("performance_mode")
        val TERMS_ACCEPTED = booleanPreferencesKey("terms_accepted")

        val APP_LANGUAGE = stringPreferencesKey("app_language")

        val SEMO_INTRO_SEEN = booleanPreferencesKey("semo_intro_seen")

        val AI_SIMILARITY_THRESHOLD = floatPreferencesKey("ai_similarity_threshold")
        val AI_SEARCH_THRESHOLD = floatPreferencesKey("ai_search_threshold")
        val AI_EXTRA_STOPWORDS = stringSetPreferencesKey("ai_extra_stopwords")

        val AI_SYNONYMS = stringSetPreferencesKey("ai_synonyms")
        val AI_TRAINED_EXAMPLES = stringSetPreferencesKey("ai_trained_examples")
        val AI_TRAINED_THRESHOLD = floatPreferencesKey("ai_trained_threshold")

        val AI_AUTO_LEARNED_EXAMPLES = stringSetPreferencesKey("ai_auto_learned_examples")
        val AI_AUTO_LEARN_ENABLED = booleanPreferencesKey("ai_auto_learn_enabled")

        val CATALOG_HERBS_JSON = stringPreferencesKey("catalog_herbs_json")
        val CATALOG_CATEGORIES_JSON = stringPreferencesKey("catalog_categories_json")
        val CATALOG_BLENDS_JSON = stringPreferencesKey("catalog_blends_json")
        val CATALOG_LAST_SYNC_AT = longPreferencesKey("catalog_last_sync_at")
        val CATALOG_VERSION = longPreferencesKey("catalog_version")
        val LEARNED_WIPE_SEEN = longPreferencesKey("semo_learned_wipe_seen")

        val LAST_NOTIFIED_UPDATE_VERSION = stringPreferencesKey("last_notified_update_version")
    }

    private fun <T> prefFlow(transform: (Preferences) -> T): Flow<T> =
        context.dataStore.data.map(transform).distinctUntilChanged().flowOn(Dispatchers.Default)

    val favoriteIds: Flow<Set<String>> = prefFlow {
        it[Keys.FAVORITES] ?: emptySet()
    }

    val termsAccepted: Flow<Boolean> = prefFlow {
        it[Keys.TERMS_ACCEPTED] ?: false
    }

    val semoIntroSeen: Flow<Boolean> = prefFlow {
        it[Keys.SEMO_INTRO_SEEN] ?: false
    }

    val recentHerbIds: Flow<List<String>> = prefFlow {
        (it[Keys.RECENT_HERBS] ?: "").split(',').filter { id -> id.isNotBlank() }
    }

    suspend fun addRecentHerb(id: String) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.RECENT_HERBS] ?: "").split(',').filter { it.isNotBlank() && it != id }
            prefs[Keys.RECENT_HERBS] = (listOf(id) + current).take(12).joinToString(",")
        }
    }

    val herbsTab: Flow<Int> = prefFlow { it[Keys.HERBS_TAB] ?: 1 }

    suspend fun setHerbsTab(tab: Int) {
        context.dataStore.edit { it[Keys.HERBS_TAB] = tab.coerceIn(0, 1) }
    }

    val darkMode: Flow<Boolean?> = prefFlow {
        it[Keys.DARK_MODE]
    }

    val dynamicColor: Flow<Boolean> = prefFlow {
        it[Keys.USE_DYNAMIC_COLOR] ?: false
    }

    val fontScale: Flow<Int> = prefFlow { it[Keys.FONT_SCALE] ?: 0 }

    val amoled: Flow<Boolean> = prefFlow { it[Keys.AMOLED] ?: false }

    val glassLevel: Flow<Int> = prefFlow { (it[Keys.GLASS_LEVEL] ?: 3).coerceIn(0, 4) }

    val themePalette: Flow<ThemePalette> = prefFlow {
        ThemePalette.fromId(it[Keys.THEME_PALETTE])
    }

    private val recommendedMode: PerformanceMode by lazy { recommendedPerformanceMode(context) }

    val performanceMode: Flow<PerformanceMode> = prefFlow {
        PerformanceMode.fromId(it[Keys.PERFORMANCE_MODE], fallback = recommendedMode)
    }

    val appLanguage: Flow<AppLanguage> = prefFlow {
        AppLanguage.fromCode(it[Keys.APP_LANGUAGE])
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        withContext(Dispatchers.IO) {
            context.getSharedPreferences(LANGUAGE_MIRROR_FILE, Context.MODE_PRIVATE)
                .edit().putString(LANGUAGE_MIRROR_KEY, language.code).apply()
        }
        context.dataStore.edit { prefs -> prefs[Keys.APP_LANGUAGE] = language.code }
    }

    suspend fun syncLanguageMirror() {
        val code = withContext(Dispatchers.IO) {
            context.dataStore.data.first()[Keys.APP_LANGUAGE]
        } ?: return
        withContext(Dispatchers.IO) {
            context.getSharedPreferences(LANGUAGE_MIRROR_FILE, Context.MODE_PRIVATE)
                .edit().putString(LANGUAGE_MIRROR_KEY, code).apply()
        }
    }

    companion object {
        private const val LANGUAGE_MIRROR_FILE = "language_mirror"
        private const val LANGUAGE_MIRROR_KEY = "app_language"
        private const val CATALOG_FILE_NAME = "catalog_cache.json"

        fun getSavedLanguageCode(context: Context): String =
            context.getSharedPreferences(LANGUAGE_MIRROR_FILE, Context.MODE_PRIVATE)
                .getString(LANGUAGE_MIRROR_KEY, null) ?: AppLanguage.ARABIC.code
    }

    suspend fun toggleFavorite(herbId: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITES] ?: emptySet()
            prefs[Keys.FAVORITES] = if (herbId in current) current - herbId else current + herbId
        }
    }

    suspend fun getLearnedWipeSeen(): Long = context.dataStore.data.first()[Keys.LEARNED_WIPE_SEEN] ?: 0L

    suspend fun setLearnedWipeSeen(stamp: Long) {
        context.dataStore.edit { it[Keys.LEARNED_WIPE_SEEN] = stamp }
    }

    suspend fun getCatalogVersion(): Long? = context.dataStore.data.first()[Keys.CATALOG_VERSION]

    suspend fun setCatalogVersion(version: Long) {
        context.dataStore.edit { prefs -> prefs[Keys.CATALOG_VERSION] = version }
    }

    suspend fun setDarkMode(enabled: Boolean?) {
        context.dataStore.edit { prefs ->
            if (enabled == null) prefs.remove(Keys.DARK_MODE) else prefs[Keys.DARK_MODE] = enabled
        }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAmoled(enabled: Boolean) { context.dataStore.edit { it[Keys.AMOLED] = enabled } }
    suspend fun setGlassLevel(level: Int) { context.dataStore.edit { it[Keys.GLASS_LEVEL] = level.coerceIn(0, 4) } }
    suspend fun setFontScale(level: Int) { context.dataStore.edit { it[Keys.FONT_SCALE] = level.coerceIn(0, 4) } }
    suspend fun setThemePalette(palette: ThemePalette) {
        context.dataStore.edit { prefs -> prefs[Keys.THEME_PALETTE] = palette.name }
    }
    suspend fun clearFavorites() { context.dataStore.edit { it[Keys.FAVORITES] = emptySet() } }

    suspend fun setPerformanceMode(mode: PerformanceMode) {
        context.dataStore.edit { prefs -> prefs[Keys.PERFORMANCE_MODE] = mode.name }
    }

    suspend fun setTermsAccepted(accepted: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.TERMS_ACCEPTED] = accepted }
    }

    suspend fun setSemoIntroSeen(seen: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.SEMO_INTRO_SEEN] = seen }
    }

    val aiSimilarityThreshold: Flow<Float> = prefFlow {
        it[Keys.AI_SIMILARITY_THRESHOLD] ?: AiConfig.defaultSimilarityThreshold.toFloat()
    }
    val aiSearchThreshold: Flow<Float> = prefFlow {
        it[Keys.AI_SEARCH_THRESHOLD] ?: AiConfig.defaultSearchThreshold.toFloat()
    }
    val aiExtraStopWords: Flow<Set<String>> = prefFlow {
        it[Keys.AI_EXTRA_STOPWORDS] ?: emptySet()
    }

    suspend fun setAiSimilarityThreshold(value: Float) {
        context.dataStore.edit { it[Keys.AI_SIMILARITY_THRESHOLD] = value }
    }
    suspend fun setAiSearchThreshold(value: Float) {
        context.dataStore.edit { it[Keys.AI_SEARCH_THRESHOLD] = value }
    }
    suspend fun setAiExtraStopWords(words: Set<String>) {
        context.dataStore.edit { it[Keys.AI_EXTRA_STOPWORDS] = words }
    }
    suspend fun resetAiSettings() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.AI_SIMILARITY_THRESHOLD)
            prefs.remove(Keys.AI_SEARCH_THRESHOLD)
            prefs.remove(Keys.AI_EXTRA_STOPWORDS)
            prefs.remove(Keys.AI_SYNONYMS)
            prefs.remove(Keys.AI_TRAINED_EXAMPLES)
            prefs.remove(Keys.AI_TRAINED_THRESHOLD)
            prefs.remove(Keys.AI_AUTO_LEARNED_EXAMPLES)
            prefs.remove(Keys.AI_AUTO_LEARN_ENABLED)
        }
    }

    val aiSynonyms: Flow<Map<String, String>> = prefFlow { prefs ->
        (prefs[Keys.AI_SYNONYMS] ?: emptySet()).mapNotNull { entry ->
            val parts = entry.split(AI_ENTRY_SEP, limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) parts[0] to parts[1] else null
        }.toMap()
    }

    val aiTrainedExamples: Flow<List<TrainedExample>> = prefFlow { prefs ->
        (prefs[Keys.AI_TRAINED_EXAMPLES] ?: emptySet()).mapNotNull { entry ->
            val parts = entry.split(AI_ENTRY_SEP, limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) TrainedExample(parts[0], parts[1]) else null
        }
    }

    val aiTrainedThreshold: Flow<Float> = prefFlow {
        it[Keys.AI_TRAINED_THRESHOLD] ?: AiConfig.defaultTrainedThreshold.toFloat()
    }

    suspend fun setAiSynonyms(synonyms: Map<String, String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AI_SYNONYMS] = synonyms.map { (word, meaning) -> "$word$AI_ENTRY_SEP$meaning" }.toSet()
        }
    }

    suspend fun setAiTrainedExamples(examples: List<TrainedExample>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AI_TRAINED_EXAMPLES] = examples.map { "${it.pattern}$AI_ENTRY_SEP${it.response}" }.toSet()
        }
    }

    suspend fun setAiTrainedThreshold(value: Float) {
        context.dataStore.edit { it[Keys.AI_TRAINED_THRESHOLD] = value }
    }

    val aiAutoLearnedExamples: Flow<List<TrainedExample>> = prefFlow { prefs ->
        (prefs[Keys.AI_AUTO_LEARNED_EXAMPLES] ?: emptySet()).mapNotNull { entry ->
            val parts = entry.split(AI_ENTRY_SEP, limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) TrainedExample(parts[0], parts[1]) else null
        }
    }

    val aiAutoLearnEnabled: Flow<Boolean> = prefFlow {
        it[Keys.AI_AUTO_LEARN_ENABLED] ?: AiConfig.defaultAutoLearnEnabled
    }

    suspend fun setAiAutoLearnedExamples(examples: List<TrainedExample>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AI_AUTO_LEARNED_EXAMPLES] = examples.map { "${it.pattern}$AI_ENTRY_SEP${it.response}" }.toSet()
        }
    }

    suspend fun setAiAutoLearnEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AI_AUTO_LEARN_ENABLED] = enabled }
    }

    private val catalogFile: File by lazy { File(context.filesDir, CATALOG_FILE_NAME) }

    @Volatile
    private var legacyCatalogCleared = false

    suspend fun loadCachedCatalog(): CatalogSnapshot? = withContext(Dispatchers.IO) {
        runCatching { readCatalogFile() }.getOrNull() ?: runCatching { readLegacyCatalog() }.getOrNull()
    }

    private fun readCatalogFile(): CatalogSnapshot? {
        val file = catalogFile
        if (!file.exists() || file.length() == 0L) return null
        val root = JSONObject(file.readText(Charsets.UTF_8))
        return CatalogSnapshot(
            herbs = decodeHerbs(root.getJSONArray("herbs")),
            categories = decodeCategories(root.getJSONArray("categories")),
            blends = decodeBlends(root.getJSONArray("blends")),
            lastSyncAt = root.optLong("last_sync_at", 0L)
        )
    }

    private suspend fun readLegacyCatalog(): CatalogSnapshot? {
        val prefs = context.dataStore.data.first()
        val herbsJson = prefs[Keys.CATALOG_HERBS_JSON] ?: return null
        val categoriesJson = prefs[Keys.CATALOG_CATEGORIES_JSON] ?: return null
        val blendsJson = prefs[Keys.CATALOG_BLENDS_JSON] ?: return null
        val lastSyncAt = prefs[Keys.CATALOG_LAST_SYNC_AT] ?: return null
        return CatalogSnapshot(
            herbs = decodeHerbs(JSONArray(herbsJson)),
            categories = decodeCategories(JSONArray(categoriesJson)),
            blends = decodeBlends(JSONArray(blendsJson)),
            lastSyncAt = lastSyncAt
        )
    }

    suspend fun saveCatalogCache(herbs: List<Herb>, categories: List<Category>, blends: List<Blend>) {
        withContext(Dispatchers.IO) {
            val root = JSONObject()
                .put("herbs", encodeHerbs(herbs))
                .put("categories", encodeCategories(categories))
                .put("blends", encodeBlends(blends))
                .put("last_sync_at", System.currentTimeMillis())
            val target = catalogFile
            val temp = File(target.parentFile, "$CATALOG_FILE_NAME.tmp")
            temp.writeText(root.toString(), Charsets.UTF_8)
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        }
        if (!legacyCatalogCleared) {
            legacyCatalogCleared = true
            context.dataStore.edit { prefs ->
                prefs.remove(Keys.CATALOG_HERBS_JSON)
                prefs.remove(Keys.CATALOG_CATEGORIES_JSON)
                prefs.remove(Keys.CATALOG_BLENDS_JSON)
                prefs.remove(Keys.CATALOG_LAST_SYNC_AT)
            }
        }
    }

    suspend fun getLastNotifiedUpdateVersion(): String? =
        context.dataStore.data.first()[Keys.LAST_NOTIFIED_UPDATE_VERSION]

    suspend fun setLastNotifiedUpdateVersion(version: String) {
        context.dataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_VERSION] = version }
    }

    private fun encodeHerbs(herbs: List<Herb>): JSONArray {
        val array = JSONArray()
        herbs.forEach { herb ->
            array.put(
                JSONObject()
                    .put("id", herb.id)
                    .put("name", herb.name)
                    .put("category_id", herb.categoryId)
                    .put("benefits", herb.benefits)
                    .put("warnings", herb.warnings)
                    .put("harms", herb.harms)
                    .put("usage", herb.usage)
                    .put("notes", herb.notes)
                    .put("image_url", herb.imageUrl)
                    .put("scientific_name", herb.scientificName)
            )
        }
        return array
    }

    private fun decodeHerbs(array: JSONArray): List<Herb> {
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Herb(
                id = o.optString("id"),
                name = o.optString("name"),
                categoryId = o.optString("category_id").ifBlank { null },
                benefits = o.optString("benefits"),
                warnings = o.optString("warnings"),
                harms = o.optString("harms"),
                usage = o.optString("usage"),
                notes = o.optString("notes"),
                imageUrl = o.optString("image_url").ifBlank { null },
                scientificName = o.optString("scientific_name")
            )
        }
    }

    private fun encodeCategories(categories: List<Category>): JSONArray {
        val array = JSONArray()
        categories.forEach { category ->
            array.put(
                JSONObject()
                    .put("id", category.id)
                    .put("name", category.name)
                    .put("icon", category.icon)
            )
        }
        return array
    }

    private fun decodeCategories(array: JSONArray): List<Category> {
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Category(
                id = o.optString("id"),
                name = o.optString("name"),
                icon = o.optString("icon").ifBlank { null }
            )
        }
    }

    private fun encodeBlends(blends: List<Blend>): JSONArray {
        val array = JSONArray()
        blends.forEach { blend ->
            array.put(
                JSONObject()
                    .put("id", blend.id)
                    .put("name", blend.name)
                    .put("herb_ids", JSONArray(blend.herbIds))
                    .put("benefits", blend.benefits)
                    .put("usage", blend.usage)
                    .put("warnings", blend.warnings)
                    .put("notes", blend.notes)
                    .put("image_url", blend.imageUrl)
            )
        }
        return array
    }

    private fun decodeBlends(array: JSONArray): List<Blend> {
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val herbIdsArray = o.optJSONArray("herb_ids") ?: JSONArray()
            Blend(
                id = o.optString("id"),
                name = o.optString("name"),
                herbIds = (0 until herbIdsArray.length()).map { j -> herbIdsArray.getString(j) },
                benefits = o.optString("benefits"),
                usage = o.optString("usage"),
                warnings = o.optString("warnings"),
                notes = o.optString("notes"),
                imageUrl = o.optString("image_url").ifBlank { null }
            )
        }
    }
}
