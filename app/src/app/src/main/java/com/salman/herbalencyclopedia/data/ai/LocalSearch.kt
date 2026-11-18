package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Herb

internal data class HerbMatch(val text: String, val field: String, val score: Double)

internal fun buildSuggestionAnswer(question: String, herbs: List<Herb>): Pair<String, Boolean> {
    val index = corpusIndexFor(herbs)
    val qNorm = normalize(question)
    val qWords = analyzeQuestion(question, index) - suggestionFillerWords
    if (qWords.isEmpty()) {
        return "خبرني أكثر عن الهدف أو العرض اللي حابب عشبة تساعدك فيه (مثل: النوم، الهضم، المناعة، التوتر...) وسأبحث لك ضمن الموسوعة 🌿" to false
    }

    val topicLabel = HealthTopicSynonyms.labelMentionedIn(qNorm)

    val fieldWeight = mapOf(
        "الفوائد" to 1.15, "الاستخدام" to 0.9, "ملاحظات" to 0.85,
        "التحذيرات" to 0.4, "الأضرار" to 0.4,

        "الاسم" to 0.5
    )

    val excludedByNegation = herbs.filter { isNegatedMention(qNorm, it.name) }.toSet()
    val candidateHerbs = if (excludedByNegation.isEmpty()) herbs else herbs.filterNot { it in excludedByNegation }

    val bestPerHerb = mutableMapOf<Herb, HerbMatch>()
    candidateHerbs.forEach { herb ->
        searchableFields.forEach { (label, getter) ->
            val weight = fieldWeight[label] ?: 1.0
            splitPoints(getter(herb)).forEach { point ->
                val sim = matchScore(index, qWords, point) * weight
                val current = bestPerHerb[herb]
                if (current == null || sim > current.score) {
                    bestPerHerb[herb] = HerbMatch(point, label, sim)
                }
            }
        }
    }

    var ranked = bestPerHerb.entries
        .filter { it.value.score > AiConfig.searchThreshold }
        .sortedByDescending { it.value.score }
        .take(3)

    var triedHarder = false
    if (ranked.isEmpty()) {
        val relaxedThreshold = (AiConfig.searchThreshold * 0.4).coerceAtLeast(0.02)
        ranked = bestPerHerb.entries
            .filter { it.value.score > relaxedThreshold }
            .sortedByDescending { it.value.score }
            .take(3)
        triedHarder = true
    }

    if (ranked.isEmpty()) {
        return "لم أجد في بيانات الموسوعة عشبة ترتبط مباشرة بما طلبته، رغم أنني وسّعت البحث أكثر من مرة. جرّب صياغة الهدف بكلمة مختلفة، أو اذكر عرضاً أو فائدة أكثر تحديداً." to false
    }

    val lowConfidence = ranked.first().value.score < AiConfig.searchThreshold * 2.2

    val suggestionSeed = ranked.joinToString("|") { it.key.id }.ifBlank { "seed" }
    val text = buildString {
        if (topicLabel != null) {
            append("فهمت من سؤالك أنك تبحث عن عشبة تساعد في \"$topicLabel\". ")
        }
        when {
            triedHarder && lowConfidence ->
                append(pick(listOf(
                    "وسّعت البحث أكثر من مرة، ومش متأكد تماماً من دقة الترشيح، بس هاي أقرب الأعشاب المتوفرة لهدفك:\n\n",
                    "لم ألقَ تطابقاً قوياً من أول مرة، فوسّعت البحث، وهذه أقرب الأعشاب الممكنة:\n\n"
                ), suggestionSeed))
            triedHarder ->
                append(pick(listOf(
                    "وسّعت البحث أكثر من مرة في بيانات الموسوعة، وهذه أقرب الأعشاب المتوفرة لهدفك:\n\n",
                    "بعد بحث أوسع في الموسوعة، هذه الأعشاب الأقرب لما تحتاجه:\n\n"
                ), suggestionSeed))
            lowConfidence ->
                append(pick(listOf(
                    "مش متأكد تماماً من دقة الترشيح، بس هاي أقرب الأعشاب المتوفرة لهدفك بحسب بيانات الموسوعة:\n\n",
                    "الترابط هون تقريبي، بس هاي أقرب اقتراح ممكن من الموسوعة:\n\n"
                ), suggestionSeed))
            else ->
                append(pick(listOf(
                    "بحثت وحلّلت بيانات الموسوعة، وهذه أنسب الأعشاب المتوفرة لهدفك:\n\n",
                    "بحسب بيانات الموسوعة، هذه أفضل الأعشاب المتاحة لهدفك:\n\n"
                ), suggestionSeed))
        }
        ranked.forEachIndexed { i, entry ->
            val herb = entry.key
            val match = entry.value
            append("${i + 1}. 🔸 ${herb.name}\n")
            append("   • ${formatPoint(match.field, match.text)}\n")
        }
        append("\n📌 باختصار: ")
        append(
            if (ranked.size == 1) "عشبة ${ranked.first().key.name} هي الأنسب من بيانات الموسوعة"
            else "الأعشاب ${ranked.joinToString("، ") { it.key.name }} كلها تساعد بحسب بيانات الموسوعة"
        )
        append(if (topicLabel != null) " في $topicLabel.\n\n" else " لهدفك.\n\n")
        if (excludedByNegation.isNotEmpty()) {
            append("(استبعدت ${herbNames(excludedByNegation)} بناءً على طلبك.)\n\n")
        }
        append("هذه النتائج مبنية فقط على نصوص الموسوعة، وليست بديلاً عن استشارة طبيب أو صيدلاني، خصوصاً مع وجود حمل أو أدوية أو حالة صحية مزمنة.")
    }
    return text to true
}

internal data class HerbHit(val herb: Herb, val field: String, val text: String, val score: Double)

internal val searchableFields = listOf<Pair<String, (Herb) -> String>>(
    "الاسم" to { it.name },
    "الفوائد" to { it.benefits },
    "الاستخدام" to { it.usage },
    "التحذيرات" to { it.warnings },
    "الأضرار" to { it.harms },
    "ملاحظات" to { it.notes },

    "الفئة" to { categoryOf(it) }
)

internal data class BlendHit(val blend: Blend, val field: String, val text: String, val score: Double)

internal val blendSearchableFields = listOf<Pair<String, (Blend) -> String>>(
    "الاسم" to { it.name },
    "الفوائد" to { it.benefits },
    "الاستخدام" to { it.usage },
    "التحذيرات" to { it.warnings },
    "ملاحظات" to { it.notes }
)

internal fun gatherBlendCandidates(
    qWords: Set<String>,
    blends: List<Blend>,
    index: CorpusIndex,
    threshold: Double = AiConfig.searchThreshold
): List<BlendHit> {
    val hits = mutableListOf<BlendHit>()
    blends.forEach { blend ->
        blendSearchableFields.forEach { (label, getter) ->
            splitPoints(getter(blend)).forEach { point ->
                val sim = matchScore(index, qWords, point)
                if (sim > threshold) hits += BlendHit(blend, label, point, sim)
            }
        }
    }
    return hits
}

internal fun organizeBlendHits(hits: List<BlendHit>): Map<Blend, List<BlendHit>> =
    hits.groupBy { it.blend }
        .entries
        .sortedByDescending { (_, blendHits) -> blendHits.maxOf { it.score } }
        .take(2)
        .associate { (blend, blendHits) ->
            blend to dedupeByText(blendHits.sortedByDescending { it.score }) { it.text }.take(3)
        }

internal fun coreWordsOf(qWords: Set<String>, index: CorpusIndex, take: Int): Set<String> =
    qWords.sortedByDescending { index.weightOf(it) }.take(take).toSet()

internal const val SEMANTIC_MIN = 0.30

internal const val SEMANTIC_SCALE = 0.8

internal fun buildGeneralSearchAnswer(question: String, herbs: List<Herb>, blends: List<Blend> = emptyList()): Pair<String, Boolean> {
    val index = corpusIndexFor(herbs, blends)
    val qWords = analyzeQuestion(question, index)
    if (qWords.isEmpty()) return fallbackHelp(herbs, question) to false

    var hits = gatherCandidates(qWords, herbs, index, AiConfig.searchThreshold)
    var blendHits = gatherBlendCandidates(qWords, blends, index, AiConfig.searchThreshold)
    var triedHarder = false

    if (hits.isEmpty() && blendHits.isEmpty()) {
        val relaxedThreshold = (AiConfig.searchThreshold * 0.4).coerceAtLeast(0.02)
        hits = gatherCandidates(qWords, herbs, index, relaxedThreshold)
        blendHits = gatherBlendCandidates(qWords, blends, index, relaxedThreshold)
        triedHarder = true
    }

    if (hits.isEmpty() && blendHits.isEmpty()) {
        val coreWords = coreWordsOf(qWords, index, take = 2)
        if (coreWords.isNotEmpty() && coreWords != qWords) {
            hits = gatherCandidates(coreWords, herbs, index, threshold = 0.02)
            blendHits = gatherBlendCandidates(coreWords, blends, index, threshold = 0.02)
        }
        triedHarder = true
    }

    if (herbs.size > 3) {
        val hadLexical = hits.isNotEmpty()
        val extra = SemanticIndex.rank(question, herbs, limit = 12)
            .filter { it.score >= SEMANTIC_MIN }
            .map { HerbHit(it.herb, it.field, it.text, it.score * SEMANTIC_SCALE) }
        if (extra.isNotEmpty()) {
            val seen = hits.map { it.herb.id to it.text }.toHashSet()
            hits = hits + extra.filter { (it.herb.id to it.text) !in seen }
            if (!hadLexical) triedHarder = true
        }
    }

    if (hits.isEmpty() && blendHits.isEmpty()) return fallbackHelp(herbs, question) to false

    val organized = organizeHits(hits)
    val organizedBlends = organizeBlendHits(blendHits)

    val topScore = maxOf(
        hits.maxOfOrNull { it.score } ?: 0.0,
        blendHits.maxOfOrNull { it.score } ?: 0.0
    )
    val lowConfidence = topScore < AiConfig.searchThreshold * 2.2

    if (lowConfidence && herbs.size > 3 && organizedBlends.isEmpty()) {
        val core = coreWordsOf(qWords, index, take = 3)
        if (core.isNotEmpty()) {
            val shown = organized.values.flatten().joinToString(" ") { it.text } + " " +
                organized.keys.joinToString(" ") { it.name }
            val shownWords = richWordsOf(shown)
            if (core.none { it in shownWords }) return clarifyAnswer(organized.keys.toList()) to false
        }
    }

    return composeAnswer(organized, organizedBlends, triedHarder, lowConfidence) to true
}

internal fun gatherCandidates(
    qWords: Set<String>,
    herbs: List<Herb>,
    index: CorpusIndex,
    threshold: Double = AiConfig.searchThreshold
): List<HerbHit> {
    val hits = mutableListOf<HerbHit>()
    herbs.forEach { herb ->
        searchableFields.forEach { (label, getter) ->
            splitPoints(getter(herb)).forEach { point ->
                val sim = matchScore(index, qWords, point)
                if (sim > threshold) hits += HerbHit(herb, label, point, sim)
            }
        }
    }
    return hits
}

internal fun organizeHits(hits: List<HerbHit>): Map<Herb, List<HerbHit>> =
    hits.groupBy { it.herb }
        .entries
        .sortedByDescending { (_, herbHits) -> herbHits.maxOf { it.score } }
        .take(3)
        .associate { (herb, herbHits) ->
            herb to dedupeByText(herbHits.sortedByDescending { it.score }) { it.text }.take(3)
        }

internal fun formatPoint(field: String, text: String): String = "$field: $text"

internal val normalOpenings = listOf(
    "بحثت وحلّلت بيانات الموسوعة، وهذه أقرب النتائج لسؤالك:\n\n",
    "هاي أهم ما لقيته في الموسوعة يخص سؤالك:\n\n",
    "بحسب بيانات الموسوعة، هذه أقرب إجابة لسؤالك:\n\n"
)

internal val triedHarderOpenings = listOf(
    "بحثت في كل زوايا الموسوعة ووسّعت البحث أكثر من مرة قبل أن أصل لهذا:\n\n",
    "ما لقيت جواباً مباشراً من أول محاولة، فوسّعت البحث أكثر، ووصلت لهذا:\n\n"
)

internal val lowConfidenceOpenings = listOf(
    "مش متأكد تماماً من دقة هذا الجواب، بس هاي أقرب نتيجة لقيتها ضمن بيانات الموسوعة:\n\n",
    "الترابط هون مش قوي جداً، بس هاي أقرب ما وجدته في الموسوعة لسؤالك:\n\n"
)

internal val triedHarderLowConfidenceOpenings = listOf(
    "بحثت في كل زوايا الموسوعة ووسّعت البحث أكثر من مرة، ومش متأكد تماماً من دقة هذا الجواب، بس هاي أقرب النتائج لسؤالك:\n\n",
    "وسّعت البحث كثيراً ولم أجد تطابقاً واضحاً، لكن هذه أقرب نتيجة ممكنة من الموسوعة:\n\n"
)

internal val closingInvitations = listOf(
    "🌱 إذا حاب تفاصيل أكثر عن أي نقطة فيها، اسألني مباشرة.",
    "🌿 قل لي إذا تحتاج توضيحاً أكثر عن أي جزء من هذا."
)

internal fun <T> pick(pool: List<T>, seed: String): T {
    val idx = Math.floorMod(seed.hashCode(), pool.size)
    return pool[idx]
}

internal fun composeAnswer(
    organized: Map<Herb, List<HerbHit>>,
    organizedBlends: Map<Blend, List<BlendHit>> = emptyMap(),
    triedHarder: Boolean = false,
    lowConfidence: Boolean = false
): String = buildString {
    val seed = (organized.keys.joinToString("|") { it.id } + "#" + organizedBlends.keys.joinToString("|") { it.id })
        .ifBlank { "seed" }
    when {
        triedHarder && lowConfidence -> append(pick(triedHarderLowConfidenceOpenings, seed))
        triedHarder -> append(pick(triedHarderOpenings, seed))
        lowConfidence -> append(pick(lowConfidenceOpenings, seed))
        else -> append(pick(normalOpenings, seed))
    }
    organized.forEach { (herb, herbHits) ->
        append("🔸 ${herb.name}:\n")
        herbHits.forEach { append("• ${formatPoint(it.field, it.text)}\n") }
        append("\n")
    }
    organizedBlends.forEach { (blend, blendHits) ->
        append("🧪 خلطة ${blend.name}:\n")
        blendHits.forEach { append("• ${formatPoint(it.field, it.text)}\n") }
        append("\n")
    }
    append(pick(closingInvitations, seed))
}.trimEnd()
