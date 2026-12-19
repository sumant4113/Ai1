package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.DeviceFacts
import com.ai1.models.Fit
import com.ai1.models.LocalModel
import com.ai1.models.NanoStatus
import com.ai1.models.catalogue
import com.ai1.models.checkNano
import com.ai1.models.fitOf
import com.ai1.models.readDeviceFacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ModelFitItem(
    val model: LocalModel,
    val fit: Fit
)

data class DeviceUiState(
    val facts: DeviceFacts? = null,
    val nanoStatus: NanoStatus? = null,
    val isCheckingNano: Boolean = true,
    val modelFits: List<ModelFitItem> = emptyList(),
    val biggestFittingModel: LocalModel? = null
)

class DeviceViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(DeviceUiState())
    val uiState: StateFlow<DeviceUiState> = _uiState.asStateFlow()

    init {
        loadFactsAndCheckNano()
    }

    private fun loadFactsAndCheckNano() {
        val context = getApplication<Application>()
        viewModelScope.launch {
            // Read hardware specs off the main thread
            val facts = withContext(Dispatchers.Default) {
                readDeviceFacts(context)
            }

            val fits = catalogue.map { model ->
                ModelFitItem(model = model, fit = fitOf(model, facts))
            }

            val biggestFitting = fits
                .filter { it.fit == Fit.FITS }
                .maxByOrNull { it.model.fileGb }
                ?.model

            _uiState.update {
                it.copy(
                    facts = facts,
                    modelFits = fits,
                    biggestFittingModel = biggestFitting
                )
            }

            // Check Gemini Nano support via AICore
            val nano = withContext(Dispatchers.IO) {
                checkNano(context)
            }

            _uiState.update {
                it.copy(
                    nanoStatus = nano,
                    isCheckingNano = false
                )
            }
        }
    }
}