package com.salman.herbalencyclopedia.data.translate

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private const val MAX_CONCURRENT_REQUESTS = 4
private const val SAVE_DELAY_MS = 2_000L

private val networkSemaphore = Semaphore(MAX_CONCURRENT_REQUESTS)

class TranslationRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val file = File(appContext.filesDir, "translation_cache_v2.json")
    private val memory = ConcurrentHashMap<String, String>()
    private val loaded = AtomicBoolean(false)
    private val savePending = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun translate(text: String, targetLang: String, sourceLang: String = "ar"): String {
        if (text.isBlank() || targetLang == sourceLang) return text
        if (!containsSourceScript(text, sourceLang)) return text

        withContext(Dispatchers.IO) { ensureLoaded() }
        val key = cacheKey(text, sourceLang, targetLang)
        memory[key]?.let { return it }

        val translated = networkSemaphore.withPermit {
            memory[key] ?: GoogleTranslateService.translate(text, targetLang, sourceLang)
        } ?: return text

        if (translated.isBlank()) return text
        memory[key] = translated
        scheduleSave()
        return translated
    }

    private fun containsSourceScript(text: String, sourceLang: String): Boolean =
        if (sourceLang == "ar") text.any { it in '\u0600'..'\u06FF' } else text.any { it in 'A'..'Z' || it in 'a'..'z' }

    private fun ensureLoaded() {
        if (!loaded.compareAndSet(false, true)) return
        runCatching {
            if (file.exists()) {
                val json = JSONObject(file.readText())
                val keys = json.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    memory.putIfAbsent(k, json.getString(k))
                }
            }
        }
    }

    private fun scheduleSave() {
        if (!savePending.compareAndSet(false, true)) return
        scope.launch {
            delay(SAVE_DELAY_MS)
            savePending.set(false)
            runCatching {
                val json = JSONObject()
                memory.forEach { (k, v) -> json.put(k, v) }
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(json.toString())
                tmp.renameTo(file)
            }
        }
    }

    private fun cacheKey(text: String, sourceLang: String, targetLang: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        val hash = digest.joinToString("") { "%02x".format(it) }
        return "$sourceLang-$targetLang:$hash"
    }

    companion object {
        @Volatile
        private var instance: TranslationRepository? = null

        fun shared(context: Context): TranslationRepository =
            instance ?: synchronized(this) {
                instance ?: TranslationRepository(context).also { instance = it }
            }
    }
}
