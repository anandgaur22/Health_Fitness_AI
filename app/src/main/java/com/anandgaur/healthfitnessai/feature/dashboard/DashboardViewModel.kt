package com.anandgaur.healthfitnessai.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anandgaur.healthfitnessai.core.AiFeatureFlags
import com.anandgaur.healthfitnessai.data.local.entity.DailySummary
import com.anandgaur.healthfitnessai.data.local.entity.ExerciseSession
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import com.anandgaur.healthfitnessai.feature.wearables.HealthConnectManager
import com.anandgaur.healthfitnessai.feature.wearables.HealthDataReader
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Approximate daily calorie goal used to render progress on the dashboard's nutrition card. */
const val DEFAULT_CALORIE_GOAL = 2000

/** UI state for [DashboardScreen]. */
data class DashboardUiState(
    val healthConnectAvailable: Boolean = false,
    val permissionsGranted: Boolean = false,
    val latestDailySummary: DailySummary? = null,
    val latestExerciseSession: ExerciseSession? = null,
    val caloriesToday: Int = 0,
    val calorieGoal: Int = DEFAULT_CALORIE_GOAL,
    val isLoading: Boolean = false,
) {
    /** Duration of the latest recorded workout, in whole minutes (0 if none recorded). */
    val exerciseMinutesToday: Int
        get() {
            val session = latestExerciseSession ?: return 0
            val durationMillis = (session.endTime - session.startTime).coerceAtLeast(0)
            return TimeUnit.MILLISECONDS.toMinutes(durationMillis).toInt()
        }
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: HealthRepository,
    private val healthConnectManager: HealthConnectManager,
    private val healthDataReader: HealthDataReader,
    private val stepCounterManager: com.anandgaur.healthfitnessai.feature.wearables.StepCounterManager,
    private val featureFlags: AiFeatureFlags,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    /** Live step count from the phone's hardware sensor (independent of Health Connect). */
    val phoneSteps: StateFlow<Int> = stepCounterManager.stepsToday
    fun hasStepSensor(): Boolean = stepCounterManager.isAvailable()

    /** Begin/stop listening to the hardware step counter (call from the screen's lifecycle). */
    fun startStepTracking() = stepCounterManager.start()
    fun stopStepTracking() = stepCounterManager.stop()

    init {
        val zoneId = ZoneId.systemDefault()
        val startOfToday = LocalDate.now(zoneId).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()

        viewModelScope.launch {
            combine(
                repository.observeLatestDailySummary(),
                repository.observeLatestExerciseSession(),
                repository.observeCaloriesBetween(startOfToday, now),
            ) { summary, session, calories ->
                Triple(summary, session, calories)
            }.collect { (summary, session, calories) ->
                _uiState.value = _uiState.value.copy(
                    latestDailySummary = summary,
                    latestExerciseSession = session,
                    caloriesToday = calories,
                )
            }
        }

        sync()
    }

    /** Re-checks Health Connect availability/permission state, e.g. on screen resume. */
    fun refreshAvailability() {
        viewModelScope.launch {
            val available = healthConnectManager.isAvailable()
            val granted = if (available) healthConnectManager.checkPermissions() else false
            _uiState.value = _uiState.value.copy(
                healthConnectAvailable = available,
                permissionsGranted = granted,
            )
        }
    }

    /**
     * Pulls fresh vitals from Health Connect into the shared repository. No-ops when the AI
     * master kill switch is off, Health Connect is unavailable, or permissions have not been
     * granted (graceful degradation, NON-NEGOTIABLE DESIGN PRINCIPLE #7 and #8).
     */
    fun sync() {
        viewModelScope.launch {
            if (!featureFlags.masterEnabled.value) {
                return@launch
            }

            if (!healthConnectManager.isAvailable()) {
                _uiState.value = _uiState.value.copy(
                    healthConnectAvailable = false,
                    permissionsGranted = false,
                )
                return@launch
            }

            val granted = healthConnectManager.checkPermissions()
            _uiState.value = _uiState.value.copy(
                healthConnectAvailable = true,
                permissionsGranted = granted,
            )
            if (!granted) return@launch

            _uiState.value = _uiState.value.copy(isLoading = true)
            healthDataReader.syncTodaySummary()
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
    }

    /** Called after the Health Connect permission request UI returns a result. */
    fun onPermissionsResult() {
        refreshAvailability()
        sync()
    }

    /** The Health Connect permission set this dashboard needs, for the connect button. */
    fun requiredPermissions(): Set<String> = healthConnectManager.permissions

    /** Activity result contract used to launch the Health Connect permission request UI. */
    fun permissionRequestContract() = healthConnectManager.permissionRequestContract()
}
