package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.createSafeModel
import com.ai1.models.isOnline
import com.ai1.models.toAiError
import com.ai1.models.withRetry
import com.ai1.models.withRetryStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.DurationUnit
import kotlin.time.TimeMark
import kotlin.time.TimeSource

data class GeminiUiState(
    val prompt: String = "",
    val reply: String? = null,
    val tokenCount: Int? = null,
    val ttftMs: Long? = null,
    val totalSeconds: Double? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class GeminiViewModel(application: Application) : AndroidViewModel(application) {

    private val generativeModel = createSafeModel("gemini-3.5-flash-lite")

    private val _uiState = MutableStateFlow(GeminiUiState())
    val uiState: StateFlow<GeminiUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null
    private var streamStartMark: TimeMark? = null

    fun onPromptChange(newPrompt: String) {
        _uiState.update { it.copy(prompt = newPrompt) }
    }

    fun sendPrompt() {
        val currentPrompt = _uiState.value.prompt.trim()
        if (currentPrompt.isEmpty() || _uiState.value.isLoading) return

        if (!getApplication<Application>().isOnline()) {
            _uiState.update { it.copy(errorMessage = "No internet. Connect and tap Retry.") }
            return
        }

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    reply = null,
                    tokenCount = null,
                    ttftMs = null,
                    totalSeconds = null
                )
            }

            try {
                // 1. Count tokens with retry
                val tokenResponse = withRetry { generativeModel.countTokens(currentPrompt) }
                _uiState.update { it.copy(tokenCount = tokenResponse.totalTokens) }

                val startMark = TimeSource.Monotonic.markNow()
                streamStartMark = startMark
                var firstTokenMs: Long? = null

                // 2. Stream with retry if no tokens arrived yet
                withRetryStream { onFirstToken ->
                    generativeModel.generateContentStream(currentPrompt).collect { chunk ->
                        val chunkText = chunk.text
                        if (!chunkText.isNullOrEmpty()) {
                            onFirstToken()
                            if (firstTokenMs == null) {
                                firstTokenMs = startMark.elapsedNow().inWholeMilliseconds
                            }
                            _uiState.update { state ->
                                state.copy(
                                    reply = (state.reply ?: "") + chunkText,
                                    ttftMs = firstTokenMs
                                )
                            }
                        }
                    }
                }

                val totalSec = startMark.elapsedNow().toDouble(DurationUnit.SECONDS)
                _uiState.update { state ->
                    state.copy(
                        reply = state.reply ?: "No response text received.",
                        totalSeconds = totalSec,
                        isLoading = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.toAiError().message
                    )
                }
            } finally {
                streamStartMark = null
            }
        }
    }

    fun cancelStreaming() {
        val elapsedSec = streamStartMark?.elapsedNow()?.toDouble(DurationUnit.SECONDS)
        streamJob?.cancel()
        streamJob = null
        _uiState.update {
            it.copy(
                isLoading = false,
                totalSeconds = it.totalSeconds ?: elapsedSec
            )
        }
    }
}