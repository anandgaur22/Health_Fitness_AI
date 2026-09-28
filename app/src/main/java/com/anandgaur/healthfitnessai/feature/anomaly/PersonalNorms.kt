package com.anandgaur.healthfitnessai.feature.anomaly

import kotlin.math.abs

/**
 * Mean & standard deviation for a single vital-sign metric, computed over the user's OWN
 * history (never a population average — NON-NEGOTIABLE DESIGN PRINCIPLE: personal baselines).
 */
data class MetricNorm(val mean: Double, val std: Double) {

    /**
     * Standard z-score of [value] against this personal norm. Guards against a zero (or
     * effectively zero) standard deviation — e.g. a metric that hasn't varied at all during
     * the baseline window — by returning 0.0 rather than dividing by zero / producing NaN or
     * Infinity.
     */
    fun zScore(value: Double): Double {
        if (std == 0.0 || abs(std) < MIN_STD) return 0.0
        return (value - mean) / std
    }

    private companion object {
        const val MIN_STD = 1e-6
    }
}

/**
 * The full set of personal norms used by the anomaly detector, one [MetricNorm] per vital
 * sign that feeds the model / statistical fallback. Computed by [BaselineCollector] over a
 * rolling window of the user's own recent history.
 */
data class PersonalNorms(
    val restingHR: MetricNorm,
    val hrv: MetricNorm,
    val spO2: MetricNorm,
    val sleep: MetricNorm,
)
