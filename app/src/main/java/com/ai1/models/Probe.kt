package com.ai1.models

import android.content.Context
import android.os.Debug
import com.google.android.gms.common.util.CollectionUtils.listOf
import java.io.File
import java.util.Collections.emptyList

data class Probe(val question: String, val mustContain: List<String>)

val PROBES = listOf(
    Probe("What is the capital of Australia? One word.", listOf("canberra")),
    Probe("What is 17 times 23? Only the number.", listOf("391")),
    Probe("How many days are in a leap year? Only the number.", listOf("366")),
    Probe("Translate 'thank you' into French.", listOf("merci")),
    Probe("Is Kotlin statically typed? Answer yes or no.", listOf("yes")),
    Probe("Reply with only this JSON: {\"ok\": true}", listOf("\"ok\"", "true")),
    Probe("Which Android API runs deferrable background work that must survive a reboot? Two words or less.", listOf("workmanager")),
    Probe("Spell the word Android backwards, letters only.", listOf("diordna")),
    // Your 2 custom probes:
    Probe("Convert 'December 11, 2026' to YYYY-MM-DD format only.", listOf("2026-12-11")),
    Probe("Which HTTP status code means Not Found? Only the number.", listOf("404")),
    Probe("What is 'water' in Hindi (English letters)? One word.", listOf("pani"))
)

const val SPEED_PROMPT = "Explain in about 120 words how an Android app should handle a slow network."

data class Bench(
    val name: String,
    val fileMb: Long,
    val loadMs: Long,
    val ramMb: Int,
    val passed: Int,
    val total: Int,
    val tokensPerSecond: Double,
    val backend: String,
    val failures: List<String> = emptyList(),
)

fun pssMb(): Int = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss / 1024

suspend fun bench(
    context: Context,
    file: File,
    onProgress: (String) -> Unit = {}
): Bench {
    val llm = LocalLlm(context)
    val before = pssMb()
    onProgress("Benching ${file.name}… loading model")
    val loadMs = llm.load(file)
    val ramMb = (pssMb() - before).coerceAtLeast(0)
    try {
        var passed = 0
        val failures = mutableListOf<String>()
        PROBES.forEachIndexed { index, probe ->
            onProgress("Benching ${file.name}… probe ${index + 1} of ${PROBES.size}")
            llm.newChat(GREEDY)
            val answer = StringBuilder()
            llm.sendMeasured(probe.question) { answer.append(it) }
            val reply = answer.toString().trim()
            if (probe.mustContain.all { reply.contains(it, ignoreCase = true) }) {
                passed++
            } else {
                failures += "P${index + 1}: ${probe.question}\n  Got: \"$reply\""
            }
        }
        val speeds = List(3) { runIndex ->
            onProgress("Benching ${file.name}… speed run ${runIndex + 1} of 3")
            llm.newChat(GREEDY)
            llm.sendMeasured(SPEED_PROMPT) {}.tokensPerSecond
        }.sorted()

        return Bench(
            name = file.name,
            fileMb = file.length() / 1_000_000,
            loadMs = loadMs,
            ramMb = ramMb,
            passed = passed,
            total = PROBES.size,
            tokensPerSecond = speeds[1],
            backend = llm.backend,
            failures = failures
        )
    } finally {
        llm.close()
    }
}