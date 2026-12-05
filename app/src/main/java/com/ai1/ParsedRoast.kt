package com.ai1

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.ai.GenerativeModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ParsedRoast(
    val roast: String,
    val fix: String,
    val score: Int
)

data class RoastUiState(
    val codeInput: String = "",
    val submittedCode: String = "",
    val selectedStyle: Style = Style.EXAMPLES,
    val rawReply: String = "",
    val parsedRoast: ParsedRoast? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class RoastViewModel : ViewModel() {

    private val models: Map<Style, GenerativeModel> =
        Style.entries.associateWith { style -> modelFor(style) }

    private val _uiState = MutableStateFlow(RoastUiState())
    val uiState: StateFlow<RoastUiState> = _uiState.asStateFlow()

    private var roastJob: Job? = null

    fun onCodeChange(newCode: String) {
        _uiState.update { it.copy(codeInput = newCode) }
    }

    fun onStyleSelected(style: Style) {
        _uiState.update { it.copy(selectedStyle = style) }
    }

    fun roastCode() {
        val code = _uiState.value.codeInput.trim()
        if (code.isEmpty() || _uiState.value.isLoading) return

        val model = models.getValue(_uiState.value.selectedStyle)

        roastJob?.cancel()
        roastJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    submittedCode = code,
                    rawReply = "",
                    parsedRoast = null,
                    isLoading = true,
                    errorMessage = null
                )
            }

            try {
                model.generateContentStream(code).collect { chunk ->
                    val chunkText = chunk.text
                    if (!chunkText.isNullOrEmpty()) {
                        _uiState.update { state ->
                            val updatedReply = state.rawReply + chunkText
                            state.copy(
                                rawReply = updatedReply,
                                parsedRoast = parseRoastReply(updatedReply)
                            )
                        }
                    }
                }

                _uiState.update { state ->
                    val finalReply = state.rawReply.ifBlank { "No response received." }
                    state.copy(
                        rawReply = finalReply,
                        parsedRoast = parseRoastReply(finalReply),
                        isLoading = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to roast code."
                    )
                }
            }
        }
    }

    private fun parseRoastReply(text: String): ParsedRoast? {
        var currentSection = ""
        val roastLines = mutableListOf<String>()
        val fixLines = mutableListOf<String>()
        val scoreLines = mutableListOf<String>()

        for (line in text.lines()) {
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("Roast:", ignoreCase = true) -> {
                    currentSection = "ROAST"
                    val content = trimmed.substringAfter(":").trim()
                    if (content.isNotEmpty()) roastLines += content
                }
                trimmed.startsWith("Fix:", ignoreCase = true) -> {
                    currentSection = "FIX"
                    val content = trimmed.substringAfter(":").trimStart()
                    if (content.isNotEmpty()) fixLines += content
                }
                trimmed.startsWith("Score:", ignoreCase = true) -> {
                    currentSection = "SCORE"
                    val content = trimmed.substringAfter(":").trim()
                    if (content.isNotEmpty()) scoreLines += content
                }
                else -> {
                    when (currentSection) {
                        "ROAST" -> roastLines += line
                        "FIX" -> fixLines += line
                        "SCORE" -> scoreLines += line
                    }
                }
            }
        }

        val roast = roastLines.joinToString("\n").trim()
        val fix = cleanCodeFences(fixLines.joinToString("\n").trim())
        val scoreText = scoreLines.joinToString(" ")
        val score = Regex("""\b(10|[0-9])\b""").find(scoreText)?.value?.toIntOrNull()

        if (roast.isEmpty() || fix.isEmpty() || score == null) return null
        return ParsedRoast(roast = roast, fix = fix, score = score.coerceIn(0, 10))
    }

    private fun cleanCodeFences(code: String): String {
        val lines = code.lines().toMutableList()
        if (lines.firstOrNull()?.trimStart()?.startsWith("```") == true) {
            lines.removeAt(0)
        }
        if (lines.lastOrNull()?.trim() == "```") {
            lines.removeAt(lines.lastIndex)
        }
        return lines.joinToString("\n").trim()
    }
}