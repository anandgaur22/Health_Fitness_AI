package com.anandgaur.healthfitnessai.feature.anomaly

import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.data.local.entity.DailySummary
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import kotlin.math.sqrt
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Establishes and tracks the user's PERSONAL baseline (NON-NEGOTIABLE DESIGN PRINCIPLE:
 * personal baselines, never population averages).
 *
 * No anomaly alert may be raised until at least [Constants.BASELINE_REQUIRED_DAYS] days of
 * [DailySummary] history have been collected for this user. Callers MUST check
 * [isBaselineComplete] before invoking the detector; during the baseline period data is
 * silently collected and no alerts are surfaced.
 */
@Singleton
class BaselineCollector @Inject constructor(
    private val repository: HealthRepository,
) {

    /** True only once at least [Constants.BASELINE_REQUIRED_DAYS] days of history exist. */
    suspend fun isBaselineComplete(): Boolean =
        repository.dailySummaryCount() >= Constants.BASELINE_REQUIRED_DAYS

    /** Number of days of history collected so far, for progress UI ("day X/14"). */
    suspend fun daysCollected(): Int = repository.dailySummaryCount()

    /**
     * Computes [PersonalNorms] (mean & sample standard deviation) for the four baseline
     * metrics, over the most recent [Constants.PERSONAL_NORM_WINDOW_DAYS] days of the user's
     * OWN history. Callers should ensure [isBaselineComplete] first — this will still compute
     * norms from however many rows are available, but they will be low-confidence with very
     * few samples.
     */
    suspend fun computePersonalNorms(): PersonalNorms {
        val history = repository.latestDailySummaries(Constants.PERSONAL_NORM_WINDOW_DAYS)
        return PersonalNorms(
            restingHR = norm(history) { it.restingHeartRate.toDouble() },
            hrv = norm(history) { it.hrvMs.toDouble() },
            spO2 = norm(history) { it.avgSpO2.toDouble() },
            sleep = norm(history) { it.sleepHours.toDouble() },
        )
    }

    /** Mean & sample standard deviation (n-1 denominator) of [selector] over [history]. */
    private fun norm(history: List<DailySummary>, selector: (DailySummary) -> Double): MetricNorm {
        if (history.isEmpty()) return MetricNorm(mean = 0.0, std = 0.0)
        val values = history.map(selector)
        val mean = values.average()
        if (values.size < 2) return MetricNorm(mean = mean, std = 0.0)
        val variance = values.sumOf { (it - mean) * (it - mean) } / (values.size - 1)
        return MetricNorm(mean = mean, std = sqrt(variance))
    }
}
