package com.anandgaur.healthfitnessai.feature.anomaly

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anandgaur.healthfitnessai.core.AiFeatureFlags
import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.data.local.entity.AnomalyRecord
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Severity tier for a surfaced anomaly, matching [AnomalyRecord.severity] values.
 * HIGH: overall score > [Constants.ANOMALY_HIGH_SCORE].
 * MEDIUM: overall score > [Constants.ANOMALY_MEDIUM_SCORE].
 * LOW: any other score >= [Constants.ANOMALY_ALERT_MIN_SCORE].
 */
enum class AnomalySeverity { LOW, MEDIUM, HIGH }

/** UI state for [AnomalyAlertCard]. */
data class AnomalyUiState(
    val killSwitchEnabled: Boolean = true,
    val baselineComplete: Boolean = false,
    val daysCollected: Int = 0,
    val daysRequired: Int = Constants.BASELINE_REQUIRED_DAYS,
    val report: AnomalyReport? = null,
    val severity: AnomalySeverity? = null,
    val latestRecord: AnomalyRecord? = null,
    val isLoading: Boolean = false,
)

@HiltViewModel
class AnomalyViewModel @Inject constructor(
    private val repository: HealthRepository,
    private val flags: AiFeatureFlags,
    private val baselineCollector: BaselineCollector,
    private val detector: AnomalyDetector,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnomalyUiState())
    val uiState: StateFlow<AnomalyUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // React to the kill switch and to unresolved anomalies live; re-evaluate whenever
            // either changes, but the actual detection pass is triggered by refresh().
            combine(
                flags.anomalyEnabled,
                repository.observeUnresolvedAnomalies(),
            ) { anomalyFlagOn, unresolved ->
                anomalyFlagOn to unresolved
            }.collect { (anomalyFlagOn, unresolved) ->
                val killSwitchEnabled = flags.isAnomalyEnabled() && anomalyFlagOn
                _uiState.value = _uiState.value.copy(
                    killSwitchEnabled = killSwitchEnabled,
                    latestRecord = unresolved.firstOrNull { it.anomalyType == OVERALL_TYPE },
                )
                if (killSwitchEnabled) {
                    refresh()
                } else {
                    _uiState.value = _uiState.value.copy(report = null, severity = null)
                }
            }
        }
    }

    /**
     * Runs a fresh detection pass: enforces the kill switch and the 14-day baseline
     * requirement before ever computing/persisting an anomaly.
     */
    fun refresh() {
        if (!flags.isAnomalyEnabled()) {
            _uiState.value = _uiState.value.copy(
                killSwitchEnabled = false,
                report = null,
                severity = null,
            )
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, killSwitchEnabled = true)

            val daysCollected = baselineCollector.daysCollected()
            val baselineComplete = daysCollected >= Constants.BASELINE_REQUIRED_DAYS

            if (!baselineComplete) {
                // Still collecting baseline: no alerts may be raised yet.
                _uiState.value = _uiState.value.copy(
                    baselineComplete = false,
                    daysCollected = daysCollected,
                    report = null,
                    severity = null,
                    isLoading = false,
                )
                return@launch
            }

            val norms = baselineCollector.computePersonalNorms()
            val window = repository.latestDailySummaries(Constants.ANOMALY_WINDOW_DAYS)

            if (window.isEmpty()) {
                _uiState.value = _uiState.value.copy(
                    baselineComplete = true,
                    daysCollected = daysCollected,
                    report = null,
                    severity = null,
                    isLoading = false,
                )
                return@launch
            }

            val report = detector.detect(window, norms)
            val overall = report.overallAnomalyScore

            var severity: AnomalySeverity? = null
            if (overall >= Constants.ANOMALY_ALERT_MIN_SCORE.toFloat()) {
                severity = severityFor(overall)
                val record = AnomalyRecord(
                    date = window.last().date,
                    anomalyType = OVERALL_TYPE,
                    severity = severity.name,
                    score = overall,
                )
                repository.saveAnomaly(record)
            }

            _uiState.value = _uiState.value.copy(
                baselineComplete = true,
                daysCollected = daysCollected,
                report = report,
                severity = severity,
                isLoading = false,
            )
        }
    }

    /** Resolves (dismisses) the currently-shown unresolved anomaly record, if any. */
    fun dismiss() {
        val record = _uiState.value.latestRecord ?: return
        viewModelScope.launch {
            repository.resolveAnomaly(record.id)
            _uiState.value = _uiState.value.copy(latestRecord = null, severity = null, report = null)
        }
    }

    private fun severityFor(score: Float): AnomalySeverity = when {
        score > Constants.ANOMALY_HIGH_SCORE.toFloat() -> AnomalySeverity.HIGH
        score > Constants.ANOMALY_MEDIUM_SCORE.toFloat() -> AnomalySeverity.MEDIUM
        else -> AnomalySeverity.LOW
    }

    private companion object {
        const val OVERALL_TYPE = "OVERALL"
    }
}
