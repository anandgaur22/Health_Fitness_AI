package com.anandgaur.healthfitnessai.feature.pose

/** Supported exercises for the pose-correction feature. */
enum class ExerciseType {
    SQUAT,
    PUSHUP,
    LUNGE,
    ;

    val displayName: String
        get() = when (this) {
            SQUAT -> "Squat"
            PUSHUP -> "Push-up"
            LUNGE -> "Lunge"
        }
}

/**
 * Result of analyzing a single frame's worth of world landmarks against an exercise's form rules.
 *
 * @param isGoodForm true when no issues are currently active.
 * @param issues human-readable problems detected in the current frame (e.g. "Go deeper").
 * @param positives human-readable praise when form is on-track (e.g. "Great depth!").
 * @param repCompleted true only on the single frame where a full rep (down->up) was just counted.
 * @param formScore 0f..100f, 100 minus a penalty per active issue.
 * @param repCount running total of completed reps for the current session.
 */
data class FormFeedback(
    val isGoodForm: Boolean,
    val issues: List<String>,
    val positives: List<String>,
    val repCompleted: Boolean,
    val formScore: Float,
    val repCount: Int,
)

/**
 * Strategy interface implemented by each exercise-specific rep-counting/form-checking state
 * machine. Implementations are stateful (they track rep phase and rep count) — call [reset]
 * when starting a new session or switching exercises.
 */
interface ExerciseFormChecker {
    val exerciseType: String

    /**
     * Analyzes one frame of MediaPipe world landmarks (indexed per [PoseLandmarks], 33 entries
     * expected; implementations should defensively handle a shorter/empty list by returning a
     * neutral/no-op feedback rather than crashing).
     */
    fun analyze(world: List<Vec3>): FormFeedback

    /** Resets rep count and internal phase state (e.g. when starting a new session). */
    fun reset()
}
