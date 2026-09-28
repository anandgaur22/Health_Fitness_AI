package com.anandgaur.healthfitnessai.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anandgaur.healthfitnessai.ui.components.MedicalDisclaimerCard
import com.anandgaur.healthfitnessai.ui.components.SectionCard
import com.anandgaur.healthfitnessai.ui.theme.Hairline
import com.anandgaur.healthfitnessai.ui.theme.InkMuted
import com.anandgaur.healthfitnessai.ui.theme.InkStrong

/**
 * Privacy & AI controls. Every AI feature can be disabled instantly (kill switch), and cloud
 * backup of health data is off by default and only enabled here with an explicit opt-in.
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val master by viewModel.masterEnabled.collectAsStateWithLifecycle()
    val pose by viewModel.poseEnabled.collectAsStateWithLifecycle()
    val food by viewModel.foodEnabled.collectAsStateWithLifecycle()
    val anomaly by viewModel.anomalyEnabled.collectAsStateWithLifecycle()
    val insights by viewModel.insightsEnabled.collectAsStateWithLifecycle()
    val cloudBackup by viewModel.cloudBackupEnabled.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .padding(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = InkStrong,
        )

        SectionCard(title = "AI kill switch") {
            ToggleRow("Master AI switch", "Turns every AI feature on or off instantly.", master, viewModel::setMaster)
            HorizontalDivider(color = Hairline)
            ToggleRow("Pose correction", "Real-time exercise form checking.", pose, viewModel::setPose, enabled = master)
            ToggleRow("Food recognition", "Photo-based nutrition estimates.", food, viewModel::setFood, enabled = master)
            ToggleRow("Anomaly detection", "Personal-baseline health monitoring.", anomaly, viewModel::setAnomaly, enabled = master)
            ToggleRow("Weekly insights", "Cross-domain health-coach insights.", insights, viewModel::setInsights, enabled = master)
        }

        SectionCard(title = "Data & privacy") {
            ToggleRow(
                "Cloud backup of health data",
                "Off by default. All health data stays on your device unless you enable this.",
                cloudBackup,
                viewModel::setCloudBackup,
            )
            Text(
                "Your health database is encrypted on-device (SQLCipher, AES-256) with a key held " +
                    "in the Android Keystore. Data older than 90 days is deleted automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
            )
        }

        MedicalDisclaimerCard(
            "VitalAI provides AI estimates and general wellbeing information, not medical advice. " +
                "Always consult a qualified healthcare professional for medical concerns.",
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = InkStrong,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
            )
        }
        Switch(
            checked = checked && enabled,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
