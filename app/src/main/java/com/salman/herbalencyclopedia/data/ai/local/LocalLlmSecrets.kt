package com.salman.herbalencyclopedia.data.ai.local

import com.salman.herbalencyclopedia.BuildConfig

/** رمز Hugging Face يُقرأ وقت البناء من متغير HF_TOKEN أو app/ai.properties (hfToken). لا يُكتب في الكود. */
internal object LocalLlmSecrets {
    val HF_TOKEN: String get() = BuildConfig.BAKED_HF_TOKEN
}
