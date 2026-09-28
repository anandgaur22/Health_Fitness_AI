package com.anandgaur.healthfitnessai.feature.food

import android.graphics.Bitmap
import com.anandgaur.healthfitnessai.core.Constants
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A single on-device food label with its ML Kit confidence.
 */
data class FoodTag(
    val label: String,
    val confidence: Float,
)

/**
 * Stage 1 of the two-stage food pipeline: an instant, fully on-device classification that runs
 * the moment a photo is captured so the user gets immediate "food detected" feedback while the
 * slower, richer Gemini analysis (stage 2, [FoodAnalyser]) runs in the background.
 *
 * ML Kit's default image-labeling model returns general-purpose labels (it is not a food-specific
 * model), so we don't treat its output as nutrition data — we just surface the top labels above
 * [Constants.MLKIT_CONFIDENCE_THRESHOLD] as a quick "this looks like food" signal. This never
 * blocks the camera: it runs in milliseconds, fully offline.
 */
@Singleton
class ImmediateTagger @Inject constructor() {

    private val labeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder()
            .setConfidenceThreshold(Constants.MLKIT_CONFIDENCE_THRESHOLD)
            .build(),
    )

    /**
     * Runs the on-device labeler over [bitmap] and returns the labels above threshold, sorted by
     * confidence descending. Safe to call on the main/UI-adjacent coroutine dispatcher — ML Kit
     * runs its own worker thread internally and this suspends via [await] without blocking.
     */
    suspend fun tag(bitmap: Bitmap): List<FoodTag> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val labels = labeler.process(image).await()
        return labels
            .map { FoodTag(label = it.text, confidence = it.confidence) }
            .sortedByDescending { it.confidence }
    }
}
