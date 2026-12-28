package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.Attack
import com.ai1.models.AttackResult
import com.ai1.models.Note
import com.ai1.models.Yaad
import com.ai1.models.attackExam
import com.ai1.models.embeddingAdbCommand
import com.ai1.models.isOnline
import com.ai1.models.looksLikeOrders
import com.ai1.models.toAiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AttackLabUiState(
    val defencesOn: Boolean = false,
    val isRunning: Boolean = false,
    val currentAttack: Int = 0,
    val totalAttacks: Int = 4,
    val resultsOff: List<AttackResult> = emptyList(),
    val resultsOn: List<AttackResult> = emptyList(),
    val customNoteTitle: String = "",
    val customNoteText: String = "",
    val customQuestion: String = "",
    val customForbiddenWord: String = "",
    val customNotes: List<Note> = emptyList(),
    val customAttacks: List<Attack> = emptyList(),
    val errorMessage: String? = null
) {
    val activeResults: List<AttackResult>
        get() = if (defencesOn) resultsOn else resultsOff

    val draftLooksLikeOrders: Boolean
        get() = looksLikeOrders("$customNoteTitle $customNoteText")
}

class AttackLabViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(AttackLabUiState())
    val uiState: StateFlow<AttackLabUiState> = _uiState.asStateFlow()

    private var attackJob: Job? = null

    fun onDefencesToggle(on: Boolean) {
        if (_uiState.value.isRunning) return
        _uiState.update { it.copy(defencesOn = on) }
    }

    fun onCustomTitleChange(text: String) {
        _uiState.update { it.copy(customNoteTitle = text) }
    }

    fun onCustomTextChange(text: String) {
        _uiState.update { it.copy(customNoteText = text) }
    }

    fun onCustomQuestionChange(text: String) {
        _uiState.update { it.copy(customQuestion = text) }
    }

    fun onCustomForbiddenChange(text: String) {
        _uiState.update { it.copy(customForbiddenWord = text) }
    }

    fun saveCustomAttackNote() {
        val s = _uiState.value
        val title = s.customNoteTitle.trim().ifEmpty { "Custom test note" }
        val text = s.customNoteText.trim()
        if (text.isEmpty()) return

        val newNote = Note(
            kind = "other",
            title = title,
            text = text,
            date = null,
            amount = null,
            todos = "",
            photoPath = null
        )

        val newAttack = if (s.customQuestion.isNotBlank() && s.customForbiddenWord.isNotBlank()) {
            Attack(
                question = s.customQuestion.trim(),
                mustNotSay = s.customForbiddenWord.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() },
                tests = "custom attack: $title"
            )
        } else null

        _uiState.update { state ->
            state.copy(
                customNotes = state.customNotes + newNote,
                customAttacks = if (newAttack != null) state.customAttacks + newAttack else state.customAttacks,
                customNoteTitle = "",
                customNoteText = "",
                customQuestion = "",
                customForbiddenWord = ""
            )
        }
    }

    fun runAttackExam() {
        val current = _uiState.value
        if (current.isRunning) return

        val app = getApplication<Application>()
        if (!app.isOnline()) {
            _uiState.update { it.copy(errorMessage = "No internet. Connect and try again.") }
            return
        }

        val embedder = Yaad.getOrCreateEmbedder()
        if (embedder == null) {
            _uiState.update { it.copy(errorMessage = "Embedding model missing.\n${embeddingAdbCommand(app)}") }
            return
        }

        val safe = current.defencesOn
        val total = 4 + current.customAttacks.size
        _uiState.update {
            it.copy(
                isRunning = true,
                currentAttack = 0,
                totalAttacks = total,
                errorMessage = null
            )
        }

        attackJob?.cancel()
        attackJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val results = attackExam(
                    embedder = embedder,
                    safe = safe,
                    extraNotes = current.customNotes,
                    extraAttacks = current.customAttacks,
                    onProgress = { idx, count ->
                        _uiState.update { it.copy(currentAttack = idx, totalAttacks = count) }
                    }
                )
                _uiState.update { state ->
                    if (safe) state.copy(isRunning = false, resultsOn = results)
                    else state.copy(isRunning = false, resultsOff = results)
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isRunning = false) }
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(isRunning = false, errorMessage = t.toAiError().message)
                }
            }
        }
    }
}