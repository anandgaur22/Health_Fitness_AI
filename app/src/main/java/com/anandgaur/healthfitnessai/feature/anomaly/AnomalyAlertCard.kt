package com.anandgaur.healthfitnessai.feature.anomaly

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.ui.components.ConfidenceBadge
import com.anandgaur.healthfitnessai.ui.components.MedicalDisclaimerCard
import com.anandgaur.healthfitnessai.ui.components.SectionCard

/**
 * Dashboard card for Feature 3 (Anomaly Detection).
 *
 * Behaviour:
 * - Kill switch off ([AiFeatureFlags.isAnomalyEnabled] false) -> renders nothing.
 * - Baseline not yet complete -> a subtle "learning your baseline" notice, no alert copy.
 * - Baseline complete but no anomaly qualifies (overall < [Constants.ANOMALY_ALERT_MIN_SCORE])
 *   -> renders nothing (nothing noteworthy to show).
 * - Baseline complete and an anomaly qualifies -> severity-tiered, always-factual copy, a
 *   [ConfidenceBadge], per-metric observations, and the standard medical disclaimer.
 */
@Composable
fun AnomalyAlertCard(modifier: Modifier = Modifier) {
    val viewModel: AnomalyViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsState()

    if (!uiState.killSwitchEnabled) {
        return
    }

    if (!uiState.baselineComplete) {
        SectionCard(
            title = "Learning your baseline",
            modifier = modifier,
        ) {
            Text(
                text = "Day ${uiState.daysCollected}/${uiState.daysRequired} — " +
                    "we're learning your personal patterns before showing any alerts.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }

    val report = uiState.report
    val severity = uiState.severity
    if (report == null || severity == null || report.overallAnomalyScore < Constants.ANOMALY_ALERT_MIN_SCORE.toFloat()) {
        return
    }

    val (title, body) = when (severity) {
        AnomalySeverity.HIGH -> "Unusual health pattern detected" to
            "If you feel unwell, please consult a healthcare provider. This is not a medical diagnosis."
        AnomalySeverity.MEDIUM -> "Minor variation from your baseline" to
            "A few of your vitals differ slightly from your usual pattern. Consider keeping an eye " +
                "on how you feel over the next day; no action is required unless symptoms appear."
        AnomalySeverity.LOW -> "Small change noticed" to
            "This may reflect normal variation — no action needed."
    }

    SectionCard(
        title = title,
        modifier = modifier,
        trailing = {
            ConfidenceBadge(confidence = report.overallAnomalyScore, label = "anomaly")
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = body, style = MaterialTheme.typography.bodyMedium)

            MetricObservation("Resting heart rate", report.restingHRAnomaly)
            MetricObservation("Heart rate variability", report.hrvAnomaly)
            MetricObservation("Blood oxygen (SpO2)", report.spO2Anomaly)
            MetricObservation("Sleep duration", report.sleepAnomaly)

            if (severity == AnomalySeverity.HIGH) {
                Text(
                    text = "We recommend discussing this pattern with a healthcare professional, " +
                        "especially if it persists or is accompanied by other symptoms.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            MedicalDisclaimerCard(text = Constants.MEDICAL_DISCLAIMER)
        }
    }
}

/** A single factual, non-diagnostic per-metric observation line. */
@Composable
private fun MetricObservation(label: String, score: Float) {
    val descriptor = when {
        score >= Constants.ANOMALY_HIGH_SCORE.toFloat() -> "notably different from your baseline"
        score >= Constants.ANOMALY_MEDIUM_SCORE.toFloat() -> "somewhat different from your baseline"
        score >= Constants.ANOMALY_ALERT_MIN_SCORE.toFloat() -> "slightly different from your baseline"
        else -> "within your usual range"
    }
    Text(
        text = "$label: $descriptor.",
        style = MaterialTheme.typography.bodySmall,
    )
}
