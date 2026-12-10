package com.salman.herbalencyclopedia.data.ai

internal fun matchTrainedExample(question: String, allowAuto: Boolean = true): String? {
    val qWords = richWordsOf(question)
    if (qWords.isEmpty()) return null

    var bestManual: String? = null
    var bestManualScore = 0.0
    exampleWords(AiConfig.trainedExamples).forEach { (example, words) ->
        val score = jaccard(qWords, words)
        if (score > bestManualScore) { bestManualScore = score; bestManual = example.response }
    }
    if (bestManualScore >= AiConfig.trainedMatchThreshold) return bestManual

    if (!allowAuto || !AiConfig.autoLearnEnabled || AiConfig.autoLearnedExamples.isEmpty()) return null
    // Mandatory safety layer: learned answers never answer medical / population-safety questions.
    if (!HerbAssistant.isLearnedAnswerAllowed(question)) return null
    var bestAuto: String? = null
    var bestAutoScore = 0.0
    exampleWords(AiConfig.autoLearnedExamples).forEach { (example, words) ->
        val score = jaccard(qWords, words)

        if (score > bestAutoScore && !hasUnmatchedContentWord(question, example.pattern)) {
            bestAutoScore = score; bestAuto = example.response
        }
    }
    val autoThreshold = (AiConfig.trainedMatchThreshold + 0.15).coerceAtMost(0.95)
    return if (bestAutoScore >= autoThreshold) bestAuto else null
}

internal fun hasUnmatchedContentWord(question: String, pattern: String): Boolean {
    val patternWords = wordsOf(pattern)
    val known = HashSet<String>()
    for (w in patternWords + ArabicLexicon.expandForms(patternWords)) {
        known += w
        known += ArabicLexicon.stripAl(w)
    }
    return wordsOf(question).any { w ->
        w.length >= 4 && w !in known && ArabicLexicon.stripAl(w) !in known
    }
}

private class ExampleWordsCache(val ref: List<TrainedExample>, val words: List<Pair<TrainedExample, Set<String>>>)

@Volatile
private var trainedWordsCache: ExampleWordsCache? = null

@Volatile
private var autoWordsCache: ExampleWordsCache? = null

internal fun exampleWords(examples: List<TrainedExample>): List<Pair<TrainedExample, Set<String>>> {
    val isTrained = examples === AiConfig.trainedExamples
    val cached = if (isTrained) trainedWordsCache else autoWordsCache
    if (cached != null && cached.ref === examples) return cached.words
    val built = examples.map { it to richWordsOf(it.pattern) }
    val fresh = ExampleWordsCache(examples, built)
    if (isTrained) trainedWordsCache = fresh else autoWordsCache = fresh
    return built
}

internal const val MAX_AUTO_LEARNED_EXAMPLES = 200
