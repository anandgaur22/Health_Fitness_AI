package com.anandgaur.healthfitnessai.feature.pose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anandgaur.healthfitnessai.core.AiFeatureFlags
import com.anandgaur.healthfitnessai.data.local.entity.ExerciseSession
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Per-joint colour-coding hint for the skeleton overlay. */
enum class JointStatus { GOOD, WATCH, BAD }

/**
 * UI state for [WorkoutScreen].
 *
 * @param latestWorldLandmarks most recent frame's 3D world landmarks (for form analysis / debug).
 * @param latestImageLandmarks most recent frame's normalized image-space landmarks, used to draw
 *   the skeleton overlay in screen space.
 * @param jointStatus maps landmark index (see [PoseLandmarks]) to a [JointStatus] for overlay
 *   colour-coding. Joints not present in the map default to [JointStatus.GOOD].
 */
data class PoseUiState(
    val selectedExercise: ExerciseType = ExerciseType.SQUAT,
    val repCount: Int = 0,
    val formScore: Float = 100f,
    val issues: List<String> = emptyList(),
    val positives: List<String> = emptyList(),
    val isGoodForm: Boolean = true,
    val jointStatus: Map<Int, JointStatus> = emptyMap(),
    val latestWorldLandmarks: List<Vec3> = emptyList(),
    val latestImageLandmarks: List<Vec3> = emptyList(),
    val sessionActive: Boolean = false,
    val sessionStartTimeMs: Long = 0L,
    val modelUnavailable: Boolean = false,
    val errorMessage: String? = null,
    val killSwitchOn: Boolean = false,
) {
    /** True when the feature can actually run (kill switch off AND model loaded). */
    val canRun: Boolean get() = !killSwitchOn && !modelUnavailable
}

@HiltViewModel
class PoseViewModel @Inject constructor(
    private val healthRepository: HealthRepository,
    private val flags: AiFeatureFlags,
    private val workoutSaver: com.anandgaur.healthfitnessai.feature.wearables.WorkoutSaver,
    val poseLandmarkerManager: PoseLandmarkerManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PoseUiState(killSwitchOn = !flags.isPoseEnabled()))
    val uiState: StateFlow<PoseUiState> = _uiState.asStateFlow()

    private val checkers: Map<ExerciseType, ExerciseFormChecker> = mapOf(
        ExerciseType.SQUAT to SquatFormChecker(),
        ExerciseType.PUSHUP to PushupFormChecker(),
        ExerciseType.LUNGE to LungeFormChecker(),
    )

    /** Running sum of per-frame form scores collected during the active session, for the average. */
    private var formScoreSum: Double = 0.0
    private var formScoreSampleCount: Int = 0

    init {
        poseLandmarkerManager.onError = { message ->
            _uiState.update { it.copy(modelUnavailable = true, errorMessage = message) }
        }
        if (flags.isPoseEnabled()) {
            poseLandmarkerManager.setup()
            if (poseLandmarkerManager.isAvailable()) {
                _uiState.update { it.copy(modelUnavailable = false, errorMessage = null) }
            }
        }
    }

    fun selectExercise(type: ExerciseType) {
        checkers[type]?.reset()
        _uiState.update {
            it.copy(
                selectedExercise = type,
                repCount = 0,
                formScore = 100f,
                issues = emptyList(),
                positives = emptyList(),
                isGoodForm = true,
                jointStatus = emptyMap(),
            )
        }
    }

    fun startSession() {
        if (!flags.isPoseEnabled()) {
            _uiState.update { it.copy(killSwitchOn = true) }
            return
        }
        checkers[_uiState.value.selectedExercise]?.reset()
        formScoreSum = 0.0
        formScoreSampleCount = 0
        _uiState.update {
            it.copy(
                sessionActive = true,
                sessionStartTimeMs = System.currentTimeMillis(),
                repCount = 0,
                formScore = 100f,
                issues = emptyList(),
                positives = emptyList(),
                isGoodForm = true,
            )
        }
    }

    fun endSession() {
        val state = _uiState.value
        if (!state.sessionActive) return

        val avgFormScore = if (formScoreSampleCount > 0) {
            (formScoreSum / formScoreSampleCount).toFloat()
        } else {
            state.formScore
        }

        val session = ExerciseSession(
            exerciseType = state.selectedExercise.name,
            startTime = state.sessionStartTimeMs,
            endTime = System.currentTimeMillis(),
            repsCompleted = state.repCount,
            avgFormScore = avgFormScore,
            heartRateSamples = emptyList(),
        )

        viewModelScope.launch {
            val id = healthRepository.saveExerciseSession(session)
            // Mirror the completed workout back to Health Connect (Feature 4). Safe no-op if
            // Health Connect is unavailable or the write permission hasn't been granted.
            runCatching { workoutSaver.save(session.copy(id = id)) }
        }

        _uiState.update { it.copy(sessionActive = false) }
    }

    /**
     * Called by [WorkoutScreen]'s analyzer callback with the latest frame's 3D world landmarks.
     * No-ops if the kill switch is on, the model is unavailable, or no session is active.
     */
    fun onLandmarkResult(world: List<Vec3>, imageSpace: List<Vec3> = emptyList()) {
        val current = _uiState.value
        if (current.killSwitchOn || current.modelUnavailable) return

        _uiState.update {
            it.copy(latestWorldLandmarks = world, latestImageLandmarks = imageSpace)
        }

        if (!current.sessionActive) return

        val checker = checkers[current.selectedExercise] ?: return
        val feedback = checker.analyze(world)

        formScoreSum += feedback.formScore
        formScoreSampleCount += 1

        val jointStatus = buildJointStatusMap(current.selectedExercise, feedback)

        _uiState.update {
            it.copy(
                repCount = feedback.repCount,
                formScore = feedback.formScore,
                issues = feedback.issues,
                positives = feedback.positives,
                isGoodForm = feedback.isGoodForm,
                jointStatus = jointStatus,
            )
        }
    }

    /**
     * Maps active issues to specific joints for the skeleton overlay's colour-coding. This is a
     * best-effort heuristic mapping from issue text to the joints most relevant to that issue.
     */
    private fun buildJointStatusMap(exercise: ExerciseType, feedback: FormFeedback): Map<Int, JointStatus> {
        if (feedback.issues.isEmpty()) return emptyMap()

        val map = mutableMapOf<Int, JointStatus>()
        val kneeJoints = listOf(PoseLandmarks.LEFT_KNEE, PoseLandmarks.RIGHT_KNEE)
        val hipJoints = listOf(PoseLandmarks.LEFT_HIP, PoseLandmarks.RIGHT_HIP)
        val ankleJoints = listOf(PoseLandmarks.LEFT_ANKLE, PoseLandmarks.RIGHT_ANKLE)
        val shoulderJoints = listOf(PoseLandmarks.LEFT_SHOULDER, PoseLandmarks.RIGHT_SHOULDER)
        val elbowJoints = listOf(PoseLandmarks.LEFT_ELBOW, PoseLandmarks.RIGHT_ELBOW)

        for (issue in feedback.issues) {
            val affected = when {
                issue.contains("deeper", ignoreCase = true) ||
                    issue.contains("90°", ignoreCase = true) -> kneeJoints

                issue.contains("knee", ignoreCase = true) -> kneeJoints + ankleJoints

                issue.contains("lean", ignoreCase = true) ||
                    issue.contains("torso", ignoreCase = true) ||
                    issue.contains("upright", ignoreCase = true) -> hipJoints + shoulderJoints

                issue.contains("straight", ignoreCase = true) -> hipJoints + shoulderJoints + ankleJoints

                issue.contains("lower", ignoreCase = true) -> elbowJoints

                else -> emptyList()
            }
            affected.forEach { map[it] = JointStatus.BAD }
        }

        // Exercise-specific "watch" joints even if not currently flagged, for visual continuity.
        when (exercise) {
            ExerciseType.SQUAT, ExerciseType.LUNGE -> kneeJoints.forEach { map.putIfAbsent(it, JointStatus.GOOD) }
            ExerciseType.PUSHUP -> elbowJoints.forEach { map.putIfAbsent(it, JointStatus.GOOD) }
        }

        return map
    }

    override fun onCleared() {
        super.onCleared()
        poseLandmarkerManager.close()
    }
}
