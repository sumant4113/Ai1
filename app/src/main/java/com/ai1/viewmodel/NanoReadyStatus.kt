package com.ai1.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.Event
import com.ai1.models.NanoSummarizer
import com.ai1.models.Route
import com.ai1.models.chooseRoute
import com.ai1.models.isOnline
import com.ai1.models.summarizeInCloud
import com.ai1.models.summarizeWithFallback
import com.ai1.models.toAiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface NanoReadyStatus {
    data object Checking : NanoReadyStatus
    data object Ready : NanoReadyStatus
    data class Downloading(val progress: Float) : NanoReadyStatus
    data object NotAvailable : NanoReadyStatus
}

data class SummarizerUiState(
    val nanoStatus: NanoReadyStatus = NanoReadyStatus.Checking,
    val isNanoReady: Boolean = false,
    val cloudAllowed: Boolean = true,
    val articleText: String = "",
    val sourceLabel: String? = null,
    val summaryText: String = "",
    val ttftMs: Long? = null,
    val totalMs: Long? = null,
    val isLoading: Boolean = false,
    val blockedReason: String? = null,
    val errorMessage: String? = null
)

class SummarizerViewModel(application: Application) : AndroidViewModel(application) {

    private val nano = NanoSummarizer(application)

    private val _uiState = MutableStateFlow(SummarizerUiState())
    val uiState: StateFlow<SummarizerUiState> = _uiState.asStateFlow()

    private var summaryJob: Job? = null

    init {
        // Prepare Gemini Nano off the main thread
        viewModelScope.launch {
            val ready = withContext(Dispatchers.IO) {
                nano.ensureReady { progress ->
                    _uiState.update {
                        it.copy(nanoStatus = NanoReadyStatus.Downloading(progress))
                    }
                }
            }
            _uiState.update {
                it.copy(
                    isNanoReady = ready,
                    nanoStatus = if (ready) NanoReadyStatus.Ready else NanoReadyStatus.NotAvailable
                )
            }
        }
    }

    fun onArticleChange(text: String) {
        _uiState.update { it.copy(articleText = text, blockedReason = null) }
    }

    fun onCloudAllowedChange(allowed: Boolean) {
        _uiState.update { it.copy(cloudAllowed = allowed, blockedReason = null) }
    }

    fun summarize() {
        val text = _uiState.value.articleText.trim()
        val current = _uiState.value
        if (text.isEmpty() || current.isLoading) return

        val route = chooseRoute(
            text = text,
            nanoReady = current.isNanoReady,
            cloudAllowed = current.cloudAllowed
        )

        when (route) {
            is Route.Blocked -> {
                _uiState.update {
                    it.copy(blockedReason = route.why, errorMessage = null)
                }
                return
            }
            is Route.Cloud -> {
                if (!getApplication<Application>().isOnline()) {
                    _uiState.update {
                        it.copy(errorMessage = "No internet for cloud summarisation. Connect and try again.")
                    }
                    return
                }
                executeCloudSummary(text, "Cloud · ${route.why}")
            }
            is Route.OnDevice -> {
                executeOnDeviceSummary(text)
            }
        }
    }

    private fun executeOnDeviceSummary(text: String) {
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    blockedReason = null,
                    summaryText = "",
                    sourceLabel = null,
                    ttftMs = null,
                    totalMs = null
                )
            }

            val startTime = SystemClock.elapsedRealtime()
            var firstWordRecorded = false

            try {
                summarizeWithFallback(text, nano, _uiState.value.cloudAllowed).collect { event ->
                    when (event) {
                        is Event.Source -> {
                            _uiState.update { it.copy(sourceLabel = event.label) }
                        }
                        is Event.Piece -> {
                            if (!firstWordRecorded && event.text.isNotBlank()) {
                                firstWordRecorded = true
                                val ttft = SystemClock.elapsedRealtime() - startTime
                                _uiState.update { it.copy(ttftMs = ttft) }
                            }
                            _uiState.update { it.copy(summaryText = it.summaryText + event.text) }
                        }
                        is Event.Reset -> {
                            firstWordRecorded = false
                            _uiState.update { it.copy(summaryText = "", ttftMs = null) }
                        }
                    }
                }

                val total = SystemClock.elapsedRealtime() - startTime
                _uiState.update { it.copy(totalMs = total, isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.toAiError().message
                    )
                }
            }
        }
    }

    private fun executeCloudSummary(text: String, sourceLabel: String) {
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    blockedReason = null,
                    summaryText = "",
                    sourceLabel = sourceLabel,
                    ttftMs = null,
                    totalMs = null
                )
            }

            val startTime = SystemClock.elapsedRealtime()
            var firstWordRecorded = false

            try {
                summarizeInCloud(text).collect { piece ->
                    if (!firstWordRecorded && piece.isNotBlank()) {
                        firstWordRecorded = true
                        val ttft = SystemClock.elapsedRealtime() - startTime
                        _uiState.update { it.copy(ttftMs = ttft) }
                    }
                    _uiState.update { it.copy(summaryText = it.summaryText + piece) }
                }

                val total = SystemClock.elapsedRealtime() - startTime
                _uiState.update { it.copy(totalMs = total, isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.toAiError().message
                    )
                }
            }
        }
    }

    fun cancel() {
        summaryJob?.cancel()
        summaryJob = null
        _uiState.update { it.copy(isLoading = false) }
    }

    override fun onCleared() {
        super.onCleared()
        nano.close()
    }
}