package com.ai1.viewmodel

sealed interface InterviewScreenState {
    data object Setup : InterviewScreenState
    data object InProgress : InterviewScreenState
    data object Scorecard : InterviewScreenState
}

enum class MessageSender { INTERVIEWER, USER }

data class InterviewMessage(
    val sender: MessageSender,
    val text: String
)

data class ScorecardResult(
    val score: Int?,
    val strongest: String?,
    val weakest: String?,
    val studyNext: String?,
    val rawText: String,
    val inputTokens: Int
)

data class InterviewUiState(
    val currentScreen: InterviewScreenState = InterviewScreenState.Setup,
    val selectedTopic: String = "Compose",
    val selectedLevel: String = "Senior",
    val currentQuestionIndex: Int = 1, // 1 to 5
    val messages: List<InterviewMessage> = emptyList(),
    val typedAnswer: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val totalTokens: Int = 0,
    val totalCostUsd: Double = 0.0,
    val requestTokenHistory: List<Int> = emptyList(),
    val fullScorecard: ScorecardResult? = null,
    val shortScorecard: ScorecardResult? = null
)