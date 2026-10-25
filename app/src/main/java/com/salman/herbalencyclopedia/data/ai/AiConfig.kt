package com.salman.herbalencyclopedia.data.ai

object AiConfig {

    var similarityThreshold: Double = 0.34
        set(value) { field = value.coerceIn(0.05, 0.95) }

    var searchThreshold: Double = 0.12
        set(value) { field = value.coerceIn(0.02, 0.9) }

    var extraStopWords: Set<String> = emptySet()

    var synonyms: Map<String, String> = emptyMap()

    var trainedExamples: List<TrainedExample> = emptyList()

    var trainedMatchThreshold: Double = 0.45
        set(value) { field = value.coerceIn(0.1, 0.95) }

    var autoLearnedExamples: List<TrainedExample> = emptyList()

    var autoLearnEnabled: Boolean = true

    var onlineEnabled: Boolean = false

    var onlineApiKey: String = ""

    var onlineBaseUrl: String = ""

    var onlineModel: String = "gemini-flash-latest"

    val defaultSimilarityThreshold = 0.34
    val defaultSearchThreshold = 0.12
    val defaultTrainedThreshold = 0.45
    val defaultAutoLearnEnabled = true
    val defaultOnlineEnabled = false
    val defaultOnlineModel = "gemini-flash-latest"
    val defaultOnlineBaseUrl = ""

}

object HerbCategoryLookup {
    @Volatile
    var categoryNames: Map<String, String> = emptyMap()
}

data class TrainedExample(val pattern: String, val response: String)

