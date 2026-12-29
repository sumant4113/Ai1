package com.ai1.models

import android.content.Context
import com.google.firebase.ai.Chat
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.json.JSONArray

// ---------------- Step 1: Brain Interface ----------------

data class Turn(val text: String?, val calls: List<FunctionCallPart>, val tokens: Int)

fun interface Brain {
    suspend fun send(message: Content): Turn
}

class GeminiBrain(private val chat: Chat) : Brain {
    override suspend fun send(message: Content): Turn {
        val reply = chat.sendMessage(message)
        return Turn(
            text = reply.text,
            calls = reply.functionCalls,
            tokens = reply.usageMetadata?.totalTokenCount ?: 0
        )
    }
}

// ---------------- Step 2: Agent Loop & Four Brakes ----------------

sealed interface Step {
    data class Calling(val tool: String, val args: String) : Step
    data class Result(val tool: String, val ok: Boolean, val text: String) : Step
    data class Answer(
        val text: String,
        val changes: List<String>,
        val steps: Int,
        val tokens: Int
    ) : Step
    data class Stopped(val why: String, val changes: List<String>) : Step
}

fun Step.spoken(): String = when (this) {
    is Step.Answer -> text
    is Step.Stopped -> "I stopped. $why"
    else -> ""
}

class Agent(
    private val brain: Brain,
    private val runner: ToolRunner,
    private val maxSteps: Int = 8,
    private val maxTokens: Int = 40_000,
) {
    fun run(goal: String): Flow<Step> = flow {
        val changes = mutableListOf<String>()
        val seen = HashMap<String, Int>()
        var tokens = 0
        var message = content { text(goal) }

        for (step in 1..maxSteps) {
            val turn = try {
                brain.send(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(Step.Stopped("Couldn't reach the model: ${e.message}", changes))
                return@flow
            }

            tokens += turn.tokens

            if (turn.calls.isEmpty()) {
                emit(Step.Answer(turn.text.orEmpty(), changes, step, tokens))
                return@flow
            }

            if (tokens > maxTokens) {
                emit(Step.Stopped("Token limit reached ($tokens)", changes))
                return@flow
            }

            val results = turn.calls.map { call ->
                val key = "${call.name} ${call.args}"
                val times = (seen[key] ?: 0) + 1
                seen[key] = times
                if (times > 2) {
                    emit(Step.Stopped("Stuck: called ${call.name} $times times with the same input", changes))
                    return@flow
                }

                emit(Step.Calling(call.name, call.args.toString()))
                val result = runner.run(call)
                val ok = "error" !in result
                val tool = runner.tools.find { it.name == call.name }
                val already = result["status"] == JsonPrimitive("already exists")

                if (ok && !already && tool?.changesThings == true) {
                    changes += tool.describe(call.args)
                    seen.clear()
                    seen[key] = times
                }

                emit(Step.Result(call.name, ok, result.toString()))
                FunctionResponsePart(call.name, result, call.id)
            }

            message = content { results.forEach { part(it) } }
        }

        emit(Step.Stopped("Stopped after $maxSteps steps", changes))
    }
}

// ---------------- Step 3: MakePlan & ListTasks ----------------

class MakePlan(private val onPlan: (List<String>) -> Unit) : YaadTool {
    override val name = "makePlan"
    override val changesThings = false
    override val declaration = FunctionDeclaration(
        name,
        "Show the user your plan. Call this first when a goal needs more than one step.",
        mapOf("steps" to Schema.array(Schema.string(), "2 to 5 short steps")),
    )

    override fun describe(args: Map<String, JsonElement>) = "Show the plan"

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        val steps = (args["steps"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        if (steps.size !in 2..5) throw ToolError("Give 2 to 5 steps")
        onPlan(steps)
        return buildJsonObject { put("status", "shown") }
    }
}

class ListTasks(private val tasks: TaskDao) : YaadTool {
    override val name = "listTasks"
    override val changesThings = false
    override val declaration = FunctionDeclaration(
        name,
        "List the user's open tasks. Use it before adding tasks, and after, to check your work.",
        emptyMap(),
    )

    override fun describe(args: Map<String, JsonElement>) = "List tasks"

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        val open = tasks.open()
        return buildJsonObject {
            putJsonArray("tasks") {
                open.forEach { t ->
                    addJsonObject {
                        put("title", t.title)
                        put("due", t.due)
                    }
                }
            }
        }
    }
}

// ---------------- Step 4: Long-Term AgentMemory & Remember ----------------

class AgentMemory(context: Context) {
    private val prefs = context.getSharedPreferences("memory", Context.MODE_PRIVATE)

    fun facts(): List<String> =
        runCatching { JSONArray(prefs.getString("facts", "[]")).strings() }.getOrDefault(emptyList())

    fun forget(fact: String) = save(facts() - fact)

    fun forgetAll() = save(emptyList())

    fun add(fact: String) = save((facts() - fact + fact).takeLast(20))

    private fun save(facts: List<String>) =
        prefs.edit().putString("facts", JSONArray(facts).toString()).apply()
}

class Remember(private val memory: AgentMemory) : YaadTool {
    override val name = "remember"
    override val changesThings = true
    override val declaration = FunctionDeclaration(
        name,
        "Save one lasting fact or preference about the user, like \"prefers reminders at 8 am\". " +
            "Not for tasks, dates or anything already in the notes.",
        mapOf("fact" to Schema.string("One short sentence")),
    )

    override fun describe(args: Map<String, JsonElement>) =
        "Remember: ${args.textOrNull("fact")}"

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        memory.add(args.text("fact").take(200))
        return buildJsonObject { put("status", "saved") }
    }
}

// ---------------- Step 5: Wire newAgent & agentRules ----------------

fun agentRules(memory: AgentMemory) = """
    Work towards the user's goal in small steps:
    1. If it needs more than one step, call makePlan first.
    2. Look things up before you act. Act on facts from the notes, not guesses.
    3. If a tool returns an error, read it and fix the input, or tell the user. Don't repeat the same call.
    4. After you add tasks, call listTasks and check they are right.
    5. Finish with a short summary: what you did, what you skipped and why.

    What you remember about the user:
    ${memory.facts().joinToString("; ").ifEmpty { "nothing yet" }}
""".trimIndent()

fun newAgent(
    context: Context,
    tasks: TaskDao,
    memory: AgentMemory,
    gate: ApprovalGate,
    maxSteps: Int = 8,
    extraVoiceRules: String = "",
    onToolRan: (String) -> Unit = {},
    onPlan: (List<String>) -> Unit
): Agent {
    val suspicion = Suspicion()
    val tools = listOf(
        MakePlan(onPlan),
        SearchNotes(suspicion),
        ListTasks(tasks),
        CreateTask(tasks),
        SetReminder(context),
        Remember(memory),
    )
    val rules = agentRules(memory) +
        if (extraVoiceRules.isNotBlank()) "\n\n$extraVoiceRules" else ""
    val chat = toolModel(tools, rules).startChat()
    return Agent(
        brain = MeteredGeminiBrain(chat, Yaad.costMeter),
        runner = ToolRunner(tools, warningApprove(gate, suspicion), onToolRan = onToolRan),
        maxSteps = maxSteps
    )}