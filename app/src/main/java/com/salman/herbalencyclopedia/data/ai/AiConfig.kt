package com.salman.herbalencyclopedia.data.ai

object AiConfig {

    @Volatile
    var similarityThreshold: Double = 0.34
        set(value) { field = value.coerceIn(0.05, 0.95) }

    @Volatile
    var searchThreshold: Double = 0.12
        set(value) { field = value.coerceIn(0.02, 0.9) }

    @Volatile
    var extraStopWords: Set<String> = emptySet()

    @Volatile
    var synonyms: Map<String, String> = emptyMap()

    @Volatile
    var trainedExamples: List<TrainedExample> = emptyList()

    @Volatile
    var trainedMatchThreshold: Double = 0.45
        set(value) { field = value.coerceIn(0.1, 0.95) }

    @Volatile
    var autoLearnedExamples: List<TrainedExample> = emptyList()

    @Volatile
    var autoLearnEnabled: Boolean = true

    val defaultSimilarityThreshold = 0.34
    val defaultSearchThreshold = 0.12
    val defaultTrainedThreshold = 0.45
    val defaultAutoLearnEnabled = true

}

object HerbCategoryLookup {
    @Volatile
    var categoryNames: Map<String, String> = emptyMap()
}

data class TrainedExample(val pattern: String, val response: String)


/**
 * State of the moderated, cloud-shared learned answers.
 * [Unavailable] means the cloud could not be reached (or only an empty cache was seen): local data must be kept.
 * [Available] with an empty list is an authoritative "there are no approved answers": local data must be cleared.
 */
sealed interface SharedLearned {
    object Unavailable : SharedLearned
    class Available(val examples: List<TrainedExample>) : SharedLearned
}
