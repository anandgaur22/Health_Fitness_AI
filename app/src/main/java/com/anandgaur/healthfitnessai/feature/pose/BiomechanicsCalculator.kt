package com.anandgaur.healthfitnessai.feature.pose

import kotlin.math.acos
import kotlin.math.sqrt

/**
 * A simple 3D point. We deliberately consume MediaPipe's *world* landmarks (metric, hip-relative
 * 3D coordinates — [com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult.worldLandmarks])
 * rather than the normalized 2D image-space landmarks. World coordinates are camera-angle
 * invariant: a 90-degree knee bend measures ~90 degrees whether the phone is mounted straight-on,
 * angled, or at a distance, because the coordinates are reconstructed in real-world metric space
 * relative to the subject's hips rather than projected onto the 2D image plane.
 */
data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun magnitude(): Float = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
}

/**
 * Named indices into MediaPipe's 33-point BlazePose topology. Only the landmarks relevant to
 * squat / pushup / lunge form-checking are enumerated, but the full canonical set is included
 * for completeness and future exercises.
 */
object PoseLandmarks {
    const val NOSE = 0
    const val LEFT_EYE_INNER = 1
    const val LEFT_EYE = 2
    const val LEFT_EYE_OUTER = 3
    const val RIGHT_EYE_INNER = 4
    const val RIGHT_EYE = 5
    const val RIGHT_EYE_OUTER = 6
    const val LEFT_EAR = 7
    const val RIGHT_EAR = 8
    const val MOUTH_LEFT = 9
    const val MOUTH_RIGHT = 10
    const val LEFT_SHOULDER = 11
    const val RIGHT_SHOULDER = 12
    const val LEFT_ELBOW = 13
    const val RIGHT_ELBOW = 14
    const val LEFT_WRIST = 15
    const val RIGHT_WRIST = 16
    const val LEFT_PINKY = 17
    const val RIGHT_PINKY = 18
    const val LEFT_INDEX = 19
    const val RIGHT_INDEX = 20
    const val LEFT_THUMB = 21
    const val RIGHT_THUMB = 22
    const val LEFT_HIP = 23
    const val RIGHT_HIP = 24
    const val LEFT_KNEE = 25
    const val RIGHT_KNEE = 26
    const val LEFT_ANKLE = 27
    const val RIGHT_ANKLE = 28
    const val LEFT_HEEL = 29
    const val RIGHT_HEEL = 30
    const val LEFT_FOOT_INDEX = 31
    const val RIGHT_FOOT_INDEX = 32

    const val NUM_LANDMARKS = 33

    /** Bone connections used to draw the skeleton overlay. */
    val CONNECTIONS: List<Pair<Int, Int>> = listOf(
        LEFT_SHOULDER to RIGHT_SHOULDER,
        LEFT_SHOULDER to LEFT_ELBOW,
        LEFT_ELBOW to LEFT_WRIST,
        RIGHT_SHOULDER to RIGHT_ELBOW,
        RIGHT_ELBOW to RIGHT_WRIST,
        LEFT_SHOULDER to LEFT_HIP,
        RIGHT_SHOULDER to RIGHT_HIP,
        LEFT_HIP to RIGHT_HIP,
        LEFT_HIP to LEFT_KNEE,
        LEFT_KNEE to LEFT_ANKLE,
        RIGHT_HIP to RIGHT_KNEE,
        RIGHT_KNEE to RIGHT_ANKLE,
        LEFT_ANKLE to LEFT_HEEL,
        LEFT_HEEL to LEFT_FOOT_INDEX,
        RIGHT_ANKLE to RIGHT_HEEL,
        RIGHT_HEEL to RIGHT_FOOT_INDEX,
        NOSE to LEFT_SHOULDER,
        NOSE to RIGHT_SHOULDER,
    )
}

/**
 * Pure-math biomechanics helpers operating on MediaPipe 3D *world* landmarks (see [Vec3] doc).
 * Because world landmarks are metric and camera-angle invariant, every angle computed here holds
 * regardless of where the phone is placed relative to the subject.
 */
object BiomechanicsCalculator {

    /**
     * Angle at vertex [b], formed by rays B->A and B->C, in degrees (0..180).
     * Computed via the dot-product formula: cos(theta) = (BA . BC) / (|BA| * |BC|).
     */
    fun jointAngle(a: Vec3, b: Vec3, c: Vec3): Double {
        val ba = a - b
        val bc = c - b
        val baMag = ba.magnitude()
        val bcMag = bc.magnitude()
        if (baMag == 0f || bcMag == 0f) return 0.0

        val cosTheta = (ba.dot(bc) / (baMag * bcMag)).toDouble().coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cosTheta))
    }

    /**
     * True if the knee is tracking safely over the foot (i.e. not caving inward/outward past
     * [tolerance] metres in the horizontal (x) axis relative to the ankle). MediaPipe world
     * coordinates are in metres, so a small tolerance (e.g. 0.05f-0.08f) catches valgus collapse
     * ("knees caving in") without false-positiving on normal stance width variation.
     */
    fun isKneeTrackingOverFoot(knee: Vec3, ankle: Vec3, tolerance: Float): Boolean {
        val horizontalOffset = kotlin.math.abs(knee.x - ankle.x)
        return horizontalOffset <= tolerance
    }
}
