package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.MyApp
import com.ai1.models.dot
import com.ai1.models.embeddingAdbCommand
import com.ai1.models.findEmbeddingModelFile
import com.ai1.models.testPairs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ComparedPair(
    val id: Long = System.nanoTime(),
    val textA: String,
    val textB: String,
    val score: Float,
    val sameMeaning: Boolean
)

data class MeaningLabUiState(
    val textA: String = "",
    val textB: String = "",
    val latestScore: Float? = null,
    val history: List<ComparedPair> = emptyList(),
    val isLoading: Boolean = false,
    val isModelMissing: Boolean = false,
    val adbCommand: String = "",
    val errorMessage: String? = null
) {
    val lowestSame: Float?
        get() = history.filter { it.sameMeaning }.minOfOrNull { it.score }

    val highestDifferent: Float?
        get() = history.filterNot { it.sameMeaning }.maxOfOrNull { it.score }
}

class MeaningLabViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MeaningLabUiState())
    val uiState: StateFlow<MeaningLabUiState> = _uiState.asStateFlow()

    init {
        checkModel()
    }

    fun checkModel() {
        val app = getApplication<Application>()
        val missing = findEmbeddingModelFile(app) == null
        _uiState.update {
            it.copy(
                isModelMissing = missing,
                adbCommand = embeddingAdbCommand(app)
            )
        }
    }

    fun onTextAChange(value: String) {
        _uiState.update { it.copy(textA = value) }
    }

    fun onTextBChange(value: String) {
        _uiState.update { it.copy(textB = value) }
    }

    fun compare() {
        val a = _uiState.value.textA.trim()
        val b = _uiState.value.textB.trim()
        if (a.isEmpty() || b.isEmpty() || _uiState.value.isLoading) return

        val app = getApplication<MyApp>()
        val embedder = app.getOrCreateEmbedder()
        if (embedder == null) {
            checkModel()
            return
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null, isModelMissing = false) }
        viewModelScope.launch {
            try {
                val vecA = embedder.forSimilarity(a)
                val vecB = embedder.forSimilarity(b)
                val score = dot(vecA, vecB)

                val entry = ComparedPair(
                    textA = a,
                    textB = b,
                    score = score,
                    sameMeaning = score >= 0.5f
                )

                _uiState.update { state ->
                    val updated = (state.history + entry).sortedByDescending { it.score }
                    state.copy(
                        latestScore = score,
                        history = updated,
                        isLoading = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = t.localizedMessage ?: "Failed to compute similarity."
                    )
                }
            }
        }
    }

    fun runBuiltInPairs() {
        if (_uiState.value.isLoading) return
        val app = getApplication<MyApp>()
        val embedder = app.getOrCreateEmbedder()
        if (embedder == null) {
            checkModel()
            return
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null, isModelMissing = false) }
        viewModelScope.launch {
            try {
                val newEntries = testPairs.map { pair ->
                    val score = dot(
                        embedder.forSimilarity(pair.a),
                        embedder.forSimilarity(pair.b)
                    )
                    ComparedPair(
                        textA = pair.a,
                        textB = pair.b,
                        score = score,
                        sameMeaning = pair.same
                    )
                }
                _uiState.update { state ->
                    val merged = (state.history + newEntries).sortedByDescending { it.score }
                    state.copy(
                        history = merged,
                        latestScore = newEntries.firstOrNull()?.score,
                        isLoading = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = t.localizedMessage ?: "Failed to score test pairs."
                    )
                }
            }
        }
    }

    fun toggleSameMeaning(id: Long, same: Boolean) {
        _uiState.update { state ->
            state.copy(
                history = state.history.map { item ->
                    if (item.id == id) item.copy(sameMeaning = same) else item
                }
            )
        }
    }
}