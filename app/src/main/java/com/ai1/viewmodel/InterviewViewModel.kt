package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.Interview
import com.ai1.models.Memory
import com.ai1.models.isOnline
import com.ai1.models.modelFor
import com.ai1.models.toAiError
import com.ai1.models.usage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class InterviewViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(InterviewUiState())
    val uiState: StateFlow<InterviewUiState> = _uiState.asStateFlow()

    private var currentInterview: Interview? = null

    fun onTopicSelected(topic: String) {
        _uiState.update { it.copy(selectedTopic = topic) }
    }

    fun onLevelSelected(level: String) {
        _uiState.update { it.copy(selectedLevel = level) }
    }

    fun onAnswerChange(text: String) {
        _uiState.update { it.copy(typedAnswer = text) }
    }

    fun startInterview() {
        if (!getApplication<Application>().isOnline()) {
            _uiState.update { it.copy(errorMessage = "No internet. Connect and tap Retry.") }
            return
        }

        val topic = _uiState.value.selectedTopic
        val level = _uiState.value.selectedLevel

        val model = modelFor(topic, level)
        val interview = Interview(model)
        currentInterview = interview

        _uiState.update {
            it.copy(
                currentScreen = InterviewScreenState.InProgress,
                currentQuestionIndex = 1,
                messages = emptyList(),
                typedAnswer = "",
                isLoading = true,
                errorMessage = null,
                totalTokens = 0,
                totalCostUsd = 0.0,
                requestTokenHistory = emptyList(),
                fullScorecard = null,
                shortScorecard = null
            )
        }

        viewModelScope.launch {
            try {
                val startPrompt = "I'm ready. Ask question 1."
                val response = interview.ask(startPrompt, Memory.FULL)
                interview.remember(startPrompt, response)

                val replyText = response.text ?: "Could you tell me about your background with $topic?"
                val usage = response.usage()

                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        messages = listOf(InterviewMessage(MessageSender.INTERVIEWER, replyText)),
                        totalTokens = usage.input + usage.output,
                        totalCostUsd = usage.usd,
                        requestTokenHistory = listOf(usage.input)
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
            }
        }
    }

    fun submitAnswer() {
        val answer = _uiState.value.typedAnswer.trim()
        val interview = currentInterview
        if (answer.isEmpty() || _uiState.value.isLoading || interview == null) return

        if (!getApplication<Application>().isOnline()) {
            _uiState.update { it.copy(errorMessage = "No internet. Connect and tap Retry.") }
            return
        }

        val questionNum = _uiState.value.currentQuestionIndex
        val formattedMessage = "Answer $questionNum of 5: $answer"

        // Keep typedAnswer in case of error, append user message to chat UI
        _uiState.update { state ->
            state.copy(
                isLoading = true,
                errorMessage = null,
                messages = state.messages + InterviewMessage(MessageSender.USER, answer)
            )
        }

        viewModelScope.launch {
            try {
                if (questionNum < 5) {
                    val response = interview.ask(formattedMessage, Memory.FULL)
                    interview.remember(formattedMessage, response)

                    val replyText = response.text ?: "Let's move to the next question."
                    val usage = response.usage()

                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            typedAnswer = "",
                            currentQuestionIndex = questionNum + 1,
                            messages = state.messages + InterviewMessage(MessageSender.INTERVIEWER, replyText),
                            totalTokens = state.totalTokens + usage.input + usage.output,
                            totalCostUsd = state.totalCostUsd + usage.usd,
                            requestTokenHistory = state.requestTokenHistory + usage.input
                        )
                    }
                } else {
                    // Turn 5: Ask FULL and LAST_3 concurrently. Do NOT remember either.
                    val fullDeferred = async { interview.ask(formattedMessage, Memory.FULL) }
                    val shortDeferred = async { interview.ask(formattedMessage, Memory.LAST_3) }

                    val fullResponse = fullDeferred.await()
                    val shortResponse = shortDeferred.await()

                    val fullUsage = fullResponse.usage()
                    val shortUsage = shortResponse.usage()

                    val fullParsed = parseScorecard(fullResponse.text.orEmpty(), fullUsage.input)
                    val shortParsed = parseScorecard(shortResponse.text.orEmpty(), shortUsage.input)

                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            typedAnswer = "",
                            currentScreen = InterviewScreenState.Scorecard,
                            totalTokens = state.totalTokens + fullUsage.input + fullUsage.output,
                            totalCostUsd = state.totalCostUsd + fullUsage.usd,
                            requestTokenHistory = state.requestTokenHistory + fullUsage.input,
                            fullScorecard = fullParsed,
                            shortScorecard = shortParsed
                        )
                    }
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
            }
        }
    }

    fun retryLastAction() {
        if (_uiState.value.messages.isEmpty()) {
            startInterview()
        } else {
            submitAnswer()
        }
    }

    fun resetToSetup() {
        currentInterview = null
        _uiState.update {
            InterviewUiState(
                selectedTopic = it.selectedTopic,
                selectedLevel = it.selectedLevel
            )
        }
    }

    private fun parseScorecard(text: String, inputTokens: Int): ScorecardResult {
        var score: Int? = null
        var strongest: String? = null
        var weakest: String? = null
        var studyNext: String? = null

        for (line in text.lines()) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("Score:", ignoreCase = true) -> {
                    score = Regex("""\b(10|[0-9])\b""")
                        .find(trimmed.substringAfter(":"))
                        ?.value?.toIntOrNull()
                }
                trimmed.startsWith("Strongest:", ignoreCase = true) -> {
                    strongest = trimmed.substringAfter(":").trim().ifEmpty { null }
                }
                trimmed.startsWith("Weakest:", ignoreCase = true) -> {
                    weakest = trimmed.substringAfter(":").trim().ifEmpty { null }
                }
                trimmed.startsWith("Study next:", ignoreCase = true) -> {
                    studyNext = trimmed.substringAfter(":").trim().ifEmpty { null }
                }
            }
        }

        return ScorecardResult(
            score = score,
            strongest = strongest,
            weakest = weakest,
            studyNext = studyNext,
            rawText = text,
            inputTokens = inputTokens
        )
    }
}