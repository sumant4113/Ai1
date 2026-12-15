package com.ai1.models

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import com.google.android.gms.common.util.CollectionUtils.listOf
import com.google.common.base.Strings.repeat
import com.google.common.graph.ElementOrder.sorted
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

enum class Where { DEVICE, CLOUD }

interface InferenceEngine {
    val name: String
    val where: Where
    suspend fun prepare()
    fun generate(prompt: String): Flow<String>
    fun close()
}

class DeviceEngine(context: Context, private val file: File) : InferenceEngine {
    private val llm = LocalLlm(context)
    override val name get() = "Device · ${file.nameWithoutExtension} (${llm.backend})"
    override val where = Where.DEVICE

    override suspend fun prepare() {
        llm.load(file)
    }

    override fun generate(prompt: String): Flow<String> {
        llm.newChat(GREEDY)
        return llm.send(prompt)
    }

    override fun close() = llm.close()
}

class CloudEngine(private val modelName: String = "gemini-3.5-flash-lite") : InferenceEngine {
    private val model = Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.1f
                maxOutputTokens = 512
            },
        )
    override val name get() = "Cloud · $modelName"
    override val where = Where.CLOUD

    override suspend fun prepare() = Unit

    override fun generate(prompt: String) =
        model.generateContentStream(prompt).map { it.text.orEmpty() }

    override fun close() = Unit
}

data class Task(val name: String, val prompt: String)

data class RunResult(
    val engine: String,
    val task: String,
    val ttftMs: Long?,
    val totalMs: Long,
    val tokensPerSecond: Double?,
    val outTokens: Int,
    val error: String?,
    val thermal: Int,
)

suspend fun measure(context: Context, engine: InferenceEngine, task: Task): RunResult {
    val start = SystemClock.elapsedRealtime()
    var first = 0L
    var chars = 0
    var firstChars = 0
    val error = try {
        withTimeout(60_000) {
            engine.generate(task.prompt).collect { piece ->
                if (first == 0L && piece.isNotEmpty()) {
                    first = SystemClock.elapsedRealtime()
                    firstChars = piece.length
                }
                chars += piece.length
            }
        }
        null
    } catch (e: TimeoutCancellationException) {
        "timeout"
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e.javaClass.simpleName
    }
    val end = SystemClock.elapsedRealtime()
    val decodeSeconds = (end - first).coerceAtLeast(1) / 1000.0
    return RunResult(
        engine = engine.name,
        task = task.name,
        ttftMs = if (first > 0) first - start else null,
        totalMs = end - start,
        tokensPerSecond = if (first > 0) ((chars - firstChars).coerceAtLeast(0) / 4.0) / decodeSeconds else null,
        outTokens = chars / 4,
        error = error,
        thermal = context.getSystemService(PowerManager::class.java).currentThermalStatus,
    )
}

val TASKS = listOf(
    Task("short", "In one sentence, what does a ViewModel do in Android?"),
    Task(
        "summary",
        "Summarise in three bullets:\n\n" +
            "Jetpack Compose replaces the imperative Android View hierarchy with a declarative UI model " +
            "driven by Kotlin state. Instead of mutating widgets with findViewById, UI functions describe " +
            "how the screen should look for any given state. When state updates, Compose runs recomposition " +
            "and uses its slot table to skip unchanged subtrees. Deferring state reads into layout or draw " +
            "lambdas like Modifier.graphicsLayer avoids recomposition completely during animations. For " +
            "long-running tasks such as network calls or model downloads, Android apps rely on ViewModels " +
            "with StateFlow for screen state and WorkManager for guaranteed background execution with " +
            "network constraints and exponential backoff."
    ),
    Task("json", "Reply with only JSON with keys name, city, date: 'Priya flies to Pune on 14 March.'"),
)

data class EngineReport(val engine: String, val prepareMs: Long, val runs: List<RunResult>)

suspend fun runHarness(
    context: Context,
    engines: List<InferenceEngine>,
    runs: Int = 5,
    onProgress: (String) -> Unit,
): List<EngineReport> = engines.map { engine ->
    onProgress("${engine.name} · preparing…")
    val prepareStart = SystemClock.elapsedRealtime()
    try {
        engine.prepare()
        val prepareMs = SystemClock.elapsedRealtime() - prepareStart
        val results = mutableListOf<RunResult>()
        for (task in TASKS) {
            onProgress("${engine.name} · ${task.name} · warm-up")
            measure(context, engine, task)
            repeat(runs) { i ->
                onProgress("${engine.name} · ${task.name} · run ${i + 1} of $runs")
                results += measure(context, engine, task)
            }
        }
        EngineReport(engine.name, prepareMs, results)
    } finally {
        engine.close()
    }
}

fun <T : Comparable<T>> List<T>.pct(p: Double): T? =
    if (isEmpty()) null else sorted()[((size - 1) * p).roundToInt()]

data class Row(
    val engine: String,
    val task: String,
    val ttftMedian: Long?,
    val ttftP90: Long?,
    val tpsMedian: Double?,
    val totalMedian: Long?,
    val errors: Int,
    val runs: Int,
)

fun EngineReport.rows(): List<Row> = runs.groupBy { it.task }.map { (task, rs) ->
    val ok = rs.filter { it.error == null }
    Row(
        engine = engine,
        task = task,
        ttftMedian = ok.mapNotNull { it.ttftMs }.pct(0.5),
        ttftP90 = ok.mapNotNull { it.ttftMs }.pct(0.9),
        tpsMedian = ok.mapNotNull { it.tokensPerSecond }.pct(0.5),
        totalMedian = ok.map { it.totalMs }.pct(0.5),
        errors = rs.size - ok.size,
        runs = rs.size,
    )
}

fun List<EngineReport>.toCsv(): String =
    "engine,task,ttft_ms,total_ms,tokens_per_s,out_tokens,error,thermal\n" +
        flatMap { it.runs }.joinToString("\n") {
            "${it.engine},${it.task},${it.ttftMs ?: ""},${it.totalMs}," +
                "${it.tokensPerSecond?.let { s -> String.format(Locale.US, "%.1f", s) } ?: ""}," +
                "${it.outTokens},${it.error ?: ""},${it.thermal}"
        }