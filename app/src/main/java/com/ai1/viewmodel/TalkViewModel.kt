package com.ai1.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import com.ai1.MyApp
import com.ai1.models.AgentMemory
import com.ai1.models.ApprovalGate
import com.ai1.models.isOnline
import com.ai1.models.newAgent
import com.ai1.models.spoken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.update

data class TalkUiState(
    val noticeAccepted: Boolean = false,
    val lastHeard: String? = null,
    val lastAnswer: String? = null,
    val whatHappened: List<String> = emptyList(),
    val isThinking: Boolean = false,
    val notificationWarning: String? = null,
    val errorMessage: String? = null,
    val stopSpeechSignal: Int = 0
)

class TalkViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("yaad_talk", Context.MODE_PRIVATE)
    private val taskDao = (application as MyApp).tasksDb.tasks()
    private val memory = AgentMemory(application)

    val gate = ApprovalGate()
    val pendingApproval: StateFlow<ApprovalGate.Request?> = gate.pending

    private val _uiState = MutableStateFlow(
        TalkUiState(noticeAccepted = prefs.getBoolean("notice_accepted", false))
    )
    val uiState: StateFlow<TalkUiState> = _uiState.asStateFlow()

    private var talkJob: Job? = null

    fun acceptNotice() {
        prefs.edit().putBoolean("notice_accepted", true).apply()
        _uiState.update { it.copy(noticeAccepted = true) }
    }

    suspend fun handleSpokenText(heard: String): String {
        val clean = heard.trim()
        if (clean.isEmpty()) return ""

        val app = getApplication<Application>()
        if (!app.isOnline()) {
            val offlineMsg = "You're offline. Connect to the internet and try again."
            _uiState.update {
                it.copy(
                    lastHeard = clean,
                    lastAnswer = offlineMsg,
                    errorMessage = offlineMsg
                )
            }
            return offlineMsg
        }

        _uiState.update {
            it.copy(
                lastHeard = clean,
                lastAnswer = null,
                whatHappened = emptyList(),
                isThinking = true,
                errorMessage = null
            )
        }

        val voiceRules = """
            You are being heard out loud, not read:
            - Answer in one or two short spoken sentences.
            - No bullet lists, no markdown asterisks, and no symbols.
            - Say dates and amounts naturally, like "Friday at nine" or "nine hundred ninety nine rupees".
        """.trimIndent()

        return try {
            val agent = newAgent(
                context = app,
                tasks = taskDao,
                memory = memory,
                gate = gate,
                extraVoiceRules = voiceRules,
                onToolRan = { label ->
                    _uiState.update { state ->
                        state.copy(whatHappened = state.whatHappened + label)
                    }
                },
                onPlan = {}
            )
            val finalStep = agent.run(clean).last()
            val spokenText = finalStep.spoken().ifBlank { "Done." }
            _uiState.update {
                it.copy(
                    isThinking = false,
                    lastAnswer = spokenText
                )
            }
            spokenText
        } catch (e: CancellationException) {
            _uiState.update { it.copy(isThinking = false) }
            throw e
        } catch (t: Throwable) {
            val msg = t.localizedMessage ?: "Something went wrong."
            _uiState.update {
                it.copy(
                    isThinking = false,
                    lastAnswer = msg,
                    errorMessage = msg
                )
            }
            msg
        }
    }

    fun resolveApproval(allowed: Boolean) {
        gate.pending.value?.answer?.complete(allowed)
    }

    fun setNotificationDeniedWarning() {
        _uiState.update {
            it.copy(notificationWarning = "Notifications denied — reminders won't appear.")
        }
    }

    fun onAppBackground() {
        gate.pending.value?.answer?.complete(false)
        talkJob?.cancel()
        _uiState.update {
            it.copy(isThinking = false, stopSpeechSignal = it.stopSpeechSignal + 1)
        }
    }
}