package com.salman.herbalencyclopedia.data.translate

import android.content.Context
import java.io.File

/**
 * Facade used by the UI. Policy (see [TranslationResolver]): reviewed stored translation, then on-device ML Kit
 * (cached incrementally in SQLite), else the original text. The unofficial translate_a/single web endpoint was removed.
 */
class TranslationRepository private constructor(context: Context) {

    private val resolver = TranslationResolver(
        reviewed = AssetReviewedTranslations(context.applicationContext),
        machine = ChunkedMachineTranslator(MlKitMachineTranslator()),
        store = SqliteTranslationStore(context.applicationContext)
    )

    init {
        // The old JSON cache held output of the removed web endpoint with unknown provenance: discard it.
        File(context.applicationContext.filesDir, "translation_cache_v2.json").let { if (it.exists()) it.delete() }
    }

    suspend fun translateDetailed(text: String, targetLang: String = "en", sourceLang: String = "ar"): TranslatedText =
        resolver.resolve(text, sourceLang, targetLang)

    /** Text only. Callers that show medical content must use [translateDetailed] and label machine output. */
    suspend fun translate(text: String, targetLang: String, sourceLang: String = "ar"): String =
        resolver.resolve(text, sourceLang, targetLang).text

    companion object {
        @Volatile private var instance: TranslationRepository? = null
        fun shared(context: Context): TranslationRepository =
            instance ?: synchronized(this) { instance ?: TranslationRepository(context).also { instance = it } }
    }
}
