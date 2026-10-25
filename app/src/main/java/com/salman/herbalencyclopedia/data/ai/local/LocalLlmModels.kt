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
    val preferGpu: Boolean = false,
    /** صفحة النموذج على Hugging Face؛ تُفتح لقبول الترخيص عندما يكون النموذج مقيّداً. */
    val licenseUrl: String = "",
    /** نموذج مستورد من ملف على الجهاز، لا رابط تنزيل له. */
    val isCustom: Boolean = false
)

object LocalLlmModels {

    const val CUSTOM_PREFIX = "custom:"

    /** الأخف على الإطلاق: يعمل على هواتف 3 غيغابايت تقريباً، لكنه مقيّد بترخيص Gemma (يحتاج مفتاحاً). */
    val GEMMA3_270M = LocalModelSpec(
        id = "gemma3_270m",
        label = "Gemma 3 270M (الأخف)",
        fileName = "gemma3-270m-it-q8.litertlm",
        url = "https://huggingface.co/litert-community/gemma-3-270m-it/resolve/main/gemma3-270m-it-q8.litertlm",
        requiresToken = true,
        approxSizeMb = 304,
        stripThinking = false,
        minTotalRamMb = LocalLlmGate.MIN_RAM_MB.toInt(),
        licenseUrl = "https://huggingface.co/litert-community/gemma-3-270m-it"
    )

    val QWEN3_06B = LocalModelSpec(
        id = "qwen3_06b",
        label = "Qwen3 0.6B (خفيف، بلا مفتاح)",
        fileName = "qwen3_0_6b_mixed_int4.litertlm",
        url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/qwen3_0_6b_mixed_int4.litertlm",
        requiresToken = false,
        approxSizeMb = 400,
        stripThinking = true,
        minTotalRamMb = 3500
    )

    val GEMMA3_1B = LocalModelSpec(
        id = "gemma3_1b",
        label = "Gemma 3 1B (متوسط)",
        fileName = "gemma3-1b-it-int4.litertlm",
        url = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.litertlm",
        requiresToken = true,
        approxSizeMb = 584,
        stripThinking = false,
        minTotalRamMb = 3500,
        licenseUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT"
    )

    /** نسخة wi8 الرسمية (~2.1 GB). بلا مفتاح. */
    val QWEN3_17B = LocalModelSpec(
        id = "qwen3_17b",
        label = "Qwen3 1.7B (جيد)",
        fileName = "Qwen3_1.7B.litertlm",
        url = "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3_1.7B.litertlm",
        requiresToken = false,
        approxSizeMb = 2150,
        stripThinking = true,
        minTotalRamMb = 5000
    )

    /** قوي للأعشاب بالعربية مع كلفة معالج معقولة: ~2 مليار معامل فعّال، ويُفضَّل تشغيله على GPU. */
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

    /** الأقوى والأكبر؛ للأجهزة بذاكرة 8 غيغابايت فأكثر. الحجم تقريبي. */
    val GEMMA4_E4B = LocalModelSpec(
        id = "gemma4_e4b",
        label = "Gemma 4 E4B (الأقوى)",
        fileName = "gemma-4-E4B-it.litertlm",
        url = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        requiresToken = false,
        approxSizeMb = 3700,
        stripThinking = false,
        minTotalRamMb = 7500,
        preferGpu = true
    )

    /** مرتّبة من الأضعف (أقل استهلاكاً للرام) إلى الأقوى. */
    val all: List<LocalModelSpec> = listOf(
        GEMMA3_270M, QWEN3_06B, GEMMA3_1B, QWEN3_17B, GEMMA4_E2B, GEMMA4_E4B
    ).sortedBy { it.minTotalRamMb }

    val default: LocalModelSpec = GEMMA4_E2B

    fun customId(fileName: String): String = CUSTOM_PREFIX + fileName

    /** نموذج مستورد: الحجم والذاكرة المطلوبة تُقدَّر من حجم الملف. */
    fun custom(fileName: String, sizeBytes: Long = 0L): LocalModelSpec {
        val mb = (sizeBytes / (1024L * 1024L)).toInt()
        return LocalModelSpec(
            id = customId(fileName),
            label = fileName.removeSuffix(".litertlm"),
            fileName = fileName,
            url = "",
            requiresToken = false,
            approxSizeMb = mb,
            stripThinking = fileName.lowercase().contains("qwen3"),
            minTotalRamMb = maxOf(3500, (mb * 1.8).toInt()),
            isCustom = true
        )
    }

    fun byId(id: String?): LocalModelSpec {
        if (id != null && id.startsWith(CUSTOM_PREFIX)) return custom(id.removePrefix(CUSTOM_PREFIX))
        return all.firstOrNull { it.id == id } ?: default
    }

    /** أقوى نموذج يناسب ذاكرة الهاتف، مع تجنّب ما يحتاج مفتاحاً إن لم يتوفر مفتاح. */
    fun recommendedFor(totalMemBytes: Long, hasToken: Boolean): LocalModelSpec {
        val mb = totalMemBytes / (1024L * 1024L)
        return when {
            mb >= GEMMA4_E2B.minTotalRamMb -> GEMMA4_E2B
            mb >= GEMMA3_1B.minTotalRamMb -> if (hasToken) GEMMA3_1B else QWEN3_06B
            else -> GEMMA3_270M
        }
    }
}
