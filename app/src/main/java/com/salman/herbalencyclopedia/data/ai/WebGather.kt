package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.search.GroundedPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * جمع معلومات من الإنترنت بلا مفتاح API: ويكيبيديا العربية (واجهتها الرسمية المجانية).
 * لا نقرأ صفحات نتائج جوجل مباشرة لأن ذلك مخالف لشروطها وهشّ؛ البحث عبر جوجل يتم فقط
 * عن طريق Gemini (أداة google_search) في [OnlineAssistant.lookupHerb] عند توفر المفتاح.
 */
object WebGather {

    const val FIELD = "معلومات عامة"
    private const val MAX_POINTS = 6
    private const val MIN_SENTENCE = 25
    private const val MAX_SENTENCE = 300
    private const val UA = "HerbalEncyclopedia/1.0 (Android; Semo assistant)"

    private val generic = setOf(
        "فوائد", "فائده", "فائدة", "اضرار", "ضرر", "استخدام", "استخدامات", "عشبه", "عشبة", "الاعشاب",
        "هل", "كيف", "ماهي", "ماهو", "تفيد", "طريقه", "طريقة", "للصحه", "للصحة", "يفيد", "مضار", "اعراض"
    )

    private fun get(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        return try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun keyTokens(question: String): List<String> =
        question.split(Regex("[^\\p{L}]+"))
            .map { ArabicLexicon.stripAl(ArabicLexicon.normalizeText(it)) }
            .filter { it.length >= 4 && it !in generic }

    suspend fun gather(question: String): List<GroundedPoint> = withContext(Dispatchers.IO) {
        try {
            val q = URLEncoder.encode(question.trim(), "UTF-8")
            val search = get(
                "https://ar.wikipedia.org/w/api.php?action=query&list=search&srsearch=$q" +
                    "&srlimit=3&format=json&utf8=1"
            ) ?: return@withContext emptyList()
            val hits = JSONObject(search).optJSONObject("query")?.optJSONArray("search")
                ?: return@withContext emptyList()
            val tokens = keyTokens(question)
            for (i in 0 until hits.length()) {
                val title = hits.getJSONObject(i).optString("title").trim()
                if (title.isBlank()) continue
                val t = URLEncoder.encode(title, "UTF-8")
                val page = get(
                    "https://ar.wikipedia.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1" +
                        "&redirects=1&titles=$t&format=json&utf8=1"
                ) ?: continue
                val pages = JSONObject(page).optJSONObject("query")?.optJSONObject("pages") ?: continue
                val key = pages.keys().asSequence().firstOrNull() ?: continue
                val extract = pages.optJSONObject(key)?.optString("extract").orEmpty().trim()
                if (extract.length < 80) continue
                // لا نقبل صفحة لا تمتّ للسؤال بصلة (اسم العشبة لا يظهر في عنوانها ولا مقدمتها).
                val haystack = ArabicLexicon.normalizeText(title + " " + extract.take(400))
                if (tokens.isNotEmpty() && tokens.none { haystack.contains(it) }) continue
                val sentences = extract.split(Regex("(?<=[.!؟?])\\s+|\\n+"))
                    .map { it.trim() }
                    .filter { it.length >= MIN_SENTENCE }
                    .map { if (it.length > MAX_SENTENCE) it.take(MAX_SENTENCE).trimEnd() + "…" else it }
                    .take(MAX_POINTS)
                if (sentences.isEmpty()) continue
                return@withContext sentences.map {
                    GroundedPoint("web:$title", title, FIELD, it, 1.0)
                }
            }
            emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
}
