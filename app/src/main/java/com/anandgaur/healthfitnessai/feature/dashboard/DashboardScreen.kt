package com.anandgaur.healthfitnessai.feature.dashboard

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.anandgaur.healthfitnessai.feature.anomaly.AnomalyAlertCard
import com.anandgaur.healthfitnessai.ui.components.ConfidenceBadge
import com.anandgaur.healthfitnessai.ui.components.GradientButton
import com.anandgaur.healthfitnessai.ui.components.SectionCard
import com.anandgaur.healthfitnessai.ui.components.StatTile
import com.anandgaur.healthfitnessai.ui.components.UnavailableNotice
import com.anandgaur.healthfitnessai.ui.theme.Amber
import com.anandgaur.healthfitnessai.ui.theme.Coral
import com.anandgaur.healthfitnessai.ui.theme.Hairline
import com.anandgaur.healthfitnessai.ui.theme.InkMuted
import com.anandgaur.healthfitnessai.ui.theme.InkStrong
import com.anandgaur.healthfitnessai.ui.theme.Orange
import com.anandgaur.healthfitnessai.ui.theme.Sky
import com.anandgaur.healthfitnessai.ui.theme.VitalGradients
import java.time.LocalTime

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun DashboardScreen(modifier: Modifier = Modifier) {
    val viewModel: DashboardViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsState()
    val phoneSteps by viewModel.phoneSteps.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = viewModel.permissionRequestContract(),
    ) { viewModel.onPermissionsResult() }

    // Phone step counter: on Android 10+ (API 29) needs ACTIVITY_RECOGNITION; below that it's
    // granted at install time. Start listening once granted, stop when leaving the screen.
    val activityPermission = rememberPermissionState(Manifest.permission.ACTIVITY_RECOGNITION)
    val stepsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || activityPermission.status.isGranted
    LaunchedEffect(stepsGranted) {
        if (stepsGranted) {
            viewModel.startStepTracking()
        } else {
            activityPermission.launchPermissionRequest()
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.stopStepTracking() }
    }

    val summary = uiState.latestDailySummary
    val lastWorkout = uiState.latestExerciseSession
    // Prefer live phone steps; fall back to Health Connect's daily summary.
    val steps = if (viewModel.hasStepSensor() && phoneSteps > 0) phoneSteps else summary?.stepCount ?: 0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 4.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HeroCard(steps = steps)

        AnomalyAlertCard()

        // Stat grid
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile(
                icon = Icons.Filled.DirectionsRun,
                value = "$steps",
                label = "Steps",
                accent = Orange,
                modifier = Modifier.weight(1f),
            )
            StatTile(
                icon = Icons.Filled.Timer,
                value = "${uiState.exerciseMinutesToday}m",
                label = "Exercise",
                accent = Sky,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile(
                icon = Icons.Filled.Favorite,
                value = if (summary != null && summary.avgHeartRate > 0f) "${summary.avgHeartRate.toInt()}" else "—",
                label = "Avg HR (bpm)",
                accent = Coral,
                modifier = Modifier.weight(1f),
            )
            StatTile(
                icon = Icons.Filled.LocalFireDepartment,
                value = "${uiState.caloriesToday}",
                label = "kcal today",
                accent = Amber,
                modifier = Modifier.weight(1f),
            )
        }

        // Nutrition
        SectionCard(title = "Nutrition") {
            val goal = uiState.calorieGoal.coerceAtLeast(1)
            val progress = (uiState.caloriesToday.toFloat() / goal).coerceIn(0f, 1f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${uiState.caloriesToday}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = InkStrong,
                )
                Text(
                    "of ${uiState.calorieGoal} kcal",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            GradientProgressBar(progress = progress, modifier = Modifier.padding(top = 10.dp))
        }

        // Last workout
        SectionCard(
            title = "Last Workout",
            trailing = if (lastWorkout != null) {
                { ConfidenceBadge((lastWorkout.avgFormScore / 100f).coerceIn(0f, 1f), label = "form") }
            } else null,
        ) {
            if (lastWorkout == null) {
                Text(
                    "No workouts yet. Start a session to see your form score here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted,
                )
            } else {
                val minutes = ((lastWorkout.endTime - lastWorkout.startTime).coerceAtLeast(0) / 60000L).toInt()
                Text(
                    lastWorkout.exerciseType,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = InkStrong,
                )
                Text(
                    "$minutes min · ${lastWorkout.repsCompleted} reps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted,
                )
            }
        }

        // Sleep & recovery
        SectionCard(title = "Sleep & Recovery") {
            MetricRow("Sleep", if (summary != null && summary.sleepHours > 0f) "${"%.1f".format(summary.sleepHours)} h" else "—")
            MetricRow("Resting HR", if (summary != null && summary.restingHeartRate > 0f) "${summary.restingHeartRate.toInt()} bpm" else "—")
            MetricRow("SpO₂", if (summary != null && summary.avgSpO2 > 0f) "${"%.1f".format(summary.avgSpO2)}%" else "—")
        }

        if (!uiState.healthConnectAvailable || !uiState.permissionsGranted) {
            UnavailableNotice(
                message = if (!uiState.healthConnectAvailable)
                    "Health Connect isn't available here. Install it from the Play Store to sync heart rate, sleep, SpO₂ and steps automatically."
                else
                    "Connect Health Connect to sync your heart rate, sleep, SpO₂ and steps.",
            )
            if (uiState.healthConnectAvailable) {
                GradientButton(
                    text = "Connect Health Connect",
                    onClick = { permissionLauncher.launch(viewModel.requiredPermissions()) },
                )
            }
        }
    }
}

@Composable
private fun HeroCard(steps: Int) {
    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(VitalGradients.heroSweep)
            .padding(22.dp),
    ) {
        Column {
            Text(greeting, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.SemiBold)
            Text(
                "Let's crush today's goals",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                "$steps steps so far — keep moving!",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun GradientProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(50))
            .background(Hairline),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(12.dp)
                .clip(RoundedCornerShape(50))
                .background(VitalGradients.brand),
        )
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = InkMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InkStrong)
    }
}
