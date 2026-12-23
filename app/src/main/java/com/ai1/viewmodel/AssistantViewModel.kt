package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.MyApp
import com.ai1.models.ApprovalGate
import com.ai1.models.CreateTask
import com.ai1.models.SearchNotes
import com.ai1.models.SetReminder
import com.ai1.models.ToolRunner
import com.ai1.models.YaadTask
import com.ai1.models.askOnce
import com.ai1.models.isOnline
import com.ai1.models.toAiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AssistantChatItem {
    val id: Long

    data class UserMsg(override val id: Long = System.nanoTime(), val text: String) : AssistantChatItem
    data class ToolStatus(override val id: Long = System.nanoTime(), val text: String) : AssistantChatItem
    data class ModelMsg(override val id: Long = System.nanoTime(), val text: String) : AssistantChatItem
}

data class AssistantUiState(
    val input: String = "",
    val items: List<AssistantChatItem> = emptyList(),
    val isWorking: Boolean = false,
    val notificationWarning: String? = null,
    val errorMessage: String? = null
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val taskDao = (application as MyApp).tasksDb.tasks()

    val tasks: StateFlow<List<YaadTask>> = taskDao.all()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val gate = ApprovalGate()
    val pendingApproval: StateFlow<ApprovalGate.Request?> = gate.pending

    private val runner = ToolRunner(
        tools = listOf(
            SearchNotes(),
            CreateTask(taskDao),
            SetReminder(application)
        ),
        approve = { text, isReminder -> gate.ask(text, isReminder) },
        onToolRan = { label ->
            _uiState.update { state ->
                state.copy(items = state.items + AssistantChatItem.ToolStatus(text = label))
            }
        }
    )

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    fun onInputChange(text: String) {
        _uiState.update { it.copy(input = text) }
    }

    fun send(overrideText: String? = null) {
        val text = (overrideText ?: _uiState.value.input).trim()
        if (text.isEmpty() || _uiState.value.isWorking) return

        val app = getApplication<Application>()
        if (!app.isOnline()) {
            _uiState.update { it.copy(errorMessage = "No internet. Connect and try again.") }
            return
        }

        _uiState.update { state ->
            state.copy(
                input = if (overrideText != null) state.input else "",
                isWorking = true,
                errorMessage = null,
                items = state.items + AssistantChatItem.UserMsg(text = text)
            )
        }

        viewModelScope.launch {
            try {
                val reply = askOnce(text, runner)
                _uiState.update { state ->
                    state.copy(
                        isWorking = false,
                        items = state.items + AssistantChatItem.ModelMsg(
                            text = reply.ifBlank { "Done." }
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        isWorking = false,
                        errorMessage = t.toAiError().message
                    )
                }
            }
        }
    }

    fun resolveApproval(allowed: Boolean) {
        gate.pending.value?.answer?.complete(allowed)
    }

    fun setNotificationDeniedWarning() {
        _uiState.update {
            it.copy(
                notificationWarning = "Notification permission denied — reminders won't show on your phone unless enabled in Settings."
            )
        }
    }

    fun toggleTaskDone(yaadTask: YaadTask) {
        viewModelScope.launch {
            taskDao.setDone(yaadTask.id, !yaadTask.done)
        }
    }
}