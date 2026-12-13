package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.Bench
import com.ai1.models.bench
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

data class ModelFileItem(
    val file: File,
    val name: String,
    val sizeMb: Long,
    val isChecked: Boolean = true
)

data class BenchColumnResult(
    val name: String,
    val fileMb: Long,
    val bench: Bench? = null,
    val error: String? = null
)

data class BenchUiState(
    val modelFiles: List<ModelFileItem> = emptyList(),
    val adbCommand: String = "",
    val isRunning: Boolean = false,
    val progressText: String? = null,
    val results: List<BenchColumnResult> = emptyList(),
    val comparisonSummary: String? = null
)

class BenchViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(BenchUiState())
    val uiState: StateFlow<BenchUiState> = _uiState.asStateFlow()

    init {
        refreshFiles()
    }

    fun refreshFiles() {
        val app = getApplication<Application>()
        val files = app.getExternalFilesDir(null)
            ?.listFiles { f -> f.isFile && f.extension.equals("litertlm", ignoreCase = true) }
            ?.sortedBy { it.length() }
            .orEmpty()

        val previousSelection = _uiState.value.modelFiles.associate { it.file.path to it.isChecked }
        val items = files.map { file ->
            ModelFileItem(
                file = file,
                name = file.name,
                sizeMb = file.length() / 1_000_000,
                isChecked = previousSelection[file.path] ?: true
            )
        }

        val pkg = app.packageName
        val adb = "adb push model-a.litertlm /sdcard/Android/data/$pkg/files/\n" +
            "adb push model-b.litertlm /sdcard/Android/data/$pkg/files/"

        _uiState.update { it.copy(modelFiles = items, adbCommand = adb) }
    }

    fun toggleFile(filePath: String) {
        if (_uiState.value.isRunning) return
        _uiState.update { state ->
            val updated = state.modelFiles.map { item ->
                if (item.file.path == filePath) item.copy(isChecked = !item.isChecked) else item
            }
            state.copy(modelFiles = updated)
        }
    }

    fun runBench() {
        val selected = _uiState.value.modelFiles.filter { it.isChecked }
        if (selected.isEmpty() || _uiState.value.isRunning) return

        val context = getApplication<Application>()
        _uiState.update {
            it.copy(
                isRunning = true,
                progressText = "Starting benchmark…",
                results = emptyList(),
                comparisonSummary = null
            )
        }

        viewModelScope.launch(Dispatchers.Default) {
            val collected = mutableListOf<BenchColumnResult>()

            for (item in selected) {
                val columnResult = try {
                    val result = bench(context, item.file) { status ->
                        _uiState.update { it.copy(progressText = status) }
                    }
                    BenchColumnResult(
                        name = item.name,
                        fileMb = item.sizeMb,
                        bench = result
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    val msg = if (t is OutOfMemoryError ||
                        t.message?.contains("memory", ignoreCase = true) == true
                    ) {
                        "Out of memory"
                    } else {
                        t.localizedMessage ?: "Failed to load"
                    }
                    BenchColumnResult(
                        name = item.name,
                        fileMb = item.sizeMb,
                        error = msg
                    )
                }

                collected += columnResult
                _uiState.update { it.copy(results = collected.toList()) }
            }

            val summary = buildComparisonSummary(collected)
            _uiState.update {
                it.copy(
                    isRunning = false,
                    progressText = null,
                    comparisonSummary = summary
                )
            }
        }
    }

    private fun buildComparisonSummary(results: List<BenchColumnResult>): String? {
        val valid = results.mapNotNull { it.bench }.sortedBy { it.fileMb }
        if (valid.size < 2) return null
        val smallest = valid.first()
        val largest = valid.last()
        val pct = if (largest.fileMb > 0) {
            ((smallest.fileMb.toDouble() / largest.fileMb) * 100.0).roundToInt()
        } else 100
        return "Smaller model passes ${smallest.passed} of ${smallest.total} probes at $pct% of the size."
    }

    fun formatPlainTextTable(): String {
        val cols = _uiState.value.results
        if (cols.isEmpty()) return ""

        val sb = StringBuilder()
        sb.appendLine("Model Benchmark Results")
        sb.appendLine("=======================")
        cols.forEach { col ->
            val b = col.bench
            if (b != null) {
                sb.appendLine("${b.name} (${b.fileMb} MB):")
                sb.appendLine("  Backend: ${b.backend}")
                sb.appendLine("  Load time: ${b.loadMs} ms")
                sb.appendLine("  Memory: +${b.ramMb} MB")
                sb.appendLine("  Probes passed: ${b.passed}/${b.total}")
                sb.appendLine(String.format(Locale.US, "  Speed: %.1f tokens/s", b.tokensPerSecond))
            } else {
                sb.appendLine("${col.name} (${col.fileMb} MB): ERROR - ${col.error}")
            }
            sb.appendLine()
        }
        _uiState.value.comparisonSummary?.let { sb.appendLine(it) }
        return sb.toString().trim()
    }
}