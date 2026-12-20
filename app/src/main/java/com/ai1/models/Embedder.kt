package com.ai1.models

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.InputData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

const val EMBEDDING_MODEL_NAME = "embeddinggemma-2-text-270m.litertlm"
const val SIMILARITY_LIMIT = 0.80f // Adjust after running your own pairs in Meaning Lab

fun findEmbeddingModelFile(context: Context): File? {
    val dir = context.getExternalFilesDir(null) ?: return null
    val exact = File(dir, EMBEDDING_MODEL_NAME)
    if (exact.exists()) return exact
    return dir.listFiles { f ->
        f.isFile && f.extension.equals("litertlm", ignoreCase = true) &&
            f.name.contains("embedding", ignoreCase = true)
    }?.firstOrNull()
}

fun embeddingAdbCommand(context: Context): String =
    "adb push $EMBEDDING_MODEL_NAME /sdcard/Android/data/${context.packageName}/files/"

class Embedder(private val model: File, private val cacheDir: File) {
    private var engine: EmbeddingEngine? = null
    private val lock = Mutex()

    val modelId: String = "${model.name}:${model.length()}"

    private fun readyEngine(): EmbeddingEngine = engine ?: EmbeddingEngine(
        EmbeddingEngineConfig(
            modelPath = model.absolutePath,
            backend = Backend.CPU(),
            cacheDir = cacheDir.absolutePath,
        )
    ).also {
        it.initialize()
        engine = it
    }

    private suspend fun embed(input: String): FloatArray = withContext(Dispatchers.Default) {
        lock.withLock {
            normalize(readyEngine().computeEmbedding(listOf(InputData.Text(input))).embedding)
        }
    }

    suspend fun forSimilarity(text: String) =
        embed("task: sentence similarity | query: ${text.trim()}")

    suspend fun forQuery(text: String) =
        embed("task: search result | query: ${text.trim()}")

    suspend fun forDocument(title: String, text: String) =
        embed("title: ${title.ifBlank { "none" }} | text: ${text.trim()}")

    suspend fun close() = lock.withLock {
        runCatching { engine?.close() }
        engine = null
    }
}

fun dot(a: FloatArray, b: FloatArray): Float {
    require(a.size == b.size) { "Vectors from different models: ${a.size} and ${b.size}" }
    var sum = 0f
    for (i in a.indices) sum += a[i] * b[i]
    return sum
}

fun normalize(v: FloatArray): FloatArray {
    val length = sqrt(dot(v, v))
    return if (length == 0f) v else FloatArray(v.size) { v[it] / length }
}

fun cosine(a: FloatArray, b: FloatArray) = dot(normalize(a), normalize(b))

data class TestPair(val a: String, val b: String, val same: Boolean)

val testPairs = listOf(
    TestPair("Dentist at 5 on Friday", "Doctor visit this week", true),
    TestPair("Electricity bill due on the 18th", "Pay for the power before Friday", true),
    TestPair("Buy milk and eggs", "Grocery list", true),
    TestPair("Mummy ki dawai laani hai", "Buy Mom's medicine", true),
    TestPair("Dentist at 5 on Friday", "Grocery list", false),
    TestPair("Electricity bill due on the 18th", "Riya's wedding is on Friday", false),
    TestPair("Buy milk and eggs", "Fix the login crash", false),
    TestPair("Mummy ki dawai laani hai", "Electricity bill due on the 18th", false),
)

suspend fun scorePairs(embedder: Embedder, pairs: List<TestPair> = testPairs): List<Pair<TestPair, Float>> {
    val scores = pairs.map { p ->
        p to dot(embedder.forSimilarity(p.a), embedder.forSimilarity(p.b))
    }
    scores.sortedByDescending { it.second }.forEach { (p, s) ->
        println(String.format(Locale.US, "%.2f %s %s | %s", s, if (p.same) "SAME" else "diff", p.a, p.b))
    }
    val lowestSame = scores.filter { it.first.same }.minOfOrNull { it.second }
    val highestDiff = scores.filterNot { it.first.same }.maxOfOrNull { it.second }
    println("Lowest SAME: ${lowestSame?.let { String.format(Locale.US, "%.2f", it) }}")
    println("Highest diff: ${highestDiff?.let { String.format(Locale.US, "%.2f", it) }}")
    return scores
}

suspend fun similarNotes(
    note: Note,
    all: List<Note>,
    embedder: Embedder
): List<Pair<Note, Float>> {
    fun Note.short() = "$title. $text".take(1000)
    val target = embedder.forSimilarity(note.short())
    return all.filter { it.id != note.id }
        .map { it to dot(target, embedder.forSimilarity(it.short())) }
        .sortedByDescending { it.second }
        .take(3)
}