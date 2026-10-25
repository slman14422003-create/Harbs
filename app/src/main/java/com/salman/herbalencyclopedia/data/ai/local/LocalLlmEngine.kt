package com.salman.herbalencyclopedia.data.ai.local

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

interface LocalLlmEngine {
    val isLoaded: Boolean
    fun load(modelPath: String, preferGpu: Boolean = false)
    fun generate(systemPrompt: String, userPrompt: String): Flow<String>
    fun release()
}

class LiteRtLmEngine(context: Context) : LocalLlmEngine {

    private val appContext = context.applicationContext
    private val lock = Any()
    private var engine: Engine? = null
    @Volatile private var foldSystem = false

    override val isLoaded: Boolean
        get() = synchronized(lock) { engine != null }

    override fun load(modelPath: String, preferGpu: Boolean) {
        synchronized(lock) {
            if (engine != null) return
            foldSystem = File(modelPath).name.lowercase().contains("qwen")
            if (preferGpu) {
                // GPU يخفّف الحمل عن المعالج كثيراً؛ إن فشل نرجع للمعالج بلا خطأ للمستخدم.
                val gpu = runCatching {
                    val e = Engine(
                        EngineConfig(modelPath = modelPath, backend = Backend.GPU(), cacheDir = appContext.cacheDir.path)
                    )
                    try {
                        e.initialize()
                    } catch (t: Throwable) {
                        runCatching { e.close() }
                        throw t
                    }
                    e
                }.getOrNull()
                if (gpu != null) {
                    engine = gpu
                    return
                }
            }
            val config = EngineConfig(
                modelPath = modelPath,
                backend = Backend.CPU(),
                cacheDir = appContext.cacheDir.path
            )
            val created = Engine(config)
            try {
                created.initialize()
            } catch (e: Throwable) {
                runCatching { created.close() }
                throw e
            }
            engine = created
        }
    }

    override fun generate(systemPrompt: String, userPrompt: String): Flow<String> = flow {
        val current = synchronized(lock) { engine } ?: throw IllegalStateException("model not loaded")
        var emitted = false
        try {
            runConversation(current, systemPrompt, userPrompt, foldSystem) {
                emitted = true
                emit(it)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val templateFailure = e.message?.contains("template", ignoreCase = true) == true
            if (!emitted && !foldSystem && templateFailure) {
                foldSystem = true
                try {
                    runConversation(current, systemPrompt, userPrompt, true) { emit(it) }
                } catch (second: CancellationException) {
                    throw second
                } catch (second: Throwable) {
                    throw IllegalStateException("[system+folded] first=" + e.message + " | second=" + second.message, second)
                }
            } else {
                val mode = if (foldSystem) "folded" else "system"
                throw IllegalStateException("[" + mode + "] " + e.message, e)
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun runConversation(
        current: Engine,
        systemPrompt: String,
        userPrompt: String,
        fold: Boolean,
        onChunk: suspend (String) -> Unit
    ) {
        val sampler = SamplerConfig(topK = 10, topP = 0.95, temperature = 0.2)
        val conversationConfig = if (fold) {
            ConversationConfig(samplerConfig = sampler)
        } else {
            ConversationConfig(systemInstruction = Contents.of(systemPrompt), samplerConfig = sampler)
        }
        val message = if (fold) systemPrompt + "\n\n" + userPrompt else userPrompt
        current.createConversation(conversationConfig).use { conversation ->
            conversation.sendMessageAsync(message).collect { chunk ->
                onChunk(chunk.toString())
            }
        }
    }

    override fun release() {
        synchronized(lock) {
            val current = engine
            engine = null
            if (current != null) runCatching { current.close() }
        }
    }
}
