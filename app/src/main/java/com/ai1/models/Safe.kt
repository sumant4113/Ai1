package com.ai1.models

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ServiceDisabledException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.random.Random

sealed interface AiError {
    val message: String
    val retry: Boolean
}
data class Temporary(override val message: String) : AiError { override val retry = true }
data class Permanent(override val message: String) : AiError { override val retry = false }

fun Throwable.toAiError(): AiError = when {
    this is java.io.IOException || cause is java.io.IOException ->
        Temporary("No internet. Connect and tap Retry.")
    this is QuotaExceededException -> Temporary("Too many people are using this right now. Trying again…")
    this is ServerException -> Temporary("The AI is busy. Trying again…")
    this is RequestTimeoutException -> Temporary("This is taking too long. Check your internet.")
    this is PromptBlockedException -> Permanent("That request was blocked. Try different words.")
    this is ResponseStoppedException -> Permanent("The AI stopped before finishing. Try again.")
    this is InvalidAPIKeyException || this is ServiceDisabledException ->
        Permanent("The app isn't set up correctly. Please update it.")
    else -> Permanent("Something went wrong. Tap Retry.")
}




fun Context.isOnline(): Boolean {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val net = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(net) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

suspend fun <T> withRetry(times: Int = 3, block: suspend () -> T): T {
    var wait = 1_000L
    repeat(times - 1) {
        try {
            return block()
        } catch (e: Throwable) {
            if (e is CancellationException || !e.toAiError().retry) throw e
            delay(wait + Random.nextLong(250))
            wait *= 2
        }
    }
    return block()
}

/**
 * Retries streaming calls only if no tokens/text were emitted yet.
 */
suspend fun withRetryStream(
    times: Int = 3,
    block: suspend (onFirstToken: () -> Unit) -> Unit
) {
    var wait = 1_000L
    var hasEmitted = false
    repeat(times - 1) {
        try {
            block { hasEmitted = true }
            return
        } catch (e: Throwable) {
            if (hasEmitted || e is CancellationException || !e.toAiError().retry) throw e
            delay(wait + Random.nextLong(250))
            wait *= 2
        }
    }
    block { hasEmitted = true }
}

fun createSafeModel(
    modelName: String = "gemini-3.5-flash-lite",
    systemInstruction: Content? = null
): GenerativeModel = Firebase
    .ai(backend = GenerativeBackend.googleAI())
    .generativeModel(
        modelName = modelName,
        systemInstruction = systemInstruction,
        requestOptions = RequestOptions(timeoutInMillis = 30_000)
    )