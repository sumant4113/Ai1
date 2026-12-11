package com.ai1.models

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.mlkit.genai.common.GenAiException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

sealed interface Route {
    data object OnDevice : Route
    data class Cloud(val why: String) : Route
    data class Blocked(val why: String) : Route
}

fun estimateTokens(text: String) = text.length / 4

fun chooseRoute(text: String, nanoReady: Boolean, cloudAllowed: Boolean): Route {
    if (text.length < 400) return Route.Blocked("Too short. Paste at least a few paragraphs (400+ characters).")
    val why = when {
        !nanoReady -> "Gemini Nano isn't available on this phone"
        estimateTokens(text) > 3_500 -> "Too long for on-device (limit about 4,000 tokens)"
        else -> return Route.OnDevice
    }
    return if (cloudAllowed) Route.Cloud(why) else Route.Blocked("$why, and the cloud is off.")
}

sealed interface Event {
    data class Source(val label: String) : Event
    data class Piece(val text: String) : Event
    data object Reset : Event
}

fun fallbackReason(e: GenAiException): String? {
    val message = e.message.orEmpty().lowercase()
    return when {
        message.contains("background") -> null
        e.errorCode == GenAiException.ErrorCode.BUSY -> "Gemini Nano was busy"
        e.errorCode == GenAiException.ErrorCode.REQUEST_TOO_LARGE -> "Too long for on-device"
        message.contains("battery") || message.contains("quota") -> "On-device quota used up"
        else -> "On-device error ${e.errorCode}"
    }
}

private val cloudModel by lazy {
    Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel("gemini-3.5-flash-lite")
}

fun summarizeInCloud(text: String): Flow<String> =
    cloudModel.generateContentStream(
        "Summarise this in up to three short bullets. Start each bullet with \"* \". " +
            "Use only facts from the text.\n\n" + text
    ).map { it.text.orEmpty() }

fun summarizeWithFallback(
    text: String,
    nano: NanoSummarizer,
    cloudAllowed: Boolean
): Flow<Event> = flow {
    emit(Event.Source("On this phone · Gemini Nano"))
    try {
        nano.summarize(text).collect { emit(Event.Piece(it)) }
    } catch (e: GenAiException) {
        val why = fallbackReason(e)
        if (why == null || !cloudAllowed) throw e
        emit(Event.Reset)
        emit(Event.Source("Cloud · $why"))
        summarizeInCloud(text).collect { emit(Event.Piece(it)) }
    }
}