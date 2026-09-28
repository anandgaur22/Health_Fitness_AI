package com.anandgaur.healthfitnessai.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anandgaur.healthfitnessai.core.AiFeatureFlags
import com.anandgaur.healthfitnessai.data.local.entity.HealthInsight
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * UI state for the unified Insights screen.
 */
data class InsightsUiState(
    val insights: List<HealthInsight> = emptyList(),
    val isLoading: Boolean = false,
    val isKillSwitchOn: Boolean = true,
    val errorMessage: String? = null,
) {
    val isEmpty: Boolean get() = insights.isEmpty() && !isLoading
}

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val repository: HealthRepository,
    private val engine: HealthInsightEngine,
    private val flags: AiFeatureFlags,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InsightsUiState(isKillSwitchOn = flags.isInsightsEnabled()))
    val uiState: StateFlow<InsightsUiState> = _uiState.asStateFlow()

    init {
        repository.observeInsights()
            .onEach { insights ->
                _uiState.value = _uiState.value.copy(insights = insights.sortedByDescending { it.generatedDate })
            }
            .launchIn(viewModelScope)

        flags.insightsEnabled
            .onEach { enabled ->
                _uiState.value = _uiState.value.copy(isKillSwitchOn = enabled)
            }
            .launchIn(viewModelScope)
    }

    /**
     * Triggers an on-demand insight generation pass using the current local health data.
     */
    fun generateNow() {
        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)

            val result = engine.generate()

            result.onSuccess { generated ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = if (generated.isEmpty()) {
                        "Not enough data yet — log a few more workouts, meals or sync your wearable."
                    } else {
                        null
                    },
                )
            }.onFailure { throwable ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = throwable.message ?: "Couldn't generate insights right now. Please try again.",
                )
            }
        }
    }

    /**
     * Clears any transient error/info message currently shown to the user.
     */
    fun dismissMessage() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
}
