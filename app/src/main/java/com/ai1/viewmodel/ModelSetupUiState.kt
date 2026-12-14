package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.ai1.models.MODEL
import com.ai1.models.ModelState
import com.ai1.models.WORK
import com.ai1.models.modelFile
import com.ai1.models.modelState
import com.ai1.models.startModelDownload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ModelSetupUiState(
    val modelState: ModelState = ModelState.NotDownloaded,
    val wifiOnly: Boolean = true,
    val totalMb: Long = MODEL.sizeBytes / 1_000_000
)

class ModelSetupViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ModelSetupUiState())
    val uiState: StateFlow<ModelSetupUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            modelState(application).collect { state ->
                _uiState.update { it.copy(modelState = state) }
            }
        }
    }

    fun onWifiOnlyChange(enabled: Boolean) {
        val currentState = _uiState.value.modelState
        _uiState.update { it.copy(wifiOnly = enabled) }

        // If a download is active or waiting, re-enqueue with updated network constraint
        if (currentState is ModelState.Waiting || currentState is ModelState.Downloading) {
            startModelDownload(getApplication(), wifiOnly = enabled, replace = true)
        }
    }

    fun startDownload() {
        val replace = _uiState.value.modelState is ModelState.Failed
        startModelDownload(
            context = getApplication(),
            wifiOnly = _uiState.value.wifiOnly,
            replace = replace
        )
    }

    fun cancelDownload() {
        WorkManager.getInstance(getApplication()).cancelUniqueWork(WORK)
    }

    fun deleteDownloadedModel() {
        modelFile(getApplication()).delete()
        WorkManager.getInstance(getApplication()).pruneWork()
        _uiState.update { it.copy(modelState = ModelState.NotDownloaded) }
    }
}