package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.MyApp
import com.ai1.models.AgentMemory
import com.ai1.models.ApprovalGate
import com.ai1.models.Step
import com.ai1.models.isOnline
import com.ai1.models.newAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class TimelineEntry(
    val id: Long = System.nanoTime(),
    val text: String,
    val isWarning: Boolean = false
)

data class GoalsUiState(
    val goalInput: String = "",
    val maxSteps: Int = 8,
    val isRunning: Boolean = false,
    val plan: List<String> = emptyList(),
    val timeline: List<TimelineEntry> = emptyList(),
    val summary: String? = null,
    val stoppedReason: String? = null,
    val realChanges: List<String>? = null,
    val totalSteps: Int? = null,
    val totalTokens: Int? = null,
    val memoryFacts: List<String> = emptyList(),
    val notificationWarning: String? = null
)

class GoalsViewModel(application: Application) : AndroidViewModel(application) {

    private val taskDao = (application as MyApp).tasksDb.tasks()
    private val memory = AgentMemory(application)

    val gate = ApprovalGate()
    val pendingApproval: StateFlow<ApprovalGate.Request?> = gate.pending

    private val _uiState = MutableStateFlow(GoalsUiState(memoryFacts = memory.facts()))
    val uiState: StateFlow<GoalsUiState> = _uiState.asStateFlow()

    private var goalJob: Job? = null

    fun onGoalChange(text: String) {
        _uiState.update { it.copy(goalInput = text) }
    }

    fun onMaxStepsChange(steps: Int) {
        if (_uiState.value.isRunning) return
        _uiState.update { it.copy(maxSteps = steps) }
    }

    fun startGoal(overrideGoal: String? = null) {
        val goal = (overrideGoal ?: _uiState.value.goalInput).trim()
        if (goal.isEmpty() || _uiState.value.isRunning) return

        val app = getApplication<Application>()
        if (!app.isOnline()) {
            _uiState.update {
                it.copy(
                    goalInput = goal,
                    stoppedReason = "No internet connection. Connect and try again.",
                    realChanges = emptyList()
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                goalInput = if (overrideGoal != null) overrideGoal else it.goalInput,
                isRunning = true,
                plan = emptyList(),
                timeline = emptyList(),
                summary = null,
                stoppedReason = null,
                realChanges = null,
                totalSteps = null,
                totalTokens = null
            )
        }

        goalJob?.cancel()
        goalJob = viewModelScope.launch {
            val recordedChangesSoFar = mutableListOf<String>()
            try {
                val agent = newAgent(
                    context = app,
                    tasks = taskDao,
                    memory = memory,
                    gate = gate,
                    maxSteps = _uiState.value.maxSteps,
                    onPlan = { steps ->
                        _uiState.update { it.copy(plan = steps) }
                    }
                )

                agent.run(goal).collect { step ->
                    when (step) {
                        is Step.Calling -> {
                            val friendly = friendlyCallingText(step.tool, step.args)
                            _uiState.update { state ->
                                state.copy(timeline = state.timeline + TimelineEntry(text = friendly))
                            }
                        }
                        is Step.Result -> {
                            val friendly = friendlyResultText(step.tool, step.ok, step.text)
                            if (step.ok && step.tool in setOf("createTask", "setReminder", "remember")) {
                                // Track live changes in case user taps Stop early
                                val obj = runCatching { JSONObject(step.text) }.getOrNull()
                                if (obj?.optString("status") != "already exists") {
                                    recordedChangesSoFar += friendly
                                }
                            }
                            _uiState.update { state ->
                                state.copy(
                                    timeline = state.timeline + TimelineEntry(
                                        text = friendly,
                                        isWarning = !step.ok
                                    ),
                                    memoryFacts = memory.facts()
                                )
                            }
                        }
                        is Step.Answer -> {
                            _uiState.update { state ->
                                state.copy(
                                    isRunning = false,
                                    summary = step.text,
                                    realChanges = step.changes,
                                    totalSteps = step.steps,
                                    totalTokens = step.tokens,
                                    memoryFacts = memory.facts()
                                )
                            }
                        }
                        is Step.Stopped -> {
                            _uiState.update { state ->
                                state.copy(
                                    isRunning = false,
                                    stoppedReason = step.why,
                                    realChanges = step.changes,
                                    memoryFacts = memory.facts()
                                )
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { state ->
                    state.copy(
                        isRunning = false,
                        stoppedReason = "Stopped by user",
                        realChanges = state.realChanges ?: recordedChangesSoFar.toList(),
                        memoryFacts = memory.facts()
                    )
                }
            } catch (t: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        isRunning = false,
                        stoppedReason = t.localizedMessage ?: "Agent failed.",
                        realChanges = state.realChanges ?: recordedChangesSoFar.toList()
                    )
                }
            }
        }
    }

    fun stopGoal() {
        gate.pending.value?.answer?.complete(false)
        goalJob?.cancel()
        goalJob = null
    }

    fun resolveApproval(allowed: Boolean) {
        gate.pending.value?.answer?.complete(allowed)
    }

    fun setNotificationDeniedWarning() {
        _uiState.update {
            it.copy(notificationWarning = "Notifications denied — reminders won't appear unless enabled in Settings.")
        }
    }

    fun forgetFact(fact: String) {
        memory.forget(fact)
        _uiState.update { it.copy(memoryFacts = memory.facts()) }
    }

    fun forgetAllFacts() {
        memory.forgetAll()
        _uiState.update { it.copy(memoryFacts = emptyList()) }
    }

    private fun friendlyCallingText(tool: String, argsJson: String): String {
        val obj = runCatching { JSONObject(argsJson) }.getOrNull()
        return when (tool) {
            "makePlan" -> "Planning steps…"
            "searchNotes" -> {
                val q = obj?.optString("query")?.takeIf { it.isNotBlank() }
                if (q != null) "Searching notes for \"$q\"…" else "Searching notes…"
            }
            "listTasks" -> "Checking open tasks…"
            "createTask" -> {
                val t = obj?.optString("title")?.takeIf { it.isNotBlank() }
                if (t != null) "Adding task \"$t\"…" else "Adding a task…"
            }
            "setReminder" -> {
                val m = obj?.optString("message")?.takeIf { it.isNotBlank() }
                if (m != null) "Setting reminder \"$m\"…" else "Setting a reminder…"
            }
            "remember" -> "Saving memory…"
            else -> "Running $tool…"
        }
    }

    private fun friendlyResultText(tool: String, ok: Boolean, jsonText: String): String {
        val obj = runCatching { JSONObject(jsonText) }.getOrNull()
        if (!ok) {
            val err = obj?.optString("error")?.takeIf { it.isNotBlank() } ?: "Tool error"
            return "Blocked / failed: $err"
        }
        return when (tool) {
            "makePlan" -> "Plan ready"
            "searchNotes" -> {
                val count = obj?.optJSONArray("results")?.length() ?: 0
                if (count == 0) "Found 0 matching notes"
                else "Found $count ${if (count == 1) "note" else "notes"}"
            }
            "listTasks" -> {
                val count = obj?.optJSONArray("tasks")?.length() ?: 0
                "Listed $count open ${if (count == 1) "task" else "tasks"}"
            }
            "createTask" -> {
                val status = obj?.optString("status") ?: "created"
                if (status == "already exists") "Task already existed" else "Added task"
            }
            "setReminder" -> "Reminder set for ${obj?.optString("when").orEmpty()}"
            "remember" -> "Saved fact to memory"
            else -> "$tool finished"
        }
    }
}