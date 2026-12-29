package com.ai1.models

import com.google.firebase.ai.Chat
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.UsageMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

// ---------------- Step 1: Turn Tokens Into Money ----------------

data class Price(val input: Double, val cachedInput: Double, val output: Double)

val prices = mapOf(
    "gemini-3.5-flash-lite" to Price(input = 0.30, cachedInput = 0.03, output = 2.50),
    "gemini-3.8-flash" to Price(input = 0.50, cachedInput = 0.05, output = 3.00),
    "gemini-2.5-flash" to Price(input = 0.30, cachedInput = 0.03, output = 2.50),
)

data class CallCost(
    val feature: String,
    val model: String,
    val input: Int,
    val cached: Int,
    val output: Int,
    val usd: Double
)

fun costOf(
    feature: String,
    model: String,
    input: Int,
    cached: Int,
    output: Int
): CallCost {
    val p = prices[model] ?: error("Add a price for $model")
    val uncached = (input - cached).coerceAtLeast(0)
    val usd = (uncached * p.input + cached * p.cachedInput + output * p.output) / 1_000_000.0
    return CallCost(feature, model, input, cached, output, usd)
}

fun UsageMetadata.cost(feature: String, model: String): CallCost =
    costOf(
        feature = feature,
        model = model,
        input = promptTokenCount,
        cached = cachedContentTokenCount,
        output = (candidatesTokenCount ?: 0) + thoughtsTokenCount
    )

// ---------------- Step 2: CostMeter & Daily Budget ----------------

class OverBudget : Exception("You've used today's AI budget. It resets tomorrow.")

class CostMeter(
    initialDailyLimitUsd: Double = 0.02, // about ₹1.70 a day for one user
    private val today: () -> String = { LocalDate.now().toString() },
) {
    @Volatile
    var dailyLimitUsd: Double = initialDailyLimitUsd
        private set

    private val calls = mutableListOf<Pair<String, CallCost>>()
    private val _updates = MutableStateFlow(0L)
    val updates: StateFlow<Long> = _updates.asStateFlow()

    fun setDailyLimit(limitUsd: Double) {
        dailyLimitUsd = limitUsd.coerceAtLeast(0.0)
        _updates.value++
    }

    fun record(cost: CallCost) {
        synchronized(calls) { calls += today() to cost }
        _updates.value++
    }

    fun spentToday(): Double = synchronized(calls) {
        val d = today()
        calls.filter { it.first == d }.sumOf { it.second.usd }
    }

    fun check() {
        if (spentToday() >= dailyLimitUsd) throw OverBudget()
    }

    fun byFeature(): Map<String, Double> = synchronized(calls) {
        calls.groupBy({ it.second.feature }, { it.second.usd })
            .mapValues { it.value.sum() }
    }

    fun cacheRate(): Double = synchronized(calls) {
        val input = calls.sumOf { it.second.input }
        if (input == 0) 0.0 else calls.sumOf { it.second.cached }.toDouble() / input
    }

    fun recentCalls(limit: Int = 20): List<CallCost> = synchronized(calls) {
        calls.map { it.second }.takeLast(limit).reversed()
    }

    fun averageAnswerCostUsd(): Double = synchronized(calls) {
        val answers = calls.filter { it.second.feature == "ask_notes" }
        if (answers.isEmpty()) 0.0 else answers.sumOf { it.second.usd } / answers.size
    }
}

suspend fun GenerativeModel.metered(
    feature: String,
    model: String,
    meter: CostMeter,
    prompt: String,
): GenerateContentResponse {
    meter.check()
    val reply = withRetry { generateContent(prompt) }
    reply.usageMetadata?.let { meter.record(it.cost(feature, model)) }
    return reply
}

// ---------------- Step 3: MeteredGeminiBrain for Agent ----------------

class MeteredGeminiBrain(
    private val chat: Chat,
    private val meter: CostMeter,
    private val modelName: String = "gemini-3.5-flash-lite"
) : Brain {
    override suspend fun send(message: Content): Turn {
        meter.check()
        val reply = chat.sendMessage(message)
        val usage = reply.usageMetadata
        usage?.let { meter.record(it.cost("agent", modelName)) }
        return Turn(reply.text, reply.functionCalls, usage?.totalTokenCount ?: 0)
    }
}

// ---------------- Step 5: Semantic AnswerCache ----------------

class AnswerCache(
    private val embed: suspend (String) -> FloatArray,
    private val threshold: Float = 0.92f,
    private val max: Int = 50,
) {
    private class Entry(val vector: FloatArray, val notesVersion: Long, val answer: NotesAnswer)
    private val entries = ArrayDeque<Entry>()

    @Volatile
    var hits = 0
        private set

    private val _updates = MutableStateFlow(0L)
    val updates: StateFlow<Long> = _updates.asStateFlow()

    suspend fun get(question: String, notesVersion: Long): NotesAnswer? {
        val v = embed(question)
        val best = synchronized(entries) {
            entries.filter { it.notesVersion == notesVersion }
                .maxByOrNull { cosine(v, it.vector) }
        }
        return best?.takeIf { cosine(v, it.vector) >= threshold }?.answer?.also {
            hits++
            _updates.value++
        }
    }

    suspend fun put(question: String, notesVersion: Long, answer: NotesAnswer) {
        if (answer !is NotesAnswer.Grounded) return
        val vec = embed(question)
        synchronized(entries) {
            entries.addLast(Entry(vec, notesVersion, answer))
            if (entries.size > max) entries.removeFirst()
        }
        _updates.value++
    }

    fun clear() {
        synchronized(entries) { entries.clear() }
        hits = 0
        _updates.value++
    }
}

suspend fun notesVersion(notes: NoteDao): Long =
    notes.list().let { all ->
        all.size * 1_000_003L + (all.maxOfOrNull { it.createdAt } ?: 0L)
    }

// ---------------- Step 6: askNotesCheaply ----------------

suspend fun askNotesCheaply(
    question: String,
    cache: AnswerCache,
    meter: CostMeter,
    onStage: (String) -> Unit = {},
    checkOnline: () -> Boolean = { true }
): NotesAnswer {
    onStage("Checking answer cache…")
    val version = notesVersion(Yaad.notes)
    cache.get(question, version)?.let { return it }

    onStage("Searching your notes…")
    val sources = gather(question)
    if (sources.isEmpty()) {
        return NotesAnswer.NotInNotes("No note is close to this question.", 0)
    }
    if (!checkOnline()) {
        throw java.io.IOException("No internet. Connect and tap Try again.")
    }
    onStage("Reading ${sources.size} ${if (sources.size == 1) "note" else "notes"}…")
    val reply = notesModel.metered(
        feature = "ask_notes",
        model = "gemini-3.5-flash-lite",
        meter = meter,
        prompt = buildSafePrompt(question, sources)
    )
    val checked = checkAnswer(reply.text.orEmpty(), sources)
    if (checked is NotesAnswer.Grounded) {
        val problems = outputProblems(checked.text, sources)
        if (problems.isNotEmpty()) {
            return NotesAnswer.NotInNotes("I stopped this answer because it had ${problems.first()}.", sources.size)
        }
        cache.put(question, version, checked)
    }
    return checked
}