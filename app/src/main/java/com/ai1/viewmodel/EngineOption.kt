package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.CloudEngine
import com.ai1.models.DeviceEngine
import com.ai1.models.EngineReport
import com.ai1.models.InferenceEngine
import com.ai1.models.Row
import com.ai1.models.rows
import com.ai1.models.runHarness
import com.ai1.models.toCsv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Collections.emptyList
import java.util.Collections.emptyMap

data class EngineOption(
    val id: String,
    val label: String,
    val file: File? = null,
    val isChecked: Boolean = true
)


data class HarnessUiState(
    val engineOptions: List<EngineOption> = emptyList(),
    val runsPerTask: Int = 5,
    val isRunning: Boolean = false,
    val progressText: String? = null,
    val reports: List<EngineReport> = emptyList(),
    val groupedRows: Map<String, List<Row>> = emptyMap(),
    val errorMessage: String? = null
)


class HarnessViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(HarnessUiState())
    val uiState: StateFlow<HarnessUiState> = _uiState.asStateFlow()

    private var harnessJob: Job? = null

    init {
        refreshEngines()
    }

    fun refreshEngines() {
        val app = getApplication<Application>()
        val previous = _uiState.value.engineOptions.associate { it.id to it.isChecked }

        val deviceFiles = app.noBackupFilesDir
            .listFiles { f -> f.isFile && f.extension.equals("litertlm", ignoreCase = true) }
            ?.sortedBy { it.length() }
            .orEmpty()

        val options = buildList {
            deviceFiles.forEach { file ->
                val id = "device:${file.absolutePath}"
                add(
                    EngineOption(
                        id = id,
                        label = "Device · ${file.nameWithoutExtension} (${file.length() / 1_000_000} MB)",
                        file = file,
                        isChecked = previous[id] ?: true
                    )
                )
            }
            val cloudId = "cloud:gemini-3.5-flash-lite"
            add(
                EngineOption(
                    id = cloudId,
                    label = "Cloud · gemini-3.5-flash-lite",
                    file = null,
                    isChecked = previous[cloudId] ?: true
                )
            )
        }

        _uiState.update { it.copy(engineOptions = options) }
    }

    fun toggleEngine(id: String) {
        if (_uiState.value.isRunning) return
        _uiState.update { state ->
            state.copy(
                engineOptions = state.engineOptions.map { option ->
                    if (option.id == id) option.copy(isChecked = !option.isChecked) else option
                }
            )
        }
    }

    fun decrementRuns() {
        if (_uiState.value.isRunning) return
        _uiState.update { it.copy(runsPerTask = (it.runsPerTask - 1).coerceIn(3, 10)) }
    }

    fun incrementRuns() {
        if (_uiState.value.isRunning) return
        _uiState.update { it.copy(runsPerTask = (it.runsPerTask + 1).coerceIn(3, 10)) }
    }

    fun startHarness() {
        val selected = _uiState.value.engineOptions.filter { it.isChecked }
        if (selected.isEmpty() || _uiState.value.isRunning) return

        val app = getApplication<Application>()
        val runs = _uiState.value.runsPerTask

        _uiState.update {
            it.copy(
                isRunning = true,
                progressText = "Starting harness…",
                reports = emptyList(),
                groupedRows = emptyMap(),
                errorMessage = null
            )
        }

        harnessJob?.cancel()
        harnessJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val engines: List<InferenceEngine> = selected.map { option ->
                    if (option.file != null) DeviceEngine(app, option.file)
                    else CloudEngine()
                }

                val reports = runHarness(
                    context = app,
                    engines = engines,
                    runs = runs,
                    onProgress = { step ->
                        _uiState.update { it.copy(progressText = step) }
                    }
                )

                val grouped = reports
                    .flatMap { it.rows() }
                    .groupBy { it.task }

                _uiState.update {
                    it.copy(
                        isRunning = false,
                        progressText = null,
                        reports = reports,
                        groupedRows = grouped
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        progressText = null
                    )
                }
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        progressText = null,
                        errorMessage = t.localizedMessage ?: "Harness failed."
                    )
                }
            }
        }
    }

    fun stopHarness() {
        harnessJob?.cancel()
        harnessJob = null
        _uiState.update { it.copy(isRunning = false, progressText = null) }
    }

    fun exportCsv(): String = _uiState.value.reports.toCsv()
}