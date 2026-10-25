package com.salman.herbalencyclopedia.data.ai.local

import android.content.Context
import android.content.SharedPreferences

class LocalLlmStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("local_llm_prefs", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) { prefs.edit().putBoolean(KEY_ENABLED, value).apply() }

    private val appContext = context.applicationContext

    /** الافتراضي حسب ذاكرة الجهاز: أقوى نموذج يتّسع، وإلا الأخف (Qwen3 0.6B بلا توكن). */
    private fun defaultModelId(): String {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val total = if (am != null) {
            val info = android.app.ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            info.totalMem
        } else 0L
        val fit = LocalLlmModels.all.filter { total >= it.minTotalRamMb * 1024L * 1024L }
        if (fit.isEmpty()) return LocalLlmModels.QWEN3_06B.id
        return if (fit.any { it.id == LocalLlmModels.GEMMA4_E2B.id }) LocalLlmModels.GEMMA4_E2B.id
        else LocalLlmModels.QWEN3_06B.id
    }

    var modelId: String
        get() = prefs.getString(KEY_MODEL, null) ?: defaultModelId()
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
