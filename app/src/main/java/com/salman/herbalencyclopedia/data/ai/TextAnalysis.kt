package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Herb

internal val baseStopWords = setOf(
    "من", "في", "على", "الى", "إلى", "عن", "مع", "هذا", "هذه", "ذلك", "تلك",
    "التي", "الذي", "و", "أو", "او", "ثم", "قد", "لا", "لم", "لن", "كان",
    "يكون", "تكون", "بعض", "كل", "أي", "اي", "ما", "هل", "أن", "ان", "كما",
    "حيث", "بين", "بعد", "قبل", "عند", "أيضا", "ايضا", "جدا", "جداً",
    "يمكن", "يجب", "يفضل", "غير", "دون", "بدون", "لها", "له", "بها", "به",

    "كيف", "شو", "ايش", "إيش", "وش", "شنو", "ليش", "ليه", "لماذا", "علاش",
    "وين", "فين", "امتى", "متى", "قديش", "كام", "ازاي", "إزاي", "شلون",
    "كيفاش", "ايهم", "أيهم"
)

internal val SPACES = Regex("\\s+")

internal val baseStopWordsNorm: Set<String> by lazy { baseStopWords.map { normalize(it) }.toSet() }

@Volatile
private var stopCache: StopCache? = null

private class StopCache(val ref: Set<String>, val value: Set<String>)

private val stopWords: Set<String>
    get() {
        val extra = AiConfig.extraStopWords
        if (extra.isEmpty()) return baseStopWordsNorm
        val cached = stopCache
        if (cached != null && cached.ref === extra) return cached.value
        val built = baseStopWordsNorm + extra.map { normalize(it) }
        stopCache = StopCache(extra, built)
        return built
    }

internal fun normalize(text: String): String = ArabicLexicon.normalizeText(text)

internal fun tokensOf(normalized: String): List<String> =
    if (normalized.isEmpty()) emptyList() else normalized.split(SPACES).filter { it.isNotBlank() }

private val ARABIC_PREFIXES = listOf("وال", "فال", "بال", "كال", "لل", "ال", "و", "ف", "ب", "ل", "ك")

private fun maxSuffix(phraseLength: Int): Int = when {
    phraseLength <= 3 -> 1
    phraseLength == 4 -> 2
    else -> 3
}

private fun suffixMatch(token: String, phrase: String): Boolean =
    token == phrase || (token.startsWith(phrase) && token.length - phrase.length <= maxSuffix(phrase.length))

private fun tokenMatchesWord(token: String, phrase: String): Boolean {
    if (suffixMatch(token, phrase)) return true
    for (prefix in ARABIC_PREFIXES) {
        if (token.length > prefix.length + 1 && token.startsWith(prefix) &&
            suffixMatch(token.substring(prefix.length), phrase)
        ) return true
    }
    return false
}

internal fun containsWord(qNorm: String, phrase: String): Boolean {
    val p = normalize(phrase)
    if (p.isBlank()) return false
    if (p.contains(' ')) return qNorm.contains(p)
    for (t in tokensOf(qNorm)) if (tokenMatchesWord(t, p)) return true
    return false
}

internal fun wordsOf(text: String): Set<String> {
    val stops = stopWords
    val base = LinkedHashSet<String>()
    for (t in tokensOf(normalize(text))) {
        if (t.length > 1 && t !in stops) base += t
    }
    return applySynonyms(DialectNormalizer.expand(base))
}

internal object DialectNormalizer {
    private val rawMap = mapOf(
        "دوا" to "علاج", "الدوا" to "العلاج", "دوى" to "علاج",
        "بيقطع" to "يوقف", "بيوقف" to "يوقف", "قاطع" to "موقف",
        "بينشف" to "يجفف", "منيح" to "جيد", "منيحة" to "جيدة",
        "زين" to "جيد", "كويس" to "جيد", "كويسة" to "جيدة",
        "بيهدي" to "يهدئ", "بيريح" to "يريح", "مريح" to "مهدئ",
        "وجعة" to "ألم", "توجعني" to "يؤلمني", "بيوجع" to "يؤلم",
        "بينفع" to "يفيد", "ينفع" to "يفيد", "نافع" to "مفيد",
        "مضر" to "ضار", "بيضر" to "يضر", "ضرر" to "ضار",
        "حبة" to "حبوب", "دقة" to "مسحوق", "مطحون" to "مسحوق",
        "بيسمن" to "يزيد الوزن", "بينحف" to "ينقص الوزن",

        "يشفي" to "يفيد", "بيشفي" to "يفيد", "شافي" to "مفيد", "شافية" to "مفيدة",
        "خواص" to "فوائد", "خاصية" to "فائدة", "منافع" to "فوائد", "منفعة" to "فائدة",
        "تنفع" to "يفيد", "عالج" to "علاج",

        "دايخ" to "دوار", "دايخة" to "دوار", "دوخة" to "دوار", "بيدوخني" to "دوار",
        "نفخة" to "انتفاخ", "منفوخ" to "منتفخ", "بينفخ" to "ينفخ",
        "قرقرة" to "غازات", "بيقرقر" to "غازات",
        "حرقان" to "حرقة", "بيحرق" to "حارق",
        "تعبان" to "متعب", "تعبانة" to "متعبة", "خمول" to "كسل",
        "بيلين" to "ملين", "بيهيج" to "يحفز", "بيسهل" to "مسهل", "بيقبض" to "قابض"
    )
    private val map: Map<String, String> by lazy {
        rawMap.mapKeys { normalize(it.key) }.mapValues { normalize(it.value) }
    }
    fun apply(word: String): String = map[word] ?: word

    fun expand(words: Set<String>): Set<String> {
        val out = LinkedHashSet<String>()
        for (w in words) for (p in apply(w).split(' ')) if (p.isNotBlank()) out += p
        return out
    }
}

@Volatile
private var synCache: SynCache? = null

private class SynCache(val ref: Map<String, String>, val table: Map<String, String>)

internal fun applySynonyms(words: Set<String>): Set<String> {
    val raw = AiConfig.synonyms
    if (raw.isEmpty()) return words
    var cache = synCache
    if (cache == null || cache.ref !== raw) {
        cache = SynCache(raw, raw.entries.associate { (k, v) -> normalize(k) to normalize(v) })
        synCache = cache
    }
    val table = cache.table
    if (table.isEmpty()) return words
    val out = LinkedHashSet<String>()
    for (w in words) {
        val mapped = table[w] ?: w
        for (p in mapped.split(' ')) if (p.isNotBlank()) out += p
    }
    return out
}

internal val POINT_SPLIT = Regex("[،\\n؛;]|(?<!\\d)[.,](?!\\d)|\\s-\\s")

internal val splitCache = HashMap<String, List<String>>()

@Synchronized
internal fun splitPoints(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    splitCache[text]?.let { return it }
    val result = text.split(POINT_SPLIT)
        .map { it.trim().trim('-', ' ') }
        .filter { it.length > 2 }
    if (splitCache.size > 20_000) splitCache.clear()
    splitCache[text] = result
    return result
}

internal fun jaccard(a: Set<String>, b: Set<String>): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val inter = a.intersect(b).size.toDouble()
    val union = a.union(b).size.toDouble()
    return if (union == 0.0) 0.0 else inter / union
}

internal fun containsAny(normalizedText: String, terms: List<String>): Boolean =
    terms.any { normalizedText.contains(normalize(it)) }

internal fun isShortExactPhraseMatch(qNorm: String, phrases: List<String>, maxWords: Int): Boolean {
    val words = tokensOf(qNorm)
    if (words.isEmpty() || words.size > maxWords) return false
    val wordSet = words.toSet()
    return phrases.any { phrase ->
        val phraseWords = tokensOf(normalize(phrase))
        phraseWords.isNotEmpty() && phraseWords.all { it in wordSet }
    }
}

internal fun normSet(vararg words: String): Set<String> =
    words.map { normalize(it) }.filter { it.isNotBlank() }.toSet()

internal fun formsSetOf(qNorm: String): Set<String> {
    val toks = tokensOf(qNorm)
    val out = HashSet<String>(toks.size * 4 + 4)
    for (t in toks) {
        out += t
        out.addAll(ArabicLexicon.formsOf(t))
    }
    return out
}

internal fun herbNames(herbs: Collection<Herb>): String = herbs.joinToString(" و") { it.name }

internal class PointInfo(val norm: String, val words: Set<String>, val expanded: Set<String>)

internal val pointCache = HashMap<String, PointInfo>()

internal var pointCacheSyn: Map<String, String>? = null

internal var pointCacheStop: Set<String>? = null

@Synchronized
internal fun pointInfo(point: String): PointInfo {
    if (pointCacheSyn !== AiConfig.synonyms || pointCacheStop !== AiConfig.extraStopWords) {
        pointCache.clear()
        pointCacheSyn = AiConfig.synonyms
        pointCacheStop = AiConfig.extraStopWords
    }
    pointCache[point]?.let { return it }
    if (pointCache.size > 30_000) pointCache.clear()
    val words = wordsOf(point)
    val info = PointInfo(normalize(point), words, words + ArabicLexicon.expandForms(words))
    pointCache[point] = info
    return info
}

internal fun richWordsOf(text: String): Set<String> {
    val base = wordsOf(text)
    if (base.isEmpty()) return base
    return HealthTopicSynonyms.expand(DictionaryLexicon.expand(ArabicLexicon.expand(base)))
}

internal fun containsAnyWord(qNorm: String, terms: List<String>): Boolean =
    terms.any { containsWord(qNorm, it) }

/** Full-content hash of every searchable field, so any edit (even same-length) invalidates search caches/indexes. */
internal fun herbContentHash(h: Herb): Int {
    var a = 17
    for (s in arrayOf(h.id, h.name, h.scientificName, h.benefits, h.warnings, h.harms, h.usage, h.notes)) a = 31 * a + s.hashCode()
    return a
}
