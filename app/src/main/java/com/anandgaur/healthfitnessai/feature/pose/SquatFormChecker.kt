package com.anandgaur.healthfitnessai.feature.pose

/**
 * Rep state machine for the squat. Uses the average of both knee angles to be robust to a
 * partial side-on camera view where one leg may be briefly occluded.
 *
 * Rep counting: a rep begins when the average knee angle drops below [KNEE_DOWN_THRESHOLD]
 * (the "down" phase) and completes the moment it subsequently rises back above
 * [KNEE_UP_THRESHOLD] (the "up"/lockout phase). This down->up transition is what increments
 * [repCount] exactly once per squat.
 */
class SquatFormChecker : ExerciseFormChecker {

    override val exerciseType: String = "SQUAT"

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
        val avgKneeAngle = (leftKneeAngle + rightKneeAngle) / 2.0

        // Torso/back lean: angle at the hip between shoulder and knee. A very small angle means
        // the torso has collapsed forward toward the thighs.
        val midHip = Vec3(
            (leftHip.x + rightHip.x) / 2f,
            (leftHip.y + rightHip.y) / 2f,
            (leftHip.z + rightHip.z) / 2f,
        )
        val midShoulder = Vec3(
            (leftShoulder.x + rightShoulder.x) / 2f,
            (leftShoulder.y + rightShoulder.y) / 2f,
            (leftShoulder.z + rightShoulder.z) / 2f,
        )
        val midKnee = Vec3(
            (leftKnee.x + rightKnee.x) / 2f,
            (leftKnee.y + rightKnee.y) / 2f,
            (leftKnee.z + rightKnee.z) / 2f,
        )
        val hipAngle = BiomechanicsCalculator.jointAngle(midShoulder, midHip, midKnee)

        val leftKneeOverFoot = BiomechanicsCalculator.isKneeTrackingOverFoot(
            leftKnee, leftAnkle, KNEE_TRACKING_TOLERANCE_M,
        )
        val rightKneeOverFoot = BiomechanicsCalculator.isKneeTrackingOverFoot(
            rightKnee, rightAnkle, KNEE_TRACKING_TOLERANCE_M,
        )
        val kneesCaveIn = !leftKneeOverFoot || !rightKneeOverFoot

        val issues = mutableListOf<String>()
        val positives = mutableListOf<String>()

        val isDownPhaseOrDeeper = avgKneeAngle < KNEE_DOWN_THRESHOLD
        if (isDownPhaseOrDeeper) {
            if (avgKneeAngle > GOOD_DEPTH_THRESHOLD) {
                issues += "Go deeper — aim for 90°"
            } else {
                positives += "Great depth!"
                reachedGoodDepth = true
            }
        }

        if (kneesCaveIn) {
            issues += "Keep knees over feet"
        } else if (isDownPhaseOrDeeper) {
            positives += "Knees tracking well"
        }

        if (hipAngle < MIN_BACK_ANGLE) {
            issues += "Don't lean too far forward"
        } else if (isDownPhaseOrDeeper) {
            positives += "Good upright chest"
        }

        var repCompleted = false
        when (phase) {
            Phase.UP -> {
                if (avgKneeAngle < KNEE_DOWN_THRESHOLD) {
                    phase = Phase.DOWN
                }
            }
            Phase.DOWN -> {
                if (avgKneeAngle > KNEE_UP_THRESHOLD) {
                    phase = Phase.UP
                    repCount++
                    repCompleted = true
                    if (!reachedGoodDepth) {
                        issues += "Go deeper — aim for 90°"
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
        /** Below this angle we consider the lifter to be descending into the squat. */
        const val KNEE_DOWN_THRESHOLD = 110.0
        /** At/below this angle the squat has reached a good, safe depth (~90 degrees). */
        const val GOOD_DEPTH_THRESHOLD = 100.0
        /** Above this angle we consider the lifter to have stood back up (lockout). */
        const val KNEE_UP_THRESHOLD = 160.0
        /** Hip/back angle below this suggests excessive forward lean. */
        const val MIN_BACK_ANGLE = 45.0
        const val KNEE_TRACKING_TOLERANCE_M = 0.08f
        const val PENALTY_PER_ISSUE = 20f
    }
}
