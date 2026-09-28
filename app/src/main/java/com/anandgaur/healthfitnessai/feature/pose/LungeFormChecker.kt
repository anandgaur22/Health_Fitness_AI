package com.anandgaur.healthfitnessai.feature.pose

/**
 * Rep state machine for the lunge. The "front" leg is determined dynamically each frame as
 * whichever knee is more flexed (smaller angle) — this keeps the checker working for both
 * left-leg-forward and right-leg-forward lunges without requiring the user to pick a side.
 *
 * Rep counting: begins when the front knee angle drops below [FRONT_KNEE_DOWN_THRESHOLD] and
 * completes when it subsequently rises above [FRONT_KNEE_UP_THRESHOLD].
 */
class LungeFormChecker : ExerciseFormChecker {

    override val exerciseType: String = "LUNGE"

    private var repCount = 0
    private var phase = Phase.UP
    private var reachedGoodDepth = false

    override fun analyze(world: List<Vec3>): FormFeedback {
        if (world.size < PoseLandmarks.NUM_LANDMARKS) {
            return neutralFeedback()
        }

        val leftHip = world[PoseLandmarks.LEFT_HIP]
        val rightHip = world[PoseLandmarks.RIGHT_HIP]
        val leftKnee = world[PoseLandmarks.LEFT_KNEE]
        val rightKnee = world[PoseLandmarks.RIGHT_KNEE]
        val leftAnkle = world[PoseLandmarks.LEFT_ANKLE]
        val rightAnkle = world[PoseLandmarks.RIGHT_ANKLE]
        val leftShoulder = world[PoseLandmarks.LEFT_SHOULDER]
        val rightShoulder = world[PoseLandmarks.RIGHT_SHOULDER]

        val leftKneeAngle = BiomechanicsCalculator.jointAngle(leftHip, leftKnee, leftAnkle)
        val rightKneeAngle = BiomechanicsCalculator.jointAngle(rightHip, rightKnee, rightAnkle)

        // The front (working) leg is whichever knee is more bent this frame.
        val frontIsLeft = leftKneeAngle <= rightKneeAngle
        val frontKneeAngle = if (frontIsLeft) leftKneeAngle else rightKneeAngle
        val frontKnee = if (frontIsLeft) leftKnee else rightKnee
        val frontAnkle = if (frontIsLeft) leftAnkle else rightAnkle

        val frontKneeOverAnkle = BiomechanicsCalculator.isKneeTrackingOverFoot(
            frontKnee, frontAnkle, KNEE_TRACKING_TOLERANCE_M,
        )

        val midShoulder = Vec3(
            (leftShoulder.x + rightShoulder.x) / 2f,
            (leftShoulder.y + rightShoulder.y) / 2f,
            (leftShoulder.z + rightShoulder.z) / 2f,
        )
        val midHip = Vec3(
            (leftHip.x + rightHip.x) / 2f,
            (leftHip.y + rightHip.y) / 2f,
            (leftHip.z + rightHip.z) / 2f,
        )
        // Torso uprightness: compare shoulder-over-hip to a purely vertical reference point
        // directly above the hip. A small angle means the torso is upright; a large angle means
        // the subject is leaning forward.
        val verticalReference = Vec3(midHip.x, midHip.y + 1f, midHip.z)
        val torsoTiltAngle = BiomechanicsCalculator.jointAngle(midShoulder, midHip, verticalReference)

        val issues = mutableListOf<String>()
        val positives = mutableListOf<String>()

        val isDownPhaseOrDeeper = frontKneeAngle < FRONT_KNEE_DOWN_THRESHOLD
        if (isDownPhaseOrDeeper) {
            if (frontKneeAngle > GOOD_DEPTH_MAX_ANGLE) {
                issues += "Bend your front knee to 90°"
            } else {
                positives += "Great depth!"
                reachedGoodDepth = true
            }
        }

        if (!frontKneeOverAnkle) {
            issues += "Keep front knee over your ankle"
        } else if (isDownPhaseOrDeeper) {
            positives += "Knee tracking well"
        }

        if (torsoTiltAngle > MAX_TORSO_TILT_ANGLE) {
            issues += "Keep your torso upright"
        } else if (isDownPhaseOrDeeper) {
            positives += "Upright torso"
        }

        var repCompleted = false
        when (phase) {
            Phase.UP -> {
                if (frontKneeAngle < FRONT_KNEE_DOWN_THRESHOLD) {
                    phase = Phase.DOWN
                }
            }
            Phase.DOWN -> {
                if (frontKneeAngle > FRONT_KNEE_UP_THRESHOLD) {
                    phase = Phase.UP
                    repCount++
                    repCompleted = true
                    if (!reachedGoodDepth) {
                        issues += "Bend your front knee to 90°"
                    }
                    reachedGoodDepth = false
                }
            }
        }

        val formScore = (100f - issues.size * PENALTY_PER_ISSUE).coerceIn(0f, 100f)

        return FormFeedback(
            isGoodForm = issues.isEmpty(),
            issues = issues,
            positives = positives,
            repCompleted = repCompleted,
            formScore = formScore,
            repCount = repCount,
        )
    }

    override fun reset() {
        repCount = 0
        phase = Phase.UP
        reachedGoodDepth = false
    }

    private fun neutralFeedback() = FormFeedback(
        isGoodForm = true,
        issues = emptyList(),
        positives = emptyList(),
        repCompleted = false,
        formScore = 100f,
        repCount = repCount,
    )

    private enum class Phase { UP, DOWN }

    private companion object {
        /** Below this angle the front knee is considered to be descending into the lunge. */
        const val FRONT_KNEE_DOWN_THRESHOLD = 110.0
        /** Above this angle the front knee bend is too shallow (should aim closer to 90°). */
        const val GOOD_DEPTH_MAX_ANGLE = 120.0
        /** Above this angle the front leg is considered to have returned to standing. */
        const val FRONT_KNEE_UP_THRESHOLD = 160.0
        /** Torso tilt (degrees from vertical) beyond which we flag forward lean. */
        const val MAX_TORSO_TILT_ANGLE = 25.0
        const val KNEE_TRACKING_TOLERANCE_M = 0.08f
        const val PENALTY_PER_ISSUE = 20f
    }
}
