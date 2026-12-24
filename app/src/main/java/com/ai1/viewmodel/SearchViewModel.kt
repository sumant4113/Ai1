package com.ai1.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.Note
import com.ai1.models.NoteIndex
import com.ai1.models.SearchProbe
import com.ai1.models.Yaad
import com.ai1.models.embeddingAdbCommand
import com.ai1.models.findEmbeddingModelFile
import com.ai1.models.indexSoon
import com.ai1.models.isIndexingFlow
import com.ai1.models.recallAt5
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class SearchMode(val label: String) {
    WORDS("Words"),
    MEANING("Meaning"),
    BOTH("Both")
}

data class SearchResultItem(
    val note: Note,
    val snippet: String,
    val cosine: Float,
    val words: Int
)

data class BenchmarkRow(
    val mode: SearchMode,
    val recallAt5: Float,
    val msPerSearch: Long
)

data class FailedProbeInfo(
    val question: String,
    val expectedTitle: String,
    val gotTitles: List<String>
)

data class SearchUiState(
    val query: String = "",
    val mode: SearchMode = SearchMode.BOTH,
    val isSearching: Boolean = false,
    val isIndexing: Boolean = false,
    val isModelMissing: Boolean = false,
    val adbCommand: String = "",
    val results: List<SearchResultItem> = emptyList(),
    val showTestScreen: Boolean = false,
    val probes: List<SearchProbe> = emptyList(),
    val newProbeQuestion: String = "",
    val newProbeNoteId: Long? = null,
    val chunkMaxChars: Int = 600,
    val isRunningBench: Boolean = false,
    val benchmarkRows: List<BenchmarkRow> = emptyList(),
    val failedProbes: List<FailedProbeInfo> = emptyList(),
    val errorMessage: String? = null
)

class SearchViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val allNotes: StateFlow<List<Note>> = Yaad.notes.all()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val probesFile = File(application.filesDir, "yaad_search_probes.json")
    private var searchJob: Job? = null

    init {
        Yaad.init(application)
        checkModel()
        loadProbes()

        viewModelScope.launch {
            isIndexingFlow(application).collect { indexing ->
                _uiState.update { it.copy(isIndexing = indexing) }
                if (!indexing && _uiState.value.query.isNotBlank()) {
                    executeSearch(_uiState.value.query, _uiState.value.mode)
                }
            }
        }
    }

    fun checkModel() {
        val app = getApplication<Application>()
        val missing = findEmbeddingModelFile(app) == null
        _uiState.update {
            it.copy(isModelMissing = missing, adbCommand = embeddingAdbCommand(app))
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        searchJob?.cancel()
        if (newQuery.isBlank()) {
            _uiState.update { it.copy(isSearching = false, results = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(300) // Wait 300 ms after typing stops
            executeSearch(newQuery.trim(), _uiState.value.mode)
        }
    }

    fun onModeSelected(mode: SearchMode) {
        _uiState.update { it.copy(mode = mode) }
        val q = _uiState.value.query.trim()
        if (q.isNotEmpty()) {
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                executeSearch(q, mode)
            }
        }
    }

    private suspend fun executeSearch(query: String, mode: SearchMode) {
        if (findEmbeddingModelFile(getApplication()) == null) {
            checkModel()
            return
        }
        _uiState.update { it.copy(isSearching = true, errorMessage = null) }
        try {
            // Ensure unindexed notes are caught up if worker hasn't finished yet
            if (Yaad.indexDb.chunks().indexedNotes().isEmpty()) {
                Yaad.index.catchUp(_uiState.value.chunkMaxChars)
            }
            val hits = when (mode) {
                SearchMode.WORDS -> Yaad.index.byWords(query, k = 30)
                SearchMode.MEANING -> Yaad.index.byMeaning(query, k = 30)
                SearchMode.BOTH -> Yaad.index.search(query, k = 30)
            }


            // Show only best chunk per note
            val distinctHits = hits.distinctBy { it.noteId }.take(10)
            val items = distinctHits.mapNotNull { hit ->
                val note = Yaad.notes.byId(hit.noteId) ?: return@mapNotNull null
                SearchResultItem(
                    note = note,
                    snippet = hit.text,
                    cosine = hit.cosine,
                    words = hit.words
                )
            }
            _uiState.update { it.copy(isSearching = false, results = items) }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            _uiState.update {
                it.copy(isSearching = false, errorMessage = t.localizedMessage ?: "Search failed")
            }
        }
    }

    fun toggleTestScreen(show: Boolean) {
        _uiState.update { it.copy(showTestScreen = show) }
    }

    fun onNewProbeQuestionChange(q: String) {
        _uiState.update { it.copy(newProbeQuestion = q) }
    }

    fun onNewProbeNoteSelected(noteId: Long) {
        _uiState.update { it.copy(newProbeNoteId = noteId) }
    }

    fun addProbe() {
        val q = _uiState.value.newProbeQuestion.trim()
        val id = _uiState.value.newProbeNoteId ?: return
        if (q.isEmpty()) return

        val updated = _uiState.value.probes + SearchProbe(q, id)
        _uiState.update {
            it.copy(probes = updated, newProbeQuestion = "")
        }
        saveProbes(updated)
    }

    fun deleteProbe(index: Int) {
        val list = _uiState.value.probes.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _uiState.update { it.copy(probes = list) }
            saveProbes(list)
        }
    }

    fun rebuildIndexWithChunkSize(maxChars: Int) {
        _uiState.update { it.copy(chunkMaxChars = maxChars) }
        indexSoon(getApplication(), maxChars = maxChars, forceRebuild = true)
    }

    fun runSearchBenchmark() {
        val probes = _uiState.value.probes
        if (probes.isEmpty() || _uiState.value.isRunningBench) return
        if (findEmbeddingModelFile(getApplication()) == null) {
            checkModel()
            return
        }

        _uiState.update {
            it.copy(isRunningBench = true, benchmarkRows = emptyList(), failedProbes = emptyList(), errorMessage = null)
        }

        viewModelScope.launch {
            try {
                Yaad.index.catchUp(_uiState.value.chunkMaxChars)
                val rows = mutableListOf<BenchmarkRow>()

                for (mode in SearchMode.entries) {
                    val fn: suspend (String) -> List<NoteIndex.Hit> = when (mode) {
                        SearchMode.WORDS -> { q -> Yaad.index.byWords(q, k = 30) }
                        SearchMode.MEANING -> { q -> Yaad.index.byMeaning(q, k = 30) }
                        SearchMode.BOTH -> { q -> Yaad.index.search(q, k = 30) }
                    }
                    val start = SystemClock.elapsedRealtime()
                    val score = recallAt5(probes, fn)
                    val totalMs = SystemClock.elapsedRealtime() - start
                    rows += BenchmarkRow(mode, score, totalMs / probes.size.coerceAtLeast(1))
                }

                // Record which probes failed under Hybrid (Both)
                val notesMap = allNotes.value.associateBy { it.id }
                val failures = mutableListOf<FailedProbeInfo>()
                for (p in probes) {
                    val top5 = Yaad.index.search(p.question, k = 30)
                        .distinctBy { it.noteId }
                        .take(5)
                    if (top5.none { it.noteId == p.noteId }) {
                        failures += FailedProbeInfo(
                            question = p.question,
                            expectedTitle = notesMap[p.noteId]?.title ?: "Note #${p.noteId}",
                            gotTitles = top5.mapNotNull { notesMap[it.noteId]?.title }
                        )
                    }
                }

                _uiState.update {
                    it.copy(
                        isRunningBench = false,
                        benchmarkRows = rows,
                        failedProbes = failures
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isRunningBench = false,
                        errorMessage = t.localizedMessage ?: "Benchmark failed"
                    )
                }
            }
        }
    }

    private fun loadProbes() {
        if (!probesFile.exists()) return
        val loaded = runCatching {
            val arr = JSONArray(probesFile.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                SearchProbe(o.getString("q"), o.getLong("noteId"))
            }
        }.getOrDefault(emptyList())
        _uiState.update { it.copy(probes = loaded) }
    }

    private fun saveProbes(probes: List<SearchProbe>) {
        runCatching {
            val arr = JSONArray()
            probes.forEach { p ->
                arr.put(JSONObject().apply {
                    put("q", p.question)
                    put("noteId", p.noteId)
                })
            }
            probesFile.writeText(arr.toString())
        }
    }
}