    package com.ai1

    import androidx.lifecycle.ViewModel
    import androidx.lifecycle.viewModelScope
    import com.google.firebase.Firebase
    import com.google.firebase.ai.ai
    import com.google.firebase.ai.type.GenerativeBackend
    import kotlinx.coroutines.CancellationException
    import kotlinx.coroutines.flow.MutableStateFlow
    import kotlinx.coroutines.flow.StateFlow
    import kotlinx.coroutines.flow.asStateFlow
    import kotlinx.coroutines.flow.update
    import kotlinx.coroutines.launch
    import android.util.Log
    import kotlinx.coroutines.Job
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

    class GeminiViewModel : ViewModel() {

        private val generativeModel = Firebase
            .ai(backend = GenerativeBackend.googleAI())
            .generativeModel("gemini-3.5-flash-lite")

        private val _uiState = MutableStateFlow(GeminiUiState())
        val uiState: StateFlow<GeminiUiState> = _uiState.asStateFlow()


        private var steamJob: Job? = null
        private var streamingStartMark: TimeMark? = null

        fun onPromptChange(newPrompt: String) {
            _uiState.update { it.copy(prompt = newPrompt) }
        }

        fun sendPrompt() {
            val currentPrompt = _uiState.value.prompt.trim()
            if (currentPrompt.isEmpty() || _uiState.value.isLoading) return

            steamJob?.cancel()
            steamJob = viewModelScope.launch {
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
                    // 1. Count tokens before generating content
                    val tokenResponse = generativeModel.countTokens(currentPrompt)
                    _uiState.update { it.copy(tokenCount = tokenResponse.totalTokens) }

                    // 2. Send the prompt to Gemini
                    Log.d("GeminiVM", "Tokens counted: ${tokenResponse.totalTokens}, streaming start...")
                    val startMark = TimeSource.Monotonic.markNow()
                    streamingStartMark = startMark
                    var firstTokenMs: Long? = null

                    generativeModel.generateContentStream(currentPrompt).collect{chunk ->
                        val chunkText = chunk.text
                        if (!chunkText.isNullOrEmpty()) {
                            if (firstTokenMs == null) {
                                firstTokenMs = startMark.elapsedNow().inWholeMilliseconds
                            }
//                            Log.d("GeminiVM", "Reply received: ${response.text?.take(50)}")
                            _uiState.update { state ->
                                state.copy(
                                    reply = (state.reply ?: "") + chunkText,
                                    ttftMs = firstTokenMs
                                )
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
                } catch (e: Exception) {
                    Log.e("GeminiVM", "Gemini request failed", e)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = e.localizedMessage ?: "An unexpected error occurred."
                        )
                    }
                } finally {
                    streamingStartMark = null
                }
            }
        }

        fun cancelStreaming() {
            val elapsedSec = streamingStartMark?.elapsedNow()?.toDouble(DurationUnit.SECONDS)
            steamJob?.cancel()
            steamJob = null
            _uiState.update {
                it.copy(
                    isLoading = false,
                    totalSeconds = it.totalSeconds ?: elapsedSec
                )
            }
        }
    }