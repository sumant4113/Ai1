package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.NotesAnswer
import com.ai1.models.OverBudget
import com.ai1.models.Yaad
import com.ai1.models.askNotesCheaply
import com.ai1.models.isOnline
import com.ai1.models.toAiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AskTurn(
    val id: Long = System.nanoTime(),
    val question: String,
    val answer: NotesAnswer
)

sealed interface AskStageState {
    data object Idle : AskStageState
    data class Working(val stage: String) : AskStageState
    data class Error(val question: String, val reason: String) : AskStageState
}

data class AskUiState(
    val input: String = "",
    val stageState: AskStageState = AskStageState.Idle,
    val turns: List<AskTurn> = emptyList()
)

class AskViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(AskUiState())
    val uiState: StateFlow<AskUiState> = _uiState.asStateFlow()

    private var askJob: Job? = null

    fun onInputChange(text: String) {
        _uiState.update { it.copy(input = text) }
    }

    fun send(overrideQuestion: String? = null) {
        val question = (overrideQuestion ?: _uiState.value.input).trim()
        if (question.isEmpty() || _uiState.value.stageState is AskStageState.Working) return

        val app = getApplication<Application>()
        _uiState.update {
            it.copy(
                input = if (overrideQuestion != null) it.input else "",
                stageState = AskStageState.Working("Searching your notes…")
            )
        }

        askJob?.cancel()
        askJob = viewModelScope.launch {
            try {
                val result = askNotesCheaply(
                    question = question,
                    cache = Yaad.answerCache,
                    meter = Yaad.costMeter,
                    onStage = { stage ->
                        _uiState.update { it.copy(stageState = AskStageState.Working(stage)) }
                    },
                    checkOnline = { app.isOnline() }
                )
/*
                val result = askNotes(
                    question = question,
                    onStage = { stage ->
                        _uiState.update { it.copy(stageState = AskStageState.Working(stage)) }
                    },
                    checkOnline = { app.isOnline() }
                )
*/

                _uiState.update { state ->
                    state.copy(
                        stageState = AskStageState.Idle,
                        turns = state.turns + AskTurn(question = question, answer = result)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val reason = if (t is OverBudget) {
                    t.message ?: "You've used today's AI budget. It resets tomorrow."
                } else {
                    t.toAiError().message
                }
                _uiState.update {
                    it.copy(
                        input = question,
                        stageState = AskStageState.Error(question, reason)
                    )
                }
            }
        }
    }
}