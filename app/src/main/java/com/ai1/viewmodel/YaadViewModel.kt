package com.ai1.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.MyApp
import com.ai1.models.Note
import com.ai1.models.PhotoResult
import com.ai1.models.SIMILARITY_LIMIT
import com.ai1.models.SizeResult
import com.ai1.models.compareSizes
import com.ai1.models.embeddingAdbCommand
import com.ai1.models.indexSoon
import com.ai1.models.isOnline
import com.ai1.models.readPhoto
import com.ai1.models.similarNotes
import com.ai1.models.toAiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

sealed interface YaadUiState {
    data object Idle : YaadUiState
    data object Reading : YaadUiState
    data class Review(
        val kind: String,
        val title: String,
        val date: String,
        val amount: String,
        val todos: String,
        val text: String,
        val photoPath: String?,
        val unsure: List<String>,
        val sourceUri: Uri?,
        val isComparingSizes: Boolean = false,
        val sizeResults: List<SizeResult> = emptyList()
    ) : YaadUiState
    data class Unreadable(val lastUri: Uri?) : YaadUiState
    data class Error(val reason: String, val lastUri: Uri?) : YaadUiState
}

data class SimilarNotesUiState(
    val selectedNote: Note? = null,
    val isLoading: Boolean = false,
    val isModelMissing: Boolean = false,
    val adbCommand: String = "",
    val matches: List<Pair<Note, Float>> = emptyList(),
    val error: String? = null,
    val highlightQuote: String? = null
)

class YaadViewModel(application: Application) : AndroidViewModel(application) {

    private val noteDao = (application as MyApp).notesDb.notes()

    val notes: StateFlow<List<Note>> = noteDao.all()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow<YaadUiState>(YaadUiState.Idle)
    val uiState: StateFlow<YaadUiState> = _uiState.asStateFlow()

    private val _similarState = MutableStateFlow(SimilarNotesUiState())
    val similarState: StateFlow<SimilarNotesUiState> = _similarState.asStateFlow()
    private var similarJob: Job? = null

    fun processPhoto(uri: Uri) {
        val app = getApplication<Application>()
        if (!app.isOnline()) {
            _uiState.value = YaadUiState.Error("No internet. Connect and try again.", uri)
            return
        }

        _uiState.value = YaadUiState.Reading
        viewModelScope.launch {
            try {
                when (val result = readPhoto(app, uri)) {
                    is PhotoResult.Unreadable -> {
                        _uiState.value = YaadUiState.Unreadable(uri)
                    }
                    is PhotoResult.Read -> {
                        val n = result.note
                        _uiState.value = YaadUiState.Review(
                            kind = n.kind,
                            title = n.title,
                            date = n.date.orEmpty(),
                            amount = n.amount?.let {
                                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
                            }.orEmpty(),
                            todos = n.todos,
                            text = n.text,
                            photoPath = n.photoPath,
                            unsure = result.unsure,
                            sourceUri = uri
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.value = YaadUiState.Error(t.toAiError().message, uri)
            }
        }
    }

    fun updateReview(
        title: String? = null,
        date: String? = null,
        amount: String? = null,
        todos: String? = null,
        text: String? = null
    ) {
        _uiState.update { state ->
            if (state !is YaadUiState.Review) return@update state
            state.copy(
                title = title ?: state.title,
                date = date ?: state.date,
                amount = amount ?: state.amount,
                todos = todos ?: state.todos,
                text = text ?: state.text
            )
        }
    }

    fun runSizeComparison() {
        val current = _uiState.value as? YaadUiState.Review ?: return
        val uri = current.sourceUri ?: return
        if (current.isComparingSizes) return

        val app = getApplication<Application>()
        if (!app.isOnline()) return

        _uiState.update {
            if (it is YaadUiState.Review) it.copy(isComparingSizes = true) else it
        }
        viewModelScope.launch {
            try {
                val results = compareSizes(app, uri)
                _uiState.update {
                    if (it is YaadUiState.Review) {
                        it.copy(isComparingSizes = false, sizeResults = results)
                    } else it
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update {
                    if (it is YaadUiState.Review) it.copy(isComparingSizes = false) else it
                }
            }
        }
    }

    fun saveReview() {
        val review = _uiState.value as? YaadUiState.Review ?: return
        viewModelScope.launch {
            val validDate = review.date.trim().takeIf { d ->
                d.isNotEmpty() && runCatching { LocalDate.parse(d) }.isSuccess
            }
            val validAmount = review.amount.trim().toDoubleOrNull()?.takeIf { it > 0 }
            val note = Note(
                kind = review.kind,
                title = review.title.trim().ifBlank { "Untitled" },
                text = review.text.trim(),
                date = validDate,
                amount = validAmount,
                todos = review.todos.trim(),
                photoPath = review.photoPath
            )
            noteDao.insert(note)
            indexSoon(getApplication())
            _uiState.value = YaadUiState.Idle
        }
    }

    fun discardReview() {
        val review = _uiState.value as? YaadUiState.Review
        review?.photoPath?.let { path -> runCatching { File(path).delete() } }
        _uiState.value = YaadUiState.Idle
    }

    fun backToNotes() {
        _uiState.value = YaadUiState.Idle
    }



    fun openNoteDetail(note: Note, highlightQuote: String? = null) {
        val app = getApplication<MyApp>()
        val embedder = app.getOrCreateEmbedder()
        if (embedder == null) {
            _similarState.value = SimilarNotesUiState(
                selectedNote = note,
                isModelMissing = true,
                adbCommand = embeddingAdbCommand(app),
                highlightQuote = highlightQuote
            )
            return
        }

        _similarState.value = SimilarNotesUiState(
            selectedNote = note,
            isLoading = true,
            highlightQuote = highlightQuote
        )

        similarJob?.cancel()
        similarJob = viewModelScope.launch {
            try {
                val allNotes = notes.value.ifEmpty { noteDao.list() }
                val top = similarNotes(note, allNotes, embedder)
                    .filter { it.second >= SIMILARITY_LIMIT }

                _similarState.update {
                    it.copy(isLoading = false, matches = top)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _similarState.update {
                    it.copy(
                        isLoading = false,
                        error = t.localizedMessage ?: "Failed to load similar notes."
                    )
                }
            }
        }
    }

    fun closeNoteDetail() {
        similarJob?.cancel()
        _similarState.value = SimilarNotesUiState()
    }

    fun saveTypedNote(kind: String, title: String, text: String, date: String?) {
        val cleanTitle = title.trim()
        val cleanText = text.trim()
        if (cleanTitle.isEmpty() || cleanText.isEmpty()) return
        viewModelScope.launch {
            noteDao.insert(
                Note(
                    kind = kind,
                    title = cleanTitle,
                    text = cleanText,
                    date = date?.trim()?.takeIf { it.isNotEmpty() },
                    amount = null,
                    todos = "",
                    photoPath = null
                )
            )
            indexSoon(getApplication())
        }
    }

}