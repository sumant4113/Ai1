package com.ai1.viewmodel

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.CloudEngine
import com.ai1.models.DeviceEngine
import com.ai1.models.ModelState
import com.ai1.models.modelFile
import com.ai1.models.modelState
import com.ai1.models.toAiError
import com.ai1.routing.AiRequest
import com.ai1.routing.CloudPolicy
import com.ai1.routing.Decision
import com.ai1.routing.Event
import com.ai1.routing.Kind
import com.ai1.routing.RoutingRules
import com.ai1.routing.answer
import com.ai1.routing.readConditions
import com.google.android.gms.common.util.CollectionUtils.listOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Collections.emptyList

private val Context.settingsDataStore by preferencesDataStore(name = "hybrid_settings")
private val CLOUD_POLICY_KEY = stringPreferencesKey("cloud_policy")

data class HybridUiState(
    val selectedKind: Kind = Kind.SHORT,
    val prompt: String = "",
    val isPrivate: Boolean = false,
    val cloudPolicy: CloudPolicy = CloudPolicy.WIFI_ONLY,
    val isDeviceReady: Boolean = false,
    val isPreparingDevice: Boolean = false,
    val isGenerating: Boolean = false,
    val sourceLabel: String? = null,
    val reply: String = "",
    val blockedReason: String? = null,
    val errorMessage: String? = null,
    val decisions: List<Decision> = emptyList()
)

class HybridViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(HybridUiState())
    val uiState: StateFlow<HybridUiState> = _uiState.asStateFlow()

    private val rules = RoutingRules()
    private val cloudEngine = CloudEngine()
    private var deviceEngine: DeviceEngine? = null
    private var prepareJob: Job? = null
    private var answerJob: Job? = null
    private var isModelDownloaded = false

    init {
        viewModelScope.launch {
            application.settingsDataStore.data
                .map { prefs ->
                    val saved = prefs[CLOUD_POLICY_KEY]
                    runCatching { CloudPolicy.valueOf(saved ?: "") }.getOrDefault(CloudPolicy.WIFI_ONLY)
                }
                .collect { policy ->
                    _uiState.update { it.copy(cloudPolicy = policy) }
                }
        }

        viewModelScope.launch {
            modelState(application).collect { state ->
                val ready = state is ModelState.Ready
                isModelDownloaded = ready
                if (ready) {
                    prepareDeviceIfNeeded()
                } else {
                    closeDeviceEngine()
                }
            }
        }
    }

    fun onAppForeground() {
        if (isModelDownloaded) {
            prepareDeviceIfNeeded()
        }
    }

    fun onAppBackground() {
        answerJob?.cancel()
        closeDeviceEngine()
    }

    private fun prepareDeviceIfNeeded() {
        if (deviceEngine != null || _uiState.value.isPreparingDevice) return
        val app = getApplication<Application>()
        val file = modelFile(app)
        if (!file.exists()) return

        prepareJob?.cancel()
        prepareJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isPreparingDevice = true) }
            val candidate = DeviceEngine(app, file)
            try {
                candidate.prepare()
                deviceEngine = candidate
                _uiState.update { it.copy(isDeviceReady = true, isPreparingDevice = false) }
            } catch (e: CancellationException) {
                candidate.close()
                _uiState.update { it.copy(isPreparingDevice = false) }
                throw e
            } catch (_: Throwable) {
                candidate.close()
                _uiState.update { it.copy(isDeviceReady = false, isPreparingDevice = false) }
            }
        }
    }

    private fun closeDeviceEngine() {
        prepareJob?.cancel()
        prepareJob = null
        deviceEngine?.close()
        deviceEngine = null
        _uiState.update { it.copy(isDeviceReady = false, isPreparingDevice = false) }
    }

    fun onKindSelected(kind: Kind) {
        _uiState.update { it.copy(selectedKind = kind) }
    }

    fun onPromptChange(text: String) {
        _uiState.update { it.copy(prompt = text) }
    }

    fun onPrivateChange(isPrivate: Boolean) {
        _uiState.update { it.copy(isPrivate = isPrivate) }
    }

    fun onCloudPolicyChange(policy: CloudPolicy) {
        viewModelScope.launch {
            getApplication<Application>().settingsDataStore.edit { prefs ->
                prefs[CLOUD_POLICY_KEY] = policy.name
            }
        }
    }

    fun send() {
        val current = _uiState.value
        val prompt = current.prompt.trim()
        if (prompt.isEmpty() || current.isGenerating) return

        val app = getApplication<Application>()
        val conditions = readConditions(
            context = app,
            deviceReady = current.isDeviceReady && deviceEngine != null,
            policy = current.cloudPolicy
        )
        val req = AiRequest(
            kind = current.selectedKind,
            prompt = prompt,
            private = current.isPrivate
        )

        val activeDeviceEngine = deviceEngine ?: DeviceEngine(app, modelFile(app))

        _uiState.update {
            it.copy(
                isGenerating = true,
                sourceLabel = null,
                reply = "",
                blockedReason = null,
                errorMessage = null
            )
        }

        answerJob?.cancel()
        answerJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                answer(
                    req = req,
                    c = conditions,
                    rules = rules,
                    device = activeDeviceEngine,
                    cloud = cloudEngine,
                    onDecision = { decision ->
                        _uiState.update { state ->
                            state.copy(decisions = (listOf(decision) + state.decisions).take(50))
                        }
                    }
                ).collect { event ->
                    when (event) {
                        is Event.Source -> _uiState.update { it.copy(sourceLabel = event.label) }
                        is Event.Piece -> _uiState.update { it.copy(reply = it.reply + event.text) }
                        is Event.Reset -> _uiState.update { it.copy(reply = "") }
                        is Event.Blocked -> _uiState.update {
                            it.copy(blockedReason = event.why, isGenerating = false)
                        }
                    }
                }
                _uiState.update { it.copy(isGenerating = false) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isGenerating = false) }
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        errorMessage = t.toAiError().message
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        closeDeviceEngine()
        cloudEngine.close()
    }
}