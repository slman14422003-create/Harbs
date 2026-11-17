package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Herb
import kotlin.math.ln
import kotlin.math.sqrt

internal class CorpusIndex(fieldTexts: List<String>) {
    private val idf: Map<String, Double>
    private val formIdf: Map<String, Double>
    private val related: Map<String, List<String>>

    init {
        val points = mutableListOf<Set<String>>()
        fieldTexts.forEach { field ->
            splitPoints(field).forEach { p ->
                val w = pointInfo(p).words
                if (w.isNotEmpty()) points += w
            }
        }
        val docCount = points.size.coerceAtLeast(1)
        val df = mutableMapOf<String, Int>()
        points.forEach { pts -> pts.forEach { w -> df[w] = (df[w] ?: 0) + 1 } }
        idf = df.mapValues { (_, d) -> ln(docCount.toDouble() / d.toDouble() + 1.0) }

        val fi = HashMap<String, Double>(idf.size * 3)
        for ((w, v) in idf) {
            for (f in ArabicLexicon.formsOf(w)) {
                val cur = fi[f]
                if (cur == null || v > cur) fi[f] = v
            }
        }
        formIdf = fi

        val coOccur = mutableMapOf<Pair<String, String>, Int>()
        points.forEach { pts ->
            val list = pts.toList()
            for (i in list.indices) for (j in i + 1 until list.size) {
                val a = list[i]; val b = list[j]
                val key = if (a < b) a to b else b to a
                coOccur[key] = (coOccur[key] ?: 0) + 1
            }
        }
        val relatedMap = mutableMapOf<String, MutableList<Pair<String, Double>>>()
        coOccur.forEach { (pair, count) ->
            if (count < 2) return@forEach
            val (a, b) = pair
            val score = count.toDouble() / sqrt((df[a] ?: 1).toDouble() * (df[b] ?: 1).toDouble())
            if (score >= 0.5) {
                relatedMap.getOrPut(a) { mutableListOf() } += b to score
                relatedMap.getOrPut(b) { mutableListOf() } += a to score
            }
        }
        related = relatedMap.mapValues { (_, l) -> l.sortedByDescending { it.second }.take(3).map { it.first } }
    }

    fun weightOf(word: String): Double = idf[word] ?: 1.0

    fun isKnown(word: String): Boolean = idf.containsKey(word) || formIdf.containsKey(word)

    fun expand(words: Set<String>): Set<String> =
        if (words.isEmpty()) words else words + words.flatMap { related[it].orEmpty() }
}

internal fun categoryOf(herb: Herb): String = herb.categoryId?.let { HerbCategoryLookup.categoryNames[it] } ?: ""

internal const val corpusIndexCacheCapacity = 2

internal val corpusIndexCache = object : LinkedHashMap<Pair<List<Herb>, List<Blend>>, CorpusIndex>(
    corpusIndexCacheCapacity, 0.75f, true
) {
    override fun removeEldestEntry(eldest: Map.Entry<Pair<List<Herb>, List<Blend>>, CorpusIndex>): Boolean =
        size > corpusIndexCacheCapacity
}

@Synchronized
internal fun corpusIndexFor(herbs: List<Herb>, blends: List<Blend> = emptyList()): CorpusIndex {
    val key = herbs to blends
    corpusIndexCache.entries.forEach { (k, v) ->
        if (k.first === herbs && k.second === blends) return v
    }

    val herbTexts = herbs.flatMap { listOf(it.name, it.benefits, it.usage, it.warnings, it.harms, it.notes, categoryOf(it)) }
    val blendTexts = blends.flatMap { listOf(it.name, it.benefits, it.usage, it.warnings, it.notes) }
    val built = CorpusIndex(herbTexts + blendTexts)
    corpusIndexCache[key] = built
    return built
}

internal fun weightedSimilarity(index: CorpusIndex, a: Set<String>, b: Set<String>): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val union = a union b
    val unionWeight = union.sumOf { index.weightOf(it) }
    if (unionWeight == 0.0) return 0.0
    val interWeight = (a intersect b).sumOf { index.weightOf(it) }
    return interWeight / unionWeight
}

internal fun queryCoverage(index: CorpusIndex, queryWords: Set<String>, pointWords: Set<String>): Double {
    if (queryWords.isEmpty() || pointWords.isEmpty()) return 0.0
    val queryWeight = queryWords.sumOf { index.weightOf(it) }
    if (queryWeight == 0.0) return 0.0
    val matchedWeight = (queryWords intersect pointWords).sumOf { index.weightOf(it) }
    return matchedWeight / queryWeight
}

internal fun rawContainmentRatio(queryWords: Set<String>, pointNormalized: String): Double {
    if (queryWords.isEmpty()) return 0.0
    val matched = queryWords.count { it.length > 1 && pointNormalized.contains(it) }
    return matched.toDouble() / queryWords.size
}

internal fun matchScore(index: CorpusIndex, queryWords: Set<String>, point: String): Double {
    if (queryWords.isEmpty()) return 0.0
    val info = pointInfo(point)
    val expandedQuery = HashSet<String>(queryWords.size * 3)
    expandedQuery.addAll(queryWords)
    for (w in queryWords) expandedQuery.addAll(ArabicLexicon.formsOf(w))
    val knownQuery = expandedQuery.filter { index.isKnown(it) }.toSet().ifEmpty { expandedQuery }
    return maxOf(
        weightedSimilarity(index, knownQuery, info.expanded),
        queryCoverage(index, knownQuery, info.expanded),
        rawContainmentRatio(queryWords, info.norm)
    )
}

internal fun <T> dedupeByText(items: List<T>, textOf: (T) -> String): List<T> {
    val seen = ArrayList<Set<String>>()
    val out = ArrayList<T>()
    for (item in items) {
        val w = pointInfo(textOf(item)).words
        if (w.isNotEmpty() && seen.any { jaccard(it, w) >= 0.8 }) continue
        seen.add(w)
        out.add(item)
    }
    return out
}

internal fun analyzeQuestion(question: String, index: CorpusIndex): Set<String> {
    val base = wordsOf(question)
    if (base.isEmpty()) return base
    val expandedByCorpus = index.expand(base)
    val expandedByStems = ArabicLexicon.expand(expandedByCorpus)
    val expandedByDictionary = DictionaryLexicon.expand(expandedByStems)
    return HealthTopicSynonyms.expand(expandedByDictionary)
}
