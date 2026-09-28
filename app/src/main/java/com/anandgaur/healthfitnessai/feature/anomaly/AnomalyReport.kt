package com.anandgaur.healthfitnessai.feature.anomaly

/**
 * Output of a single anomaly-detection pass over a [com.anandgaur.healthfitnessai.core.Constants.ANOMALY_WINDOW_DAYS]
 * window of [com.anandgaur.healthfitnessai.data.local.entity.DailySummary] rows, scored
 * against the user's PERSONAL baseline.
 *
 * All scores are 0f..1f; higher means "more unusual for this specific person". These are
 * factual deviation scores, NOT diagnoses.
 */
data class AnomalyReport(
    val restingHRAnomaly: Float,
    val hrvAnomaly: Float,
    val spO2Anomaly: Float,
    val sleepAnomaly: Float,
    val overallAnomalyScore: Float,
    val requiresMedicalAttention: Boolean,
)
