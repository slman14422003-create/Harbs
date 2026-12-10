package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Herb
import java.security.MessageDigest

object HerbAssistant {

    private val generalSuggestionPool = listOf(
        "ما هي الأعشاب الآمنة أثناء الحمل؟",
        "اقترح عشبة لتحسين النوم",
        "ما الأعشاب المفيدة لتقوية المناعة؟",
        "ما الأعشاب التي تساعد على الهضم؟",
        "أعطني عشبة تخفّف التوتر والقلق",
        "ما الأعشاب المفيدة لآلام المفاصل؟"
    )

    fun quickSuggestions(selectedHerbs: List<Herb>, allHerbs: List<Herb> = emptyList()): List<String> = when {
        selectedHerbs.size >= 2 -> listOf(
            "ما أبرز الفروقات بينها؟",
            "أيهما أكثر أماناً؟",
            "هل يمكن الجمع بينهما؟",
            "ما طريقة استخدام كل منها؟"
        )
        selectedHerbs.size == 1 -> listOf(
            "ما فوائدها؟",
            "ما طريقة استخدامها؟",
            "هل لها تحذيرات؟"
        )
        else -> buildList {
            val sample = allHerbs.filter { it.name.isNotBlank() }.shuffled().take(2)
            if (sample.isNotEmpty()) add("ما فوائد ${sample[0].name}؟")
            if (sample.size >= 2) add("قارن بين ${sample[0].name} و ${sample[1].name}")
            addAll(generalSuggestionPool.shuffled().take(2))
        }
    }

    data class AssistantReply(val text: String, val learnable: Boolean)

    fun needsThinking(question: String): Boolean {
        val qNorm = normalize(question)
        if (qNorm.isBlank()) return false

        if (matchTrainedExample(question) != null) return false
        if (ConversationalSeed.match(question) != null) return false
        if (isPureGreeting(qNorm)) return false
        if (isShortExactPhraseMatch(qNorm, thanksPhrases, maxWords = 6)) return false
        return true
    }

    private val followUpCues = listOf(
        "طيب", "وشو", "وهل", "بس", "كمان", "وماذا", "وايش", "ومتى", "وكم", "ليش", "وين"
    )

    fun isFollowUpQuestion(question: String): Boolean {
        val qNorm = normalize(question)
        if (qNorm.isBlank()) return false
        if (isSuggestionIntent(qNorm)) return false
        val wordCount = tokensOf(qNorm).size
        if (wordCount > 12) return false
        if (rankedIntents(qNorm).isNotEmpty()) return true
        return wordCount <= 8 && followUpCues.any { qNorm.startsWith(normalize(it)) }
    }

    fun answer(question: String, herbs: List<Herb>, allowCompare: Boolean = true, blends: List<Blend> = emptyList()): String =
        answerDetailed(question, herbs, allowCompare, blends).text

    fun answerDetailed(rawQuestion: String, herbs: List<Herb>, allowCompare: Boolean = true, blends: List<Blend> = emptyList()): AssistantReply {
        val question = ArabicLexicon.clampQuery(rawQuestion)
        val qNormSafety = normalize(question)
        crisisReply(qNormSafety)?.let { return AssistantReply(it, false) }
        val reply = answerDetailedCore(question, herbs, allowCompare, blends)
        val notice = redFlagNotice(qNormSafety)
        return if (notice != null) AssistantReply("$notice\n\n${reply.text}", false) else reply
    }

    private fun answerDetailedCore(question: String, herbs: List<Herb>, allowCompare: Boolean = true, blends: List<Blend> = emptyList()): AssistantReply {
        val qNorm = normalize(question)
        if (qNorm.isBlank()) {
            return AssistantReply("تفضّل، اسأل سيمو عن أي عشبة: فوائدها، طريقة استخدامها، أو تحذيراتها.", false)
        }

        val autoAllowed = herbs.size > 3 && resolveHerbs(question, herbs).herbs.isEmpty()
        matchTrainedExample(question, autoAllowed)?.let { return AssistantReply(it, false) }

        ConversationalSeed.match(question)?.let { return AssistantReply(it, false) }

        if (herbs.isEmpty() && blends.isEmpty()) {
            return AssistantReply("لم أجد في الموسوعة معلومات كافية للإجابة على هذا السؤال بعد 🌿", false)
        }

        val many = herbs.size > 3
        val specific = herbs.isNotEmpty() && !many

        aliasEquivalenceAnswer(question, herbs)?.let { return AssistantReply(it, false) }

        if (isPureGreeting(qNorm)) {
            return AssistantReply(
                "أهلاً 👋 أنا سيمو، مساعدك الذكي في عالم الأعشاب. اسألني عن أي عشبة تريدها: فوائدها، طريقة استخدامها، تحذيراتها، أو اطلب مني مقارنة بين أكثر من عشبة، وسأجيبك فوراً من بيانات الموسوعة.",
                false
            )
        }
        if (isShortExactPhraseMatch(qNorm, thanksPhrases, maxWords = 6)) {
            return AssistantReply("عفواً 🌿 أنا سيمو، دائماً هنا لأي سؤال آخر عن الأعشاب.", false)
        }

        val qNormForIntent = qNormWithoutHerbNames(qNorm, herbs)

        val ranked = rankedIntents(qNormForIntent)

        for (intent in ranked) {
            when (intent) {
                "combine" -> if (allowCompare && specific && herbs.size >= 2) {
                    return AssistantReply(withContextHint(buildCombineAnswer(herbs), question, herbs), false)
                }
                "plan" -> if (specific) {
                    return AssistantReply(withContextHint(SafetyCompanion.appendTo(buildPlanAnswer(herbs), herbs, question), question, herbs), false)
                }
            }
        }

        if (allowCompare && herbs.size == 1 && "compare" in ranked && containsAnyWord(qNormForIntent, strictCompareWords)) {
            val note = "وجدتُ في الموسوعة عشبة واحدة فقط مما ذكرته، وهي ${herbs[0].name}، لذا لا أستطيع المقارنة. هذه معلوماتها:\n\n"
            return AssistantReply(withContextHint(note + buildBenefitsAnswer(herbs, qNorm), question, herbs), false)
        }

        fun guarded(text: String, safetyAlreadyShown: Boolean): String =
            if (specific && !safetyAlreadyShown) SafetyCompanion.appendTo(text, herbs, question) else text

        val combinable = ranked.filter { it == "safety" || it == "usage" || it == "compare" || it == "benefits" }
            .filter { intent ->
                when (intent) {
                    "compare" -> allowCompare && specific && herbs.size >= 2
                    else -> specific
                }
            }
        if (combinable.size >= 2) {
            val text = if ("compare" in combinable) buildOverview(herbs, comparisonFocus(combinable))
            else buildCombinedAnswer(combinable.take(3), herbs, qNorm)
            val safetyShown = if ("compare" in combinable) "safety" in combinable else "safety" in combinable.take(3)
            return AssistantReply(withContextHint(guarded(text, safetyShown), question, herbs), false)
        }
        if (combinable.size == 1) {
            val text = when (combinable.first()) {
                "safety" -> buildSafetyAnswer(herbs, qNorm)
                "usage" -> buildUsageAnswer(herbs)
                "compare" -> buildOverview(herbs)
                else -> buildBenefitsAnswer(herbs, qNorm)
            }
            return AssistantReply(withContextHint(guarded(text, combinable.first() == "safety"), question, herbs), false)
        }

        if (many && isSuggestionIntent(qNorm)) {
            val (text, learnable) = buildSuggestionAnswer(question, herbs)
            return AssistantReply(withContextHint(text, question, herbs), learnable)
        }

        val (text, learnable) = buildGeneralSearchAnswer(question, herbs, blends)
        return AssistantReply(withContextHint(guarded(text, false), question, herbs), learnable)
    }

    private fun comparisonFocus(intents: List<String>): Set<String> {
        val out = LinkedHashSet<String>()
        for (intent in intents) {
            when (intent) {
                "safety" -> out += FOCUS_CAUTIONS
                "usage" -> out += FOCUS_USAGE
                "benefits" -> out += FOCUS_BENEFITS
            }
        }
        return out
    }

    fun isComparisonQuestion(question: String, herbs: List<Herb>): Boolean {
        if (herbs.isEmpty()) return false
        val qNorm = qNormWithoutHerbNames(normalize(question), herbs)
        val intents = rankedIntents(qNorm)
        if (herbs.size >= 2) return "compare" in intents || "combine" in intents
        return "compare" in intents && containsAnyWord(qNorm, strictCompareWords)
    }

    fun recordFeedback(question: String, reply: String, helpful: Boolean): List<TrainedExample> {
        val qWords = richWordsOf(question)
        if (qWords.isEmpty()) return AiConfig.autoLearnedExamples

        if (!helpful) {
            val remaining = AiConfig.autoLearnedExamples.filterNot {
                jaccard(qWords, richWordsOf(it.pattern)) >= AiConfig.trainedMatchThreshold
            }
            AiConfig.autoLearnedExamples = remaining
            return remaining
        }

        return AiConfig.autoLearnedExamples
    }

    fun learningKey(question: String): String {
        val words = richWordsOf(question).sorted().joinToString("|")
        val source = words.ifEmpty { normalize(question) }
        val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    /**
     * Mandatory safety gate for learned/cached answers. A learned answer may never be created from,
     * or served for, a question about pregnancy, breastfeeding, children, medication, chronic disease,
     * surgery, ages, emergencies or self-harm: those must go through the encyclopedia safety path.
     */
    fun isLearnedAnswerAllowed(question: String): Boolean {
        val qNorm = normalize(question)
        if (qNorm.isBlank()) return false
        if (crisisReply(qNorm) != null || redFlagNotice(qNorm) != null) return false
        return !requiresDoctorNotice(question)
    }

    /**
     * Cloud-aware merge. [SharedLearned.Unavailable] keeps local data untouched (temporary failure);
     * [SharedLearned.Available] is authoritative, so an empty list removes local entries.
     */
    fun mergeLearnedExamples(local: List<TrainedExample>, cloud: SharedLearned): List<TrainedExample> =
        when (cloud) {
            is SharedLearned.Unavailable -> local
            is SharedLearned.Available -> mergeAvailable(local, cloud.examples)
        }

    /** Legacy overload: an empty list is ambiguous here, so local data is kept. */
    fun mergeLearnedExamples(local: List<TrainedExample>, incoming: List<TrainedExample>): List<TrainedExample> {
        if (incoming.isEmpty()) return local
        return mergeAvailable(local, incoming)
    }

    private fun mergeAvailable(local: List<TrainedExample>, incoming: List<TrainedExample>): List<TrainedExample> {
        val verified = ArrayList<TrainedExample>()
        val verifiedWords = ArrayList<Set<String>>()
        for (candidate in incoming) {
            if (!isLearnedAnswerAllowed(candidate.pattern)) continue
            val cWords = richWordsOf(candidate.pattern)
            if (cWords.isEmpty()) continue
            val duplicate = verifiedWords.any { jaccard(it, cWords) >= AiConfig.trainedMatchThreshold }
            if (!duplicate) {
                verified += candidate
                verifiedWords += cWords
            }
        }
        val capped = verified.takeLast(MAX_AUTO_LEARNED_EXAMPLES)
        val same = capped.size == local.size &&
            capped.indices.all { capped[it].pattern == local[it].pattern && capped[it].response == local[it].response }
        return if (same) local else capped
    }

    class HerbResolution(val herbs: List<Herb>, val corrections: List<Pair<String, String>>)

    fun resolveHerbs(question: String, allHerbs: List<Herb>): HerbResolution {
        val empty = HerbResolution(emptyList(), emptyList())
        val qNorm = normalize(question)
        if (qNorm.isBlank() || allHerbs.isEmpty()) return empty
        val qTokens = tokensOf(qNorm)
        if (qTokens.isEmpty()) return empty
        val qSets = qTokens.map { tokenVariants(it) }
        val qFlat = HashSet<String>()
        for (s in qSets) qFlat.addAll(s)

        val alts = allHerbs.map { it to nameAlternatives(it) }
        val found = LinkedHashSet<Herb>()

        for ((herb, altList) in alts) {
            if (altList.any { containsSequence(it, qSets) }) found.add(herb)
        }
        val aliasGroups = ArabicLexicon.herbAliasGroups.filter { g -> g.any { m -> aliasMemberInQuestion(m, qSets, qFlat) } }
        if (aliasGroups.isNotEmpty()) {
            for (herb in allHerbs) {
                if (aliasGroups.any { g -> herbNameHasAlias(herb, g) }) found.add(herb)
            }
        }
        if (found.isNotEmpty()) return HerbResolution(found.toList(), emptyList())

        for ((herb, altList) in alts) {
            if (altList.any { alt -> alt.size >= 2 && alt.all { it in qFlat } }) found.add(herb)
        }
        if (found.isNotEmpty()) return HerbResolution(found.toList(), emptyList())

        val candidates = qTokens.map { ArabicLexicon.stripAl(it) }.filter { it.length >= 4 && it !in nonHerbWords }
        if (candidates.isEmpty()) return empty
        val corrections = ArrayList<Pair<String, String>>(2)
        for ((herb, altList) in alts) {
            for (alt in altList) {
                var allMatched = true
                var used: Pair<String, String>? = null
                for (nt in alt) {
                    if (nt in qFlat) continue
                    val hit = candidates.firstOrNull { qt -> fuzzyTokenMatch(qt, nt) }
                    if (hit == null) { allMatched = false; break }
                    used = hit to nt
                }
                if (allMatched && used != null) {
                    found.add(herb)
                    corrections.add(used.first to ArabicLexicon.arabicNameCore(herb.name))
                    break
                }
            }
        }
        return HerbResolution(found.toList(), corrections.distinct())
    }

    /**
     * Herbs the question is about. A herb the user explicitly excludes ("عشبة للنوم بدون بابونج") is not "about"
     * that herb: it is dropped so the question is answered as a general one that honours the exclusion.
     */
    fun relevantHerbs(question: String, allHerbs: List<Herb>): List<Herb> {
        val qNorm = normalize(ArabicLexicon.clampQuery(question))
        return resolveHerbs(question, allHerbs).herbs.filterNot { isNegatedMention(qNorm, it.name) }
    }

    fun searchPoints(herb: Herb): List<Pair<String, String>> =
        searchableFields.flatMap { (label, getter) -> splitPoints(getter(herb)).map { label to it } }

    fun searchWords(text: String): List<String> =
        tokensOf(normalize(text)).map { ArabicLexicon.stripAl(it) }.filter { it.length >= 2 }

    fun expandedWords(text: String): Set<String> = richWordsOf(text)

    fun dialectNormalize(text: String): String =
        tokensOf(normalize(text)).joinToString(" ") { DialectNormalizer.apply(it) }

    fun intentFields(question: String): Set<String> {
        val intents = rankedIntents(normalize(question))
        val out = LinkedHashSet<String>()
        for (intent in intents) {
            when (intent) {
                "safety" -> { out += "التحذيرات"; out += "الأضرار" }
                "usage" -> out += "الاستخدام"
                "benefits" -> out += "الفوائد"
            }
        }
        return out
    }

    fun requiresDoctorNotice(question: String): Boolean {
        val qNorm = normalize(question)
        if (qNorm.isBlank()) return false
        val forms = formsSetOf(qNorm)
        return pregnancyWordSet.any { it in forms } ||
            childWordSet.any { it in forms } ||
            medicationWordSet.any { it in forms } ||
            chronicWordSet.any { it in forms } ||
            surgeryWordSet.any { it in forms } ||
            ageNumberRe.containsMatchIn(qNorm)
    }

    fun verifyReply(question: String, reply: AssistantReply): AssistantReply {
        if (isSafetyCritical(question)) return reply
        if (!requiresDoctorNotice(question)) return reply
        val text = reply.text
        if (text.contains(SemoReplyPolicy.DOCTOR_NOTICE)) return reply
        return AssistantReply(SemoReplyPolicy.appendNotice(text), reply.learnable)
    }

    fun hasTrainedMatch(question: String): Boolean = matchTrainedExample(question) != null

    fun isSafetyCritical(question: String): Boolean = crisisReply(normalize(question)) != null

    fun localSearchStrength(question: String, herbs: List<Herb>, blends: List<Blend> = emptyList()): Double {
        if (herbs.isEmpty() && blends.isEmpty()) return 0.0
        val index = corpusIndexFor(herbs, blends)
        val qWords = analyzeQuestion(question, index)
        if (qWords.isEmpty()) return 0.0
        val hits = gatherCandidates(qWords, herbs, index, AiConfig.searchThreshold)
        val blendHits = gatherBlendCandidates(qWords, blends, index, AiConfig.searchThreshold)
        val lexical = maxOf(hits.maxOfOrNull { it.score } ?: 0.0, blendHits.maxOfOrNull { it.score } ?: 0.0)
        val semantic = if (herbs.size > 3)
            (SemanticIndex.rank(question, herbs, limit = 1).firstOrNull()?.score ?: 0.0).let { if (it >= SEMANTIC_MIN) it * SEMANTIC_SCALE else 0.0 }
        else 0.0
        return maxOf(lexical, semantic)
    }

    fun isLocalAnswerStrong(strength: Double): Boolean = strength >= AiConfig.searchThreshold * 2.2

    fun looksLikeHerbLookup(question: String): Boolean {
        val qNorm = normalize(question)
        if (qNorm.isBlank() || isSuggestionIntent(qNorm)) return false
        return rankedIntents(qNorm).isNotEmpty()
    }
}
