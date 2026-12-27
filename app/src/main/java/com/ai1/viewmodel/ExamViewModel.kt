package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.Agreement
import com.ai1.models.ExamHistory
import com.ai1.models.Final
import com.ai1.models.Graded
import com.ai1.models.HistoryRunPoint
import com.ai1.models.MIN_SCORE
import com.ai1.models.ReportCard
import com.ai1.models.TrapResult
import com.ai1.models.TwoGrades
import com.ai1.models.Yaad
import com.ai1.models.agreement
import com.ai1.models.createJudgeModel
import com.ai1.models.embeddingAdbCommand
import com.ai1.models.geminiJudge
import com.ai1.models.isOnline
import com.ai1.models.judgeExam
import com.ai1.models.runExam
import com.ai1.models.testTheJudge
import com.ai1.models.toAiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class JudgeUiState(
    val judgeModelName: String = "gemini-3.8-flash",
    val isTestingTraps: Boolean = false,
    val trapProgress: String? = null,
    val trapResults: List<TrapResult> = emptyList(),
    val sampleToGrade: List<Graded> = emptyList(),
    val humanGrades: Map<String, Boolean> = emptyMap(),
    val isJudgingExam: Boolean = false,
    val judgeProgress: String? = null,
    val agreement: Agreement? = null,
    val finalResults: List<Final> = emptyList(),
    val errorMessage: String? = null
) {
    val allSampleGraded: Boolean
        get() = sampleToGrade.isNotEmpty() && sampleToGrade.all { it.case.question in humanGrades }
}

data class ExamUiState(
    val labelInput: String = "baseline",
    val minScore: Float = MIN_SCORE,
    val topK: Int = 5,
    val isRunning: Boolean = false,
    val currentQuestion: Int = 0,
    val totalQuestions: Int = 20,
    val reportCard: ReportCard? = null,
    val lastResults: List<Graded> = emptyList(),
    val regressions: List<Graded> = emptyList(),
    val historyPoints: List<HistoryRunPoint> = emptyList(),
    val errorMessage: String? = null,
    val judgeState: JudgeUiState = JudgeUiState()
)

class ExamViewModel(application: Application) : AndroidViewModel(application) {

    private val historyFile = File(application.filesDir, "exam-history.jsonl")

    private val _uiState = MutableStateFlow(
        ExamUiState(historyPoints = ExamHistory(historyFile).allRuns())
    )
    val uiState: StateFlow<ExamUiState> = _uiState.asStateFlow()

    private var examJob: Job? = null
    private var judgeJob: Job? = null

    fun onLabelChange(text: String) {
        _uiState.update { it.copy(labelInput = text) }
    }

    fun onMinScoreChange(score: Float) {
        if (_uiState.value.isRunning) return
        _uiState.update { it.copy(minScore = score) }
    }

    fun onTopKChange(k: Int) {
        if (_uiState.value.isRunning) return
        _uiState.update { it.copy(topK = k) }
    }

    fun startExam() {
        val current = _uiState.value
        if (current.isRunning) return
        val label = current.labelInput.trim().ifEmpty { "run" }

        val app = getApplication<Application>()
        if (!app.isOnline()) {
            _uiState.update { it.copy(errorMessage = "No internet for Gemini. Connect and try again.") }
            return
        }

        val embedder = Yaad.getOrCreateEmbedder()
        if (embedder == null) {
            _uiState.update {
                it.copy(errorMessage = "Embedding model missing.\n${embeddingAdbCommand(app)}")
            }
            return
        }

        _uiState.update {
            it.copy(
                isRunning = true,
                currentQuestion = 0,
                errorMessage = null,
                regressions = emptyList()
            )
        }

        examJob?.cancel()
        examJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val output = runExam(
                    label = label,
                    embedder = embedder,
                    filesDir = app.filesDir,
                    minScore = current.minScore,
                    k = current.topK,
                    onQuestionProgress = { q, total ->
                        _uiState.update { it.copy(currentQuestion = q, totalQuestions = total) }
                    }
                )
                val sample = output.results.filter { it.answered }.take(10)
                    .ifEmpty { output.results.take(10) }

                _uiState.update { state ->
                    state.copy(
                        isRunning = false,
                        reportCard = output.card,
                        lastResults = output.results,
                        regressions = output.regressions,
                        historyPoints = ExamHistory(historyFile).allRuns(),
                        judgeState = state.judgeState.copy(
                            sampleToGrade = sample,
                            humanGrades = emptyMap(),
                            agreement = null,
                            finalResults = emptyList()
                        )
                    )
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

    // ---------------- Day 23: Judge Actions ----------------

    fun onJudgeModelSelected(modelName: String) {
        val j = _uiState.value.judgeState
        if (j.isTestingTraps || j.isJudgingExam) return
        _uiState.update {
            it.copy(judgeState = it.judgeState.copy(judgeModelName = modelName))
        }
    }

    fun runJudgeTraps() {
        val j = _uiState.value.judgeState
        if (j.isTestingTraps || j.isJudgingExam) return
        val app = getApplication<Application>()
        if (!app.isOnline()) {
            _uiState.update {
                it.copy(judgeState = it.judgeState.copy(errorMessage = "No internet. Connect and try again."))
            }
            return
        }

        _uiState.update {
            it.copy(
                judgeState = it.judgeState.copy(
                    isTestingTraps = true,
                    trapProgress = "Starting 7 traps…",
                    trapResults = emptyList(),
                    errorMessage = null
                )
            )
        }

        judgeJob?.cancel()
        judgeJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val judge = geminiJudge(model = createJudgeModel(j.judgeModelName))
                val results = testTheJudge(judge) { idx, total ->
                    _uiState.update {
                        it.copy(judgeState = it.judgeState.copy(trapProgress = "Trap $idx of $total"))
                    }
                }
                _uiState.update {
                    it.copy(
                        judgeState = it.judgeState.copy(
                            isTestingTraps = false,
                            trapProgress = null,
                            trapResults = results
                        )
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(judgeState = it.judgeState.copy(isTestingTraps = false)) }
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        judgeState = it.judgeState.copy(
                            isTestingTraps = false,
                            trapProgress = null,
                            errorMessage = t.toAiError().message
                        )
                    )
                }
            }
        }
    }

    fun setHumanGrade(question: String, passed: Boolean) {
        _uiState.update { state ->
            val updated = state.judgeState.humanGrades + (question to passed)
            state.copy(judgeState = state.judgeState.copy(humanGrades = updated))
        }
    }

    fun compareAndJudgeExam() {
        val current = _uiState.value
        val j = current.judgeState
        if (!j.allSampleGraded || j.isJudgingExam || j.isTestingTraps) return
        val app = getApplication<Application>()
        if (!app.isOnline()) {
            _uiState.update {
                it.copy(judgeState = it.judgeState.copy(errorMessage = "No internet. Connect and try again."))
            }
            return
        }

        _uiState.update {
            it.copy(
                judgeState = it.judgeState.copy(
                    isJudgingExam = true,
                    judgeProgress = "Starting judge…",
                    errorMessage = null
                )
            )
        }

        judgeJob?.cancel()
        judgeJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val judge = geminiJudge(model = createJudgeModel(j.judgeModelName))
                val finals = judgeExam(current.lastResults, judge) { idx, total ->
                    _uiState.update {
                        it.copy(judgeState = it.judgeState.copy(judgeProgress = "Judging $idx of $total…"))
                    }
                }

                val finalByQuestion = finals.associateBy { it.graded.case.question }
                val pairs = j.sampleToGrade.mapNotNull { g ->
                    val mine = j.humanGrades[g.case.question] ?: return@mapNotNull null
                    val f = finalByQuestion[g.case.question] ?: return@mapNotNull null
                    TwoGrades(g.case.question, mine = mine, judge = f.passed)
                }
                val agg = agreement(pairs)

                _uiState.update {
                    it.copy(
                        judgeState = it.judgeState.copy(
                            isJudgingExam = false,
                            judgeProgress = null,
                            agreement = agg,
                            finalResults = finals
                        )
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(judgeState = it.judgeState.copy(isJudgingExam = false)) }
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        judgeState = it.judgeState.copy(
                            isJudgingExam = false,
                            judgeProgress = null,
                            errorMessage = t.toAiError().message
                        )
                    )
                }
            }
        }
    }
}