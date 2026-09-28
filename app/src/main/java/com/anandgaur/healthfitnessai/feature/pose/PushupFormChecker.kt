package com.anandgaur.healthfitnessai.feature.pose

/**
 * Rep state machine for the push-up. Uses the average of both elbow angles (shoulder-elbow-wrist)
 * for depth, and the shoulder-hip-ankle angle to detect sagging/piking (loss of a straight
 * body-line, i.e. plank position).
 *
 * Rep counting: begins when the average elbow angle drops below [ELBOW_DOWN_THRESHOLD] (lowering
 * phase) and completes when it subsequently rises above [ELBOW_UP_THRESHOLD] (press to lockout).
 */
class PushupFormChecker : ExerciseFormChecker {

    override val exerciseType: String = "PUSHUP"

    private var repCount = 0
    private var phase = Phase.UP
    private var reachedGoodDepth = false

    override fun analyze(world: List<Vec3>): FormFeedback {
        if (world.size < PoseLandmarks.NUM_LANDMARKS) {
            return neutralFeedback()
        }

        val leftShoulder = world[PoseLandmarks.LEFT_SHOULDER]
        val rightShoulder = world[PoseLandmarks.RIGHT_SHOULDER]
        val leftElbow = world[PoseLandmarks.LEFT_ELBOW]
        val rightElbow = world[PoseLandmarks.RIGHT_ELBOW]
        val leftWrist = world[PoseLandmarks.LEFT_WRIST]
        val rightWrist = world[PoseLandmarks.RIGHT_WRIST]
        val leftHip = world[PoseLandmarks.LEFT_HIP]
        val rightHip = world[PoseLandmarks.RIGHT_HIP]
        val leftAnkle = world[PoseLandmarks.LEFT_ANKLE]
        val rightAnkle = world[PoseLandmarks.RIGHT_ANKLE]

        val leftElbowAngle = BiomechanicsCalculator.jointAngle(leftShoulder, leftElbow, leftWrist)
        val rightElbowAngle = BiomechanicsCalculator.jointAngle(rightShoulder, rightElbow, rightWrist)
        val avgElbowAngle = (leftElbowAngle + rightElbowAngle) / 2.0

        val midShoulder = midpoint(leftShoulder, rightShoulder)
        val midHip = midpoint(leftHip, rightHip)
        val midAnkle = midpoint(leftAnkle, rightAnkle)
        val bodyLineAngle = BiomechanicsCalculator.jointAngle(midShoulder, midHip, midAnkle)

        val issues = mutableListOf<String>()
        val positives = mutableListOf<String>()

        val isDownPhaseOrDeeper = avgElbowAngle < ELBOW_DOWN_THRESHOLD
        if (isDownPhaseOrDeeper) {
            if (avgElbowAngle <= DEEP_ELBOW_THRESHOLD) {
                positives += "Great depth!"
                reachedGoodDepth = true
            }
            // Between DEEP and DOWN thresholds is acceptable but shallow; no explicit issue,
            // it simply won't count as "reachedGoodDepth".
        }

        if (bodyLineAngle < STRAIGHT_BODY_THRESHOLD) {
            issues += "Keep your body straight"
        } else if (isDownPhaseOrDeeper) {
            positives += "Body line looks straight"
        }

        var repCompleted = false
        when (phase) {
            Phase.UP -> {
                if (avgElbowAngle < ELBOW_DOWN_DEEP_PHASE_THRESHOLD) {
                    phase = Phase.DOWN
                }
            }
            Phase.DOWN -> {
                if (avgElbowAngle > ELBOW_UP_THRESHOLD) {
                    phase = Phase.UP
                    repCount++
                    repCompleted = true
                    if (!reachedGoodDepth) {
                        issues += "Lower down further — aim for 90° elbows"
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

    private fun midpoint(a: Vec3, b: Vec3) = Vec3((a.x + b.x) / 2f, (a.y + b.y) / 2f, (a.z + b.z) / 2f)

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
        /** Elbow angle above this is considered "top"/lockout (not counted as depth). */
        const val ELBOW_DOWN_THRESHOLD = 110.0
        /** Elbow angle used to transition into the DOWN rep phase. */
        const val ELBOW_DOWN_DEEP_PHASE_THRESHOLD = 90.0
        /** At/below this angle the push-up is considered a "deep" rep. */
        const val DEEP_ELBOW_THRESHOLD = 90.0
        /** Above this angle we consider the arms extended back to lockout. */
        const val ELBOW_UP_THRESHOLD = 160.0
        /** Shoulder-hip-ankle angle below this indicates sagging hips or a piked butt. */
        const val STRAIGHT_BODY_THRESHOLD = 160.0
        const val PENALTY_PER_ISSUE = 20f
    }
}
