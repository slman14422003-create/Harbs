package com.salman.herbalencyclopedia.data.ai.local

data class LocalModelSpec(
    val id: String,
    val label: String,
    val fileName: String,
    val url: String,
    val requiresToken: Boolean,
    val approxSizeMb: Int,
    val stripThinking: Boolean,
    val minTotalRamMb: Int = 3500,
    val preferGpu: Boolean = false
)

object LocalLlmModels {

    /** الأقوى للأعشاب بالعربية مع كلفة معالج معقولة: ~2 مليار معامل فعّال، ويُفضَّل تشغيله على GPU. */
    val GEMMA4_E2B = LocalModelSpec(
        id = "gemma4_e2b",
        label = "Gemma 4 E2B (قوي)",
        fileName = "gemma-4-E2B-it.litertlm",
        url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        requiresToken = false,
        approxSizeMb = 2583,
        stripThinking = false,
        minTotalRamMb = 5500,
        preferGpu = true
    )

    /** أقوى وأكبر؛ للأجهزة بذاكرة 8 غيغابايت فأكثر. الحجم تقريبي. */
    val GEMMA4_E4B = LocalModelSpec(
        id = "gemma4_e4b",
        label = "Gemma 4 E4B (أقوى)",
        fileName = "gemma-4-E4B-it.litertlm",
        url = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        requiresToken = false,
        approxSizeMb = 3700,
        stripThinking = false,
        minTotalRamMb = 7500,
        preferGpu = true
    )

    val GEMMA3_1B = LocalModelSpec(
        id = "gemma3_1b",
        label = "Gemma 3 1B",
        fileName = "gemma3-1b-it-int4.litertlm",
        url = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.litertlm",
        requiresToken = true,
        approxSizeMb = 584,
        stripThinking = false
    )

    val QWEN3_06B = LocalModelSpec(
        id = "qwen3_06b",
        label = "Qwen3 0.6B",
        fileName = "qwen3_0_6b_mixed_int4.litertlm",
        url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/qwen3_0_6b_mixed_int4.litertlm",
        requiresToken = false,
        approxSizeMb = 400,
        stripThinking = true
    )

    val all: List<LocalModelSpec> = listOf(GEMMA4_E2B, GEMMA4_E4B, GEMMA3_1B, QWEN3_06B)

    val default: LocalModelSpec = GEMMA4_E2B

    fun byId(id: String?): LocalModelSpec = all.firstOrNull { it.id == id } ?: default
}
