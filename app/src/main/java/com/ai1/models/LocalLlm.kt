package com.ai1.models

import android.content.Context
import android.os.SystemClock
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.android.gms.common.util.CollectionUtils.listOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

val CHAT = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.7)
val GREEDY = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.1)

class LocalLlm(private val context: Context) {
    private var engine: Engine? = null
    private var chat: Conversation? = null
    var backend = "none"
        private set

    /** Loads the model once: CPU first (stable across GPUs), then GPU. Returns load time in ms. */
    suspend fun load(model: File): Long = withContext(Dispatchers.IO) {
        require(model.exists()) { "No model file found at ${model.path}" }
        val start = SystemClock.elapsedRealtime()
        for ((name, choice) in listOf("CPU" to Backend.CPU(), "GPU" to Backend.GPU())) {
            val safeName = model.nameWithoutExtension.replace(Regex("[^A-Za-z0-9_]"), "_")
            val backendCache = File(context.cacheDir, "litert_${safeName}_${name.lowercase()}")
                .apply { mkdirs() }
            val candidate = Engine(
                EngineConfig(modelPath = model.path, backend = choice, cacheDir = backendCache.path)
            )
            try {
                candidate.initialize()
                engine = candidate
                backend = name
                break
            } catch (_: Exception) {
                runCatching { candidate.close() }
            }
        }
        checkNotNull(engine) { "The model didn't load on the CPU or the GPU." }
        newChat()
        SystemClock.elapsedRealtime() - start
    }

    /** Forgets the chat history. The model stays loaded. */
    fun newChat(sampler: SamplerConfig = CHAT) {
        chat?.close()
        chat = checkNotNull(engine).createConversation(
            ConversationConfig(
                systemInstruction = Contents.of("Answer briefly and exactly as asked."),
                samplerConfig = sampler,
            )
        )
    }

    /** Streams the reply, piece by piece. */
    fun send(text: String): Flow<String> =
        checkNotNull(chat).sendMessageAsync(text)
            .map { it.toString() }
            .flowOn(Dispatchers.IO)

    fun close() {
        runCatching { chat?.close() }
        runCatching { engine?.close() }
        chat = null
        engine = null
    }
}

data class ReplyStats(val firstTokenMs: Long, val tokensPerSecond: Double)

suspend fun LocalLlm.sendMeasured(text: String, onPiece: (String) -> Unit): ReplyStats {
    val sent = SystemClock.elapsedRealtime()
    var first = 0L
    var chars = 0
    send(text).collect { piece ->
        if (first == 0L) first = SystemClock.elapsedRealtime()
        chars += piece.length
        onPiece(piece)
    }
    val decodeSeconds = (SystemClock.elapsedRealtime() - first).coerceAtLeast(1) / 1000.0
    return ReplyStats(
        firstTokenMs = if (first == 0L) 0L else first - sent,
        tokensPerSecond = (chars / 4.0) / decodeSeconds
    )
}