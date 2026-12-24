package com.ai1

import com.ai1.models.Agent
import com.ai1.models.Step
import com.ai1.models.ToolRunner
import com.ai1.models.Turn
import com.ai1.models.YaadTool
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentTest {

    private class Fake(
        override val name: String,
        override val changesThings: Boolean,
        val body: () -> JsonObject,
    ) : YaadTool {
        override val declaration = FunctionDeclaration(name, "x", emptyMap())
        override fun describe(args: Map<String, JsonElement>) = "do $name"
        override suspend fun run(args: Map<String, JsonElement>) = body()
    }

    private val ok = { buildJsonObject { put("status", "ok") } }

    private fun call(n: String, a: Int = 0) =
        FunctionCallPart(n, mapOf("a" to JsonPrimitive(a)))

    private fun agent(
        turns: List<Turn>,
        allow: Boolean = true,
        maxSteps: Int = 8
    ): Agent {
        val it = turns.iterator()
        val tools = listOf(Fake("read", false, ok), Fake("write", true, ok))
        return Agent({ _ -> it.next() }, ToolRunner(tools, { _, _ -> allow }), maxSteps)
    }

    @Test
    fun finishesAndReportsRealChanges() = runTest {
        val steps = agent(
            listOf(
                Turn(null, listOf(call("read")), 100),
                Turn(null, listOf(call("write")), 100),
                Turn("Done", emptyList(), 100),
            )
        ).run("goal").toList()

        val answer = steps.last() as Step.Answer
        assertEquals(listOf("do write"), answer.changes)
        assertEquals(3, answer.steps)
    }

    @Test
    fun refusedChangeIsNotReported() = runTest {
        val steps = agent(
            listOf(
                Turn(null, listOf(call("write")), 100),
                Turn("Done!", emptyList(), 100), // model claims Done!, code knows user refused
            ),
            allow = false
        ).run("goal").toList()

        assertTrue((steps.last() as Step.Answer).changes.isEmpty())
    }

    @Test
    fun stopsWhenStuck() = runTest {
        val steps = agent(
            List(8) { Turn(null, listOf(call("read")), 100) }
        ).run("goal").toList()

        assertTrue((steps.last() as Step.Stopped).why.startsWith("Stuck"))
    }
}