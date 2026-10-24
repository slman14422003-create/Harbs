package com.salman.herbalencyclopedia.data.ai.local

import android.content.Context
import android.content.SharedPreferences

class LocalLlmStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("local_llm_prefs", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) { prefs.edit().putBoolean(KEY_ENABLED, value).apply() }

    var modelId: String
        get() = prefs.getString(KEY_MODEL, LocalLlmModels.default.id) ?: LocalLlmModels.default.id
        set(value) { prefs.edit().putString(KEY_MODEL, value).apply() }

    var hfToken: String
        get() = prefs.getString(KEY_TOKEN, "") ?: ""
        set(value) { prefs.edit().putString(KEY_TOKEN, value.trim()).apply() }

    var loadInProgress: Boolean
        get() = prefs.getBoolean(KEY_LOADING, false)
        set(value) { prefs.edit().putBoolean(KEY_LOADING, value).commit() }

    /** يُضبط عند اكتشاف انهيار أثناء تحميل نموذج على GPU، فيعمل بعدها على المعالج فقط. */
    var gpuDisabled: Boolean
        get() = prefs.getBoolean(KEY_GPU_OFF, false)
        set(value) { prefs.edit().putBoolean(KEY_GPU_OFF, value).apply() }

    private companion object {
        const val KEY_GPU_OFF = "gpu_disabled"
        const val KEY_LOADING = "load_in_progress"
        const val KEY_ENABLED = "enabled"
        const val KEY_MODEL = "model_id"
        const val KEY_TOKEN = "hf_token"
    }
}
