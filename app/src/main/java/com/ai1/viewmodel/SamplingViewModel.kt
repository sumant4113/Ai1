package com.ai1.viewmodel

import androidx.lifecycle.ViewModel
import com.ai1.models.pick
import com.ai1.models.probabilities
import com.ai1.models.scores
import com.ai1.models.shortlist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class WordBarItem(
    val word: String,
    val probability: Double,
    val isIncluded: Boolean
)

data class SamplingUiState(
    val temperature: Float = 1.0f,
    val topK: Int = 6,
    val topP: Float = 1.0f,
    val bars: List<WordBarItem> = emptyList(),
    val pickCounts: Map<String, Int> = emptyMap()
)

class SamplingViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SamplingUiState())
    val uiState: StateFlow<SamplingUiState> = _uiState.asStateFlow()

    init {
        recomputeBars()
    }

    fun onTemperatureChange(value: Float) {
        _uiState.update { it.copy(temperature = value, pickCounts = emptyMap()) }
        recomputeBars()
    }

    fun onTopKChange(value: Int) {
        _uiState.update { it.copy(topK = value.coerceIn(1, 6), pickCounts = emptyMap()) }
        recomputeBars()
    }

    fun onTopPChange(value: Float) {
        _uiState.update { it.copy(topP = value, pickCounts = emptyMap()) }
        recomputeBars()
    }

    fun pickTwentyWords() {
        val current = _uiState.value
        val probs = probabilities(scores, current.temperature.toDouble())
        val shortlisted = shortlist(probs, current.topK, current.topP.toDouble())

        val counts = linkedMapOf<String, Int>()
        repeat(20) {
            val word = pick(shortlisted)
            counts[word] = (counts[word] ?: 0) + 1
        }

        val sortedCounts = counts.entries
            .sortedByDescending { it.value }
            .associate { it.key to it.value }

        _uiState.update { it.copy(pickCounts = sortedCounts) }
    }

    private fun recomputeBars() {
        val current = _uiState.value
        val allProbs = probabilities(scores, current.temperature.toDouble())
        val keptWords = shortlist(allProbs, current.topK, current.topP.toDouble())
            .map { it.first }
            .toSet()

        val barItems = allProbs.map { (word, prob) ->
            WordBarItem(
                word = word,
                probability = prob,
                isIncluded = word in keptWords
            )
        }

        _uiState.update { it.copy(bars = barItems) }
    }
}