package com.salman.herbalencyclopedia.data.translate

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Reviewed translations bundled in assets/translations/reviewed_en.json:
 * {"version":1,"entries":[{"source":"<Arabic>","en":"<reviewed English>"}]}. Only Arabic -> English is supported.
 * Entries are added by a human reviewer; nothing here is machine generated.
 */
class AssetReviewedTranslations(private val context: Context) : ReviewedTranslationSource {
    private val mutex = Mutex()
    @Volatile private var entries: Map<String, String>? = null

    override suspend fun find(original: String, sourceLang: String, targetLang: String): String? {
        if (sourceLang != "ar" || targetLang != "en") return null
        return load()[original.trim()]
    }

    private suspend fun load(): Map<String, String> {
        entries?.let { return it }
        return mutex.withLock {
            entries ?: withContext(Dispatchers.IO) {
                val map = HashMap<String, String>()
                try {
                    val text = context.assets.open("translations/reviewed_en.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val arr = JSONObject(text).getJSONArray("entries")
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val s = o.optString("source").trim(); val e = o.optString("en").trim()
                        if (s.isNotEmpty() && e.isNotEmpty()) map[s] = e
                    }
                } catch (e: Exception) {
                    Log.e("ReviewedTranslations", "cannot read reviewed translations", e)
                }
                map
            }.also { entries = it }
        }
    }
}
