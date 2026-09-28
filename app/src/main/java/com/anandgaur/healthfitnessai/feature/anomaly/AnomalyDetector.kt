package com.anandgaur.healthfitnessai.feature.anomaly

import android.content.Context
import android.util.Log
import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.data.local.entity.DailySummary
import dagger.hilt.android.qualifiers.ApplicationContext
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.io.IOException
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * On-device anomaly detector over a rolling [Constants.ANOMALY_WINDOW_DAYS]-day window of
 * [DailySummary] rows, scored against the user's PERSONAL baseline ([PersonalNorms]).
 *
 * TODO: Train/provide `health_anomaly_lstm.tflite` and place it at
 *   app/src/main/assets/health_anomaly_lstm.tflite
 *   Expected contract: input tensor shape [1, ANOMALY_WINDOW_DAYS=7, ANOMALY_FEATURE_COUNT=8]
 *   (float32, per-day feature vectors of PERSONAL z-scores, oldest day first), output tensor
 *   shape [1, 4] float32 in [0,1] = per-metric anomaly scores in the order
 *   [restingHR, hrv, spO2, sleep].
 *
 * If the model asset is missing or fails to load, [detect] gracefully falls back to a pure
 * statistical detector (see [statisticalFallbackScore]) so the feature keeps working —
 * degraded but non-diagnostic and functional — rather than crashing or silently doing nothing.
 */
@Singleton
class AnomalyDetector @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private var interpreter: Interpreter? = null
    private var modelAvailable: Boolean = false

    init {
        setup()
    }

    private fun setup() {
        try {
            val modelBuffer = loadModelFile(Constants.ANOMALY_MODEL_ASSET)
            val options = Interpreter.Options().apply {
                // CPU delegate ONLY. Health data must stay resident in process RAM and never
                // cross into a GPU shared-memory buffer (NON-NEGOTIABLE DESIGN PRINCIPLE).
                setNumThreads(NUM_THREADS)
                setUseNNAPI(false)
            }
            interpreter = Interpreter(modelBuffer, options)
            modelAvailable = true
        } catch (e: IOException) {
            // Model asset not bundled under app/src/main/assets/.
            Log.w(TAG, "Anomaly model asset missing (${Constants.ANOMALY_MODEL_ASSET}); " +
                "falling back to statistical detector", e)
            interpreter = null
            modelAvailable = false
        } catch (e: IllegalArgumentException) {
            // Thrown by the TFLite interpreter for a malformed/incompatible model file.
            Log.e(TAG, "Anomaly model failed to load; falling back to statistical detector", e)
            interpreter = null
            modelAvailable = false
        } catch (e: RuntimeException) {
            Log.e(TAG, "Unexpected error loading anomaly model; falling back to statistical detector", e)
            interpreter = null
            modelAvailable = false
        }
    }

    /** True when the TFLite model loaded successfully and inference will use it. */
    fun isModelAvailable(): Boolean = modelAvailable && interpreter != null

    /**
     * Scores [window] (expected to contain up to [Constants.ANOMALY_WINDOW_DAYS] most-recent
     * days, oldest first) against [norms]. Returns a full [AnomalyReport] regardless of
     * whether the ML model or the statistical fallback path is used.
     */
    fun detect(window: List<DailySummary>, norms: PersonalNorms): AnomalyReport {
        if (window.isEmpty()) {
            return AnomalyReport(0f, 0f, 0f, 0f, 0f, requiresMedicalAttention = false)
        }

        val activeInterpreter = interpreter
        val perMetric: FloatArray = if (activeInterpreter != null && modelAvailable) {
            try {
                runModel(activeInterpreter, window, norms)
            } catch (e: RuntimeException) {
                Log.e(TAG, "TFLite inference failed; falling back to statistical detector", e)
                modelAvailable = false
                statisticalFallback(window, norms)
            }
        } else {
            statisticalFallback(window, norms)
        }

        val restingHRAnomaly = perMetric[0]
        val hrvAnomaly = perMetric[1]
        val spO2Anomaly = perMetric[2]
        val sleepAnomaly = perMetric[3]

        // Overall = weighted blend of the mean (general drift) and the max (a single severely
        // abnormal metric shouldn't be diluted away by three normal ones).
        val meanScore = (restingHRAnomaly + hrvAnomaly + spO2Anomaly + sleepAnomaly) / 4f
        val maxScore = maxOf(restingHRAnomaly, hrvAnomaly, spO2Anomaly, sleepAnomaly)
        val overall = (OVERALL_MAX_WEIGHT * maxScore + (1f - OVERALL_MAX_WEIGHT) * meanScore)
            .coerceIn(0f, 1f)

        return AnomalyReport(
            restingHRAnomaly = restingHRAnomaly,
            hrvAnomaly = hrvAnomaly,
            spO2Anomaly = spO2Anomaly,
            sleepAnomaly = sleepAnomaly,
            overallAnomalyScore = overall,
            requiresMedicalAttention = overall >= Constants.ANOMALY_HIGH_SCORE.toFloat(),
        )
    }

    /** Runs the TFLite LSTM model, building the [ANOMALY_WINDOW_DAYS] x [ANOMALY_FEATURE_COUNT] input. */
    private fun runModel(
        activeInterpreter: Interpreter,
        window: List<DailySummary>,
        norms: PersonalNorms,
    ): FloatArray {
        val days = Constants.ANOMALY_WINDOW_DAYS
        val features = Constants.ANOMALY_FEATURE_COUNT
        val input = Array(1) { Array(days) { FloatArray(features) } }

        // Right-align the available history within the window; pad leading days by repeating
        // the earliest available day so a short history doesn't zero out the input.
        val padded = if (window.size >= days) {
            window.takeLast(days)
        } else {
            List(days - window.size) { window.first() } + window
        }

        padded.forEachIndexed { dayIndex, summary ->
            input[0][dayIndex] = buildFeatureVector(summary, norms, dayIndex, days)
        }

        // Output contract: [1, 4] = [restingHR, hrv, spO2, sleep] anomaly scores in [0,1].
        val output = Array(1) { FloatArray(4) }
        activeInterpreter.run(input, output)
        return floatArrayOf(
            output[0][0].coerceIn(0f, 1f),
            output[0][1].coerceIn(0f, 1f),
            output[0][2].coerceIn(0f, 1f),
            output[0][3].coerceIn(0f, 1f),
        )
    }

    /**
     * Builds the 8 per-day features (PERSONAL z-scores where a norm exists):
     * 0: resting HR z-score
     * 1: HRV z-score
     * 2: SpO2 z-score
     * 3: sleep hours z-score
     * 4: average HR z-score against the resting-HR norm (proxy for daytime elevation)
     * 5: step count, min-max scaled against a generous daily-step ceiling
     * 6: stress score, scaled to 0..1 (already 0..100)
     * 7: normalised position of this day within the window (0..1), giving the model a sense
     *    of recency/order within the 7-day sequence
     */
    private fun buildFeatureVector(
        summary: DailySummary,
        norms: PersonalNorms,
        dayIndex: Int,
        totalDays: Int,
    ): FloatArray {
        val restingHRZ = norms.restingHR.zScore(summary.restingHeartRate.toDouble())
        val hrvZ = norms.hrv.zScore(summary.hrvMs.toDouble())
        val spO2Z = norms.spO2.zScore(summary.avgSpO2.toDouble())
        val sleepZ = norms.sleep.zScore(summary.sleepHours.toDouble())
        val avgHRZ = norms.restingHR.zScore(summary.avgHeartRate.toDouble())
        val stepsScaled = (summary.stepCount / STEP_CEILING).coerceIn(0f, 1f)
        val stressScaled = (summary.stressScore / 100f).coerceIn(0f, 1f)
        val dayPosition = if (totalDays <= 1) 0f else dayIndex.toFloat() / (totalDays - 1).toFloat()

        return floatArrayOf(
            restingHRZ.toFloat(),
            hrvZ.toFloat(),
            spO2Z.toFloat(),
            sleepZ.toFloat(),
            avgHRZ.toFloat(),
            stepsScaled,
            stressScaled,
            dayPosition,
        )
    }

    /**
     * Pure statistical fallback used when the TFLite model asset is missing/unloadable, or if
     * on-device inference throws at runtime. Turns each metric's most-recent |z-score| into a
     * 0..1 anomaly score via a logistic squashing function so a bigger deviation from the
     * user's own baseline produces a smoothly increasing score, without needing any trained
     * model. This is a coarser signal than the LSTM but keeps the feature functional
     * (graceful degradation, NON-NEGOTIABLE DESIGN PRINCIPLE).
     */
    private fun statisticalFallback(window: List<DailySummary>, norms: PersonalNorms): FloatArray =
        statisticalFallbackScore(window, norms)

    private fun statisticalFallbackScore(window: List<DailySummary>, norms: PersonalNorms): FloatArray {
        val latest = window.last()
        val restingHRZ = norms.restingHR.zScore(latest.restingHeartRate.toDouble())
        val hrvZ = norms.hrv.zScore(latest.hrvMs.toDouble())
        val spO2Z = norms.spO2.zScore(latest.avgSpO2.toDouble())
        val sleepZ = norms.sleep.zScore(latest.sleepHours.toDouble())

        return floatArrayOf(
            logisticSquash(restingHRZ),
            logisticSquash(hrvZ),
            logisticSquash(spO2Z),
            logisticSquash(sleepZ),
        )
    }

    /**
     * Logistic squashing of an absolute z-score into 0..1: score = 2 / (1 + e^(-k*|z|)) - 1.
     * At z=0 this is 0; it rises smoothly and approaches 1 for large deviations. [LOGISTIC_K]
     * controls how quickly the score saturates (tuned so |z| ~= 2 lands near the
     * medium-alert threshold and |z| ~= 3-4 lands near the high-alert threshold).
     */
    private fun logisticSquash(z: Double): Float {
        val absZ = abs(z)
        val squashed = 2.0 / (1.0 + exp(-LOGISTIC_K * absZ)) - 1.0
        return max(0.0, squashed).toFloat().coerceIn(0f, 1f)
    }

    /** Memory-maps the model file straight out of the APK's assets — no full-file copy needed. */
    @Throws(IOException::class)
    private fun loadModelFile(assetName: String): MappedByteBuffer {
        val assetFileDescriptor = context.assets.openFd(assetName)
        FileInputStream(assetFileDescriptor.fileDescriptor).use { inputStream ->
            val fileChannel = inputStream.channel
            val startOffset = assetFileDescriptor.startOffset
            val declaredLength = assetFileDescriptor.declaredLength
            return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
        }
    }

    fun close() {
        try {
            interpreter?.close()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Error closing anomaly detector interpreter", e)
        } finally {
            interpreter = null
            modelAvailable = false
        }
    }

    private companion object {
        const val TAG = "AnomalyDetector"
        const val NUM_THREADS = 2
        const val OVERALL_MAX_WEIGHT = 0.6f
        const val STEP_CEILING = 20000f
        const val LOGISTIC_K = 0.9
    }
}
