package com.ai1.models

import com.ai1.viewmodel.InterviewMessage
import com.ai1.viewmodel.InterviewScreenState
import com.ai1.viewmodel.InterviewUiState
import com.ai1.viewmodel.MessageSender
import com.ai1.viewmodel.ScorecardResult

object FakeInterview {
    val sampleState = InterviewUiState(
        currentScreen = InterviewScreenState.InProgress,
        selectedTopic = "Compose",
        selectedLevel = "Senior",
        currentQuestionIndex = 3,
        totalTokens = 1240,
        totalCostUsd = 0.0009,
        requestTokenHistory = listOf(350, 420, 470),
        messages = listOf(
            InterviewMessage(
                MessageSender.INTERVIEWER,
                "How do you keep state when the screen rotates?"
            ),
            InterviewMessage(
                MessageSender.USER,
                "I'd use rememberSaveable for UI state, and a ViewModel for the rest."
            ),
            InterviewMessage(
                MessageSender.INTERVIEWER,
                "You said a ViewModel. What happens to it if the system kills your app?"
            ),
            InterviewMessage(
                MessageSender.USER,
                "It's lost, so I'd save the ID in SavedStateHandle."
            )
        )
    )

    val sampleScorecardState = InterviewUiState(
        currentScreen = InterviewScreenState.Scorecard,
        selectedTopic = "Compose",
        selectedLevel = "Senior",
        fullScorecard = ScorecardResult(
            score = 7,
            strongest = "Answer 1: clear on state",
            weakest = "Answer 4: vague on keys",
            studyNext = "Side effects in Compose",
            rawText = "",
            inputTokens = 1200
        ),
        shortScorecard = ScorecardResult(
            score = 6,
            strongest = "Answer 3: good on coroutines",
            weakest = "Answer 5: missed cleanup",
            studyNext = "Side effects in Compose",
            rawText = "",
            inputTokens = 800
        )
    )
}