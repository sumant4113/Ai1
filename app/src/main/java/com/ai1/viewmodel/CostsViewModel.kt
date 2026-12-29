package com.ai1.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ai1.models.CallCost
import com.ai1.models.Yaad
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeatureShare(
    val feature: String,
    val usd: Double,
    val share: Float
)

data class CostsUiState(
    val spentUsd: Double = 0.0,
    val dailyLimitUsd: Double = 0.02,
    val inrPerUsdInput: String = "85",
    val featureShares: List<FeatureShare> = emptyList(),
    val cacheRate: Double = 0.0,
    val cacheHits: Int = 0,
    val avgAnswerCostUsd: Double = 0.0,
    val whatIfUsersInput: String = "1000",
    val whatIfQuestionsPerDayInput: String = "10",
    val recentCalls: List<CallCost> = emptyList()
) {
    val inrRate: Double get() = inrPerUsdInput.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 85.0
    val whatIfUsers: Long get() = whatIfUsersInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val whatIfQpd: Long get() = whatIfQuestionsPerDayInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val whatIfMonthlyUsd: Double get() = whatIfUsers * whatIfQpd * 30.0 * avgAnswerCostUsd
}

class CostsViewModel(application: Application) : AndroidViewModel(application) {

    private val meter = Yaad.costMeter
    private val cache = Yaad.answerCache

    private val _uiState = MutableStateFlow(CostsUiState())
    val uiState: StateFlow<CostsUiState> = _uiState.asStateFlow()

    init {
        Yaad.init(application)
        viewModelScope.launch {
            combine(meter.updates, cache.updates) { _, _ -> Unit }.collect {
                refresh()
            }
        }
        refresh()
    }

    fun refresh() {
        val byFeature = meter.byFeature().entries.sortedByDescending { it.value }
        val total = byFeature.sumOf { it.value }.coerceAtLeast(1e-12)
        val shares = byFeature.map { (name, usd) ->
            FeatureShare(
                feature = name,
                usd = usd,
                share = (usd / total).toFloat().coerceIn(0f, 1f)
            )
        }

        _uiState.update {
            it.copy(
                spentUsd = meter.spentToday(),
                dailyLimitUsd = meter.dailyLimitUsd,
                featureShares = shares,
                cacheRate = meter.cacheRate(),
                cacheHits = cache.hits,
                avgAnswerCostUsd = meter.averageAnswerCostUsd(),
                recentCalls = meter.recentCalls(20)
            )
        }
    }

    fun onInrRateChange(value: String) {
        _uiState.update { it.copy(inrPerUsdInput = value) }
    }

    fun onUsersChange(value: String) {
        _uiState.update { it.copy(whatIfUsersInput = value) }
    }

    fun onQuestionsPerDayChange(value: String) {
        _uiState.update { it.copy(whatIfQuestionsPerDayInput = value) }
    }

    fun setDailyLimit(limitUsd: Double) {
        meter.setDailyLimit(limitUsd)
    }

    fun clearAnswerCache() {
        cache.clear()
    }
}