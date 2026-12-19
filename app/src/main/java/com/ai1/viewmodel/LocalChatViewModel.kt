package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.LocalLlm
import com.ai1.models.ReplyStats
import com.ai1.models.sendMeasured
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

sealed interface LocalModelStatus {
    data class MissingFile(val adbCommand: String, val expectedPath: String) : LocalModelStatus
    data object NotLoaded : LocalModelStatus
    data object Loading : LocalModelStatus
    data class Loaded(val backend: String, val loadTimeMs: Long) : LocalModelStatus
}

data class LocalChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val stats: ReplyStats? = null
)

data class LocalChatUiState(
    val modelStatus: LocalModelStatus = LocalModelStatus.NotLoaded,
    val messages: List<LocalChatMessage> = emptyList(),
    val inputText: String = "",
    val isStreaming: Boolean = false,
    val errorMessage: String? = null
)

class LocalChatViewModel(application: Application) : AndroidViewModel(application) {

    private val localLlm = LocalLlm(application)
    private val modelFile = File(application.getExternalFilesDir(null), "gemma.litertlm")

    private val _uiState = MutableStateFlow(LocalChatUiState())
    val uiState: StateFlow<LocalChatUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null

    init {
        checkFileStatus()
    }

    fun checkFileStatus() {
        if (!modelFile.exists()) {
            val pkg = getApplication<Application>().packageName
            val adb = "adb push gemma.litertlm /sdcard/Android/data/$pkg/files/"
            _uiState.update {
                it.copy(modelStatus = LocalModelStatus.MissingFile(adb, modelFile.absolutePath))
            }
        } else {
            if (_uiState.value.modelStatus !is LocalModelStatus.Loaded) {
                _uiState.update { it.copy(modelStatus = LocalModelStatus.NotLoaded) }
            }
        }
    }

    fun onInputChange(newText: String) {
        _uiState.update { it.copy(inputText = newText) }
    }

    fun loadModel(targetFile: File = modelFile) {
        if (!targetFile.exists()) {
            checkFileStatus()
            return
        }
        if (_uiState.value.modelStatus is LocalModelStatus.Loaded) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    modelStatus = LocalModelStatus.Loading,
                    errorMessage = null
                )
            }
            try {
                val loadTime = localLlm.load(targetFile)
                _uiState.update {
                    it.copy(
                        modelStatus = LocalModelStatus.Loaded(
                            backend = localLlm.backend,
                            loadTimeMs = loadTime
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        modelStatus = LocalModelStatus.NotLoaded,
                        errorMessage = e.localizedMessage ?: "Failed to load model file into memory."
                    )
                }
            }
        }
    }
    fun sendMessage() {
        val prompt = _uiState.value.inputText.trim()
        if (prompt.isEmpty() || _uiState.value.isStreaming) return
        if (_uiState.value.modelStatus !is LocalModelStatus.Loaded) return

        val userMessage = LocalChatMessage(isUser = true, text = prompt)
        val assistantMessageId = System.nanoTime()

        _uiState.update { state ->
            state.copy(
                inputText = "",
                isStreaming = true,
                errorMessage = null,
                messages = state.messages + userMessage + LocalChatMessage(
                    id = assistantMessageId,
                    isUser = false,
                    text = ""
                )
            )
        }

        streamJob?.cancel()
        streamJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val stats = localLlm.sendMeasured(prompt) { chunk ->
                    _uiState.update { state ->
                        val updated = state.messages.map { msg ->
                            if (msg.id == assistantMessageId) {
                                msg.copy(text = msg.text + chunk)
                            } else msg
                        }
                        state.copy(messages = updated)
                    }
                }

                _uiState.update { state ->
                    val updated = state.messages.map { msg ->
                        if (msg.id == assistantMessageId) {
                            msg.copy(stats = stats)
                        } else msg
                    }
                    state.copy(messages = updated, isStreaming = false)
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isStreaming = false) }
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        isStreaming = false,
                        errorMessage = e.localizedMessage ?: "Inference error occurred."
                    )
                }
            }
        }
    }

    fun stopStreaming() {
        streamJob?.cancel()
        streamJob = null
        _uiState.update { it.copy(isStreaming = false) }
    }

    fun newChat() {
        stopStreaming()
        localLlm.newChat()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                inputText = "",
                errorMessage = null
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        localLlm.close()
    }
}