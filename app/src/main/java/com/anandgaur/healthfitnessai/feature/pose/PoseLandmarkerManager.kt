package com.anandgaur.healthfitnessai.feature.pose

import android.content.Context
import android.util.Log
import com.anandgaur.healthfitnessai.core.Constants
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thin wrapper around MediaPipe's [PoseLandmarker] running in [RunningMode.LIVE_STREAM].
 *
 * TODO: Download the pose model asset from
 *   https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_full/float16/latest/pose_landmarker_full.task
 *   and place it at: app/src/main/assets/pose_landmarker_full.task
 * Without this file present in the assets folder, [setup] will fail gracefully, set
 * [isAvailable] to false, and invoke [onError] so the UI can show an [com.anandgaur.healthfitnessai.ui.components.UnavailableNotice].
 *
 * Uses MediaPipe's live-stream result-listener callback pattern: callers push frames via
 * [detectAsync] and receive results asynchronously via [onResult] on a MediaPipe-managed thread.
 */
@Singleton
class PoseLandmarkerManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** Invoked (off the main thread) whenever a new pose result is available for a submitted frame. */
    var onResult: (PoseLandmarkerResult, MPImage) -> Unit = { _, _ -> }

    /** Invoked when setup or detection fails (e.g. missing model asset, delegate unsupported). */
    var onError: (String) -> Unit = {}

    private var poseLandmarker: PoseLandmarker? = null
    private var available: Boolean = false

    /**
     * Initializes the underlying [PoseLandmarker]. Safe to call multiple times; a prior
     * instance is closed first. Catches missing-asset and delegate-initialization failures so
     * the rest of the app can degrade gracefully instead of crashing.
     */
    fun setup() {
        close()
        try {
            val baseOptionsBuilder = BaseOptions.builder()
                .setModelAssetPath(Constants.POSE_MODEL_ASSET)
                .setDelegate(Delegate.GPU)

            val baseOptions = baseOptionsBuilder.build()

            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(Constants.POSE_MIN_DETECTION_CONFIDENCE)
                .setMinTrackingConfidence(Constants.POSE_MIN_TRACKING_CONFIDENCE)
                .setMinPosePresenceConfidence(Constants.POSE_MIN_PRESENCE_CONFIDENCE)
                .setResultListener { result, image -> onResult(result, image) }
                .setErrorListener { error ->
                    Log.e(TAG, "PoseLandmarker runtime error", error)
                    available = false
                    onError(error.message ?: "Unknown pose landmarker error")
                }
                .build()

            poseLandmarker = PoseLandmarker.createFromOptions(context, options)
            available = true
        } catch (e: FileNotFoundException) {
            // Model asset not bundled under app/src/main/assets/.
            Log.e(TAG, "Pose model asset missing: ${Constants.POSE_MODEL_ASSET}", e)
            available = false
            poseLandmarker = null
            onError(
                "Pose model not found. Add ${Constants.POSE_MODEL_ASSET} to app/src/main/assets/.",
            )
        } catch (e: IllegalStateException) {
            // Thrown by MediaPipe when the asset can't be resolved/loaded or GPU delegate fails.
            Log.e(TAG, "Failed to initialize PoseLandmarker", e)
            available = false
            poseLandmarker = null
            onError(e.message ?: "Failed to initialize pose landmarker")
        } catch (e: RuntimeException) {
            Log.e(TAG, "Failed to initialize PoseLandmarker", e)
            available = false
            poseLandmarker = null
            onError(e.message ?: "Failed to initialize pose landmarker")
        }
    }

    /**
     * Pushes a single camera frame into the live-stream pipeline. Results arrive asynchronously
     * via [onResult]. No-ops (with [onError]) if the landmarker isn't available.
     */
    fun detectAsync(mpImage: MPImage, timestampMs: Long) {
        val landmarker = poseLandmarker
        if (landmarker == null || !available) {
            onError("Pose landmarker unavailable")
            return
        }
        try {
            landmarker.detectAsync(mpImage, timestampMs)
        } catch (e: IllegalStateException) {
            // Common with out-of-order timestamps when frames arrive faster than inference.
            Log.w(TAG, "detectAsync skipped frame at $timestampMs", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "detectAsync failed", e)
            available = false
            onError(e.message ?: "Pose detection failed")
        }
    }

    fun isAvailable(): Boolean = available && poseLandmarker != null

    fun close() {
        try {
            poseLandmarker?.close()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Error closing PoseLandmarker", e)
        } finally {
            poseLandmarker = null
            available = false
        }
    }

    private companion object {
        const val TAG = "PoseLandmarkerManager"
    }
}
