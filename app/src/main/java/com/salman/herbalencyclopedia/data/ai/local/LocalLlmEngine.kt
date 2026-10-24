package com.salman.herbalencyclopedia.data.ai.local

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.flow.Flow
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

    override val isLoaded: Boolean
        get() = synchronized(lock) { engine != null }

    override fun load(modelPath: String, preferGpu: Boolean) {
        synchronized(lock) {
            if (engine != null) return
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
        val conversationConfig = ConversationConfig(
            systemInstruction = Contents.of(systemPrompt),
            samplerConfig = SamplerConfig(topK = 10, topP = 0.95, temperature = 0.2)
        )
        current.createConversation(conversationConfig).use { conversation ->
            conversation.sendMessageAsync(userPrompt).collect { message ->
                emit(message.toString())
            }
        }
    }.flowOn(Dispatchers.IO)

    override fun release() {
        synchronized(lock) {
            val current = engine
            engine = null
            if (current != null) runCatching { current.close() }
        }
    }
}
