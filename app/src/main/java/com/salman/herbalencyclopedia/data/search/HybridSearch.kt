package com.salman.herbalencyclopedia.data.search

import com.salman.herbalencyclopedia.data.ai.ArabicLexicon
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.SafetyCompanion
import com.salman.herbalencyclopedia.data.ai.SemanticIndex
import com.salman.herbalencyclopedia.data.model.Herb

data class GroundedPoint(
    val herbId: String,
    val herbName: String,
    val field: String,
    val text: String,
    val score: Double
)

data class SourceRef(val herbId: String, val herbName: String, val field: String)

data class Grounding(val points: List<GroundedPoint>, val bestScore: Double) {
    val isEmpty: Boolean get() = points.isEmpty()

    fun sources(): List<SourceRef> =
        points.map { SourceRef(it.herbId, it.herbName, it.field) }.distinct()

    companion object {
        val EMPTY = Grounding(emptyList(), 0.0)
    }
}

object HybridSearch {

    private const val SEMANTIC_LIMIT = 40
    private const val NAME_STRONG = 0.70
    private const val POINTS_PER_NAMED_HERB = 4
    private const val EMBED_CANDIDATES = 12
    // Cosine against long encyclopedia sentences is naturally small for short queries ("عشبة لزيادة الحليب"),
    // so the cut is relative to the best semantic hit with a small absolute minimum.
    private const val SEMANTIC_FLOOR = 0.10
    private const val SEMANTIC_RELATIVE = 0.50
    private const val RELATIVE_CUTOFF = 0.40

    private class EngineInfo(val norm: Double, val isName: Boolean, val kind: MatchField?)

    private class Candidate(
        val herb: Herb,
        val field: String,
        val text: String,
        var semantic: Double
    )

    private val cacheLock = Any()
    private var cacheDataKey: Long = Long.MIN_VALUE
    private val cache = object : LinkedHashMap<String, Grounding>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Grounding>?): Boolean =
            size > SearchTuning.cacheSize
    }

    fun clearCache() {
        synchronized(cacheLock) { cache.clear() }
    }

    fun cacheSizeNow(): Int = synchronized(cacheLock) { cache.size }

    private fun dataKey(herbs: List<Herb>): Long {
        var k = herbs.size.toLong()
        for (h in herbs) {
            k = k * 1_000_003L + com.salman.herbalencyclopedia.data.ai.herbContentHash(h)
        }
        return k
    }

    fun cacheKeyFor(question: String): String =
        HerbAssistant.dialectNormalize(question).split(' ').filter { it.isNotBlank() }
            .joinToString(" ") { ArabicLexicon.stripAl(it) }

    suspend fun rank(
        rawQuestion: String,
        herbs: List<Herb>,
        restrictTo: List<Herb>? = null,
        limit: Int = SearchTuning.maxPoints
    ): Grounding {
        val pool = restrictTo?.takeIf { it.isNotEmpty() } ?: herbs
        if (pool.isEmpty() || rawQuestion.isBlank() || limit <= 0) return Grounding.EMPTY
        val question = ArabicLexicon.clampQuery(rawQuestion)
        val normalized = cacheKeyFor(question)
        if (normalized.isBlank()) return Grounding.EMPTY
        val dk = dataKey(herbs)
        val poolKey = if (restrictTo == null || pool === herbs) "*" else pool.joinToString(",") { it.id }
        val key = normalized + "|" + poolKey + "|" + limit + "|" + SearchTuning.signature()
        synchronized(cacheLock) {
            if (cacheDataKey != dk) {
                cache.clear()
                cacheDataKey = dk
            }
            cache[key]?.let { return it }
        }
        val result = compute(question, pool, limit)
        synchronized(cacheLock) {
            if (cacheDataKey == dk) cache[key] = result
        }
        return result
    }

    private suspend fun compute(question: String, pool: List<Herb>, limit: Int): Grounding {
        var engineHits = SearchEngine.searchHerbs(question, pool)
        if (engineHits.isEmpty()) {
            val alt = HerbAssistant.dialectNormalize(question)
            if (alt.isNotBlank() && alt != question) engineHits = SearchEngine.searchHerbs(alt, pool)
        }
        val engineByHerb = HashMap<String, EngineInfo>()
        for (hit in engineHits.take(40)) {
            val id = hit.item.id
            val info = EngineInfo(hit.score / 100.0, hit.field == null, hit.field)
            val old = engineByHerb[id]
            if (old == null || engineScore(info) > engineScore(old)) engineByHerb[id] = info
        }

        val intentFields = HerbAssistant.intentFields(question)
        val candidates = LinkedHashMap<String, Candidate>()

        val semantic = SemanticIndex.rank(question, pool, SEMANTIC_LIMIT)
        val semanticFloor = maxOf(SEMANTIC_FLOOR, (semantic.firstOrNull()?.score ?: 0.0) * SEMANTIC_RELATIVE)
        for (hit in semantic) {
            if (hit.score < semanticFloor) continue
            val k = hit.herb.id + "\u0001" + hit.field + "\u0001" + hit.text
            val existing = candidates[k]
            if (existing == null) candidates[k] = Candidate(hit.herb, hit.field, hit.text, hit.score)
            else if (hit.score > existing.semantic) existing.semantic = hit.score
        }

        val targetFields = if (intentFields.isNotEmpty()) intentFields else setOf("الفوائد")
        for (herb in pool) {
            val info = engineByHerb[herb.id] ?: continue
            if (!info.isName || info.norm < NAME_STRONG) continue
            var added = 0
            for ((field, text) in HerbAssistant.searchPoints(herb)) {
                if (field !in targetFields) continue
                if (added >= POINTS_PER_NAMED_HERB) break
                val k = herb.id + "\u0001" + field + "\u0001" + text
                if (!candidates.containsKey(k)) candidates[k] = Candidate(herb, field, text, 0.0)
                added++
            }
        }

        if (candidates.isEmpty()) return Grounding.EMPTY

        val scored = ArrayList<GroundedPoint>(candidates.size)
        for (c in candidates.values) {
            val eng = engineByHerb[c.herb.id]?.let { engineScore(it) } ?: 0.0
            val fieldW = SearchTuning.weightForField(c.field)
            val fieldFactor = 0.5 + 0.5 * fieldW
            val intentMult = when {
                intentFields.isEmpty() -> 1.0
                c.field in intentFields -> SearchTuning.intentBoost
                else -> SearchTuning.offIntentFactor
            }
            val base = SearchTuning.engineMix * eng + SearchTuning.semanticMix * c.semantic * fieldFactor
            scored += GroundedPoint(c.herb.id, c.herb.name, c.field, c.text, base * intentMult)
        }
        var ordered = scored.sortedByDescending { it.score }

        val embedder = TextEmbedders.active
        if (embedder != null && embedder.isReady) {
            ordered = rerankWithEmbedder(embedder, question, ordered)
        }

        val top = ordered.firstOrNull()?.score ?: 0.0
        val floor = maxOf(SearchTuning.minPointScore, top * RELATIVE_CUTOFF)
        // تنويع النتائج: سقف نقاط لكل عشبة حتى لا تحتكر عشبة واحدة كل المواضع (يظهر عدد أكبر من الأعشاب).
        val hasNamedHerb = engineByHerb.values.any { it.isName && it.norm >= NAME_STRONG }
        val perHerbCap = if (hasNamedHerb) POINTS_PER_NAMED_HERB else 2
        val perHerb = HashMap<String, Int>()
        val kept = ArrayList<GroundedPoint>()
        for (p in ordered) {
            if (p.score < floor) continue
            val used = perHerb[p.herbId] ?: 0
            if (used >= perHerbCap) continue
            perHerb[p.herbId] = used + 1
            kept += p
            if (kept.size >= limit) break
        }
        if (kept.isEmpty()) return Grounding(emptyList(), ordered.firstOrNull()?.score ?: 0.0)
        val guarded = withRecordedCautions(question, kept, pool, limit)
        return Grounding(guarded, guarded.first().score)
    }

    /**
     * Safety beats relevance: for pregnancy / children / medication / chronic-condition questions every herb that
     * made it into the grounding also carries its most relevant recorded warning, placed before that herb's
     * other points. Warnings are never trimmed to satisfy [limit]; low-ranked non-safety points are trimmed instead.
     */
    private fun withRecordedCautions(
        question: String,
        kept: List<GroundedPoint>,
        pool: List<Herb>,
        limit: Int
    ): List<GroundedPoint> {
        if (!SafetyCompanion.isSensitive(question)) return kept
        val byId = HashMap<String, Herb>(pool.size * 2)
        for (h in pool) byId[h.id] = h
        val out = ArrayList<GroundedPoint>(kept)
        val herbOrder = LinkedHashSet<String>()
        for (p in kept) herbOrder += p.herbId
        val safetyFields = setOf(SafetyCompanion.FIELD_WARNINGS, SafetyCompanion.FIELD_HARMS)
        for (id in herbOrder.take(3)) {
            if (out.any { it.herbId == id && it.field in safetyFields }) continue
            val herb = byId[id] ?: continue
            val caution = SafetyCompanion.relevantCautions(herb, question, 1).firstOrNull() ?: continue
            val firstIdx = out.indexOfFirst { it.herbId == id }
            val ref = out[firstIdx]
            out.add(firstIdx, GroundedPoint(id, herb.name, caution.field, caution.text, ref.score))
        }
        var i = out.size - 1
        while (out.size > limit && i >= 0) {
            if (out[i].field !in safetyFields) out.removeAt(i)
            i--
        }
        return out
    }

    private fun engineScore(info: EngineInfo): Double =
        SearchTuning.weightForKind(if (info.isName) null else info.kind) * info.norm

    private fun rerankWithEmbedder(
        embedder: TextEmbedder,
        question: String,
        ordered: List<GroundedPoint>
    ): List<GroundedPoint> {
        return try {
            val head = ordered.take(EMBED_CANDIDATES)
            val tail = ordered.drop(EMBED_CANDIDATES)
            val q = embedder.embed(listOf(question), true)?.firstOrNull() ?: return ordered
            val docs = embedder.embed(head.map { it.text }, false) ?: return ordered
            if (docs.size != head.size) return ordered
            val boosted = head.mapIndexed { i, p ->
                val cos = TextEmbedders.cosine(q, docs[i]).coerceAtLeast(0.0)
                p.copy(score = p.score + SearchTuning.embeddingMix * cos)
            }
            boosted.sortedByDescending { it.score } + tail
        } catch (e: Exception) {
            ordered
        }
    }
}
