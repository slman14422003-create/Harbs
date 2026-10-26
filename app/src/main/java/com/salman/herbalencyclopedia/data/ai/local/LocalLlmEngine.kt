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
    fun load(modelPath: String, preferGpu: Boolean = false, maxTokens: Int = 0)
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

    private fun build(modelPath: String, backend: Backend, maxTokens: Int): Engine {
        val config = if (maxTokens > 0) {
            EngineConfig(modelPath = modelPath, backend = backend, maxNumTokens = maxTokens, cacheDir = appContext.cacheDir.path)
        } else {
            EngineConfig(modelPath = modelPath, backend = backend, cacheDir = appContext.cacheDir.path)
        }
        val created = Engine(config)
        try {
            created.initialize()
        } catch (t: Throwable) {
            runCatching { created.close() }
            throw t
        }
        return created
    }

    /** Tries with a capped context first (smaller KV cache); falls back to the model default if rejected. */
    private fun buildWithCap(modelPath: String, backend: Backend, maxTokens: Int): Engine {
        if (maxTokens > 0) {
            val capped = runCatching { build(modelPath, backend, maxTokens) }.getOrNull()
            if (capped != null) return capped
        }
        return build(modelPath, backend, 0)
    }

    override fun load(modelPath: String, preferGpu: Boolean, maxTokens: Int) {
        synchronized(lock) {
            if (engine != null) return
            foldSystem = File(modelPath).name.lowercase().contains("qwen")
            if (preferGpu) {
                val gpu = runCatching { buildWithCap(modelPath, Backend.GPU(), maxTokens) }.getOrNull()
                if (gpu != null) {
                    engine = gpu
                    return
                }
            }
            engine = buildWithCap(modelPath, Backend.CPU(), maxTokens)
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
