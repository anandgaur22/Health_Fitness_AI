package com.anandgaur.healthfitnessai.feature.food

import android.content.Context
import android.graphics.BitmapFactory
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File

/**
 * Background half of the two-stage food pipeline. Decouples the (potentially slow, network-bound)
 * Gemini analysis from the camera capture flow: [FoodViewModel] can enqueue this worker as a
 * durable, retry-capable fallback/companion to its own in-memory [FoodAnalyser] call, so a deep
 * analysis still completes and gets saved even if the app is backgrounded or killed mid-request.
 *
 * Constrained to unmetered (Wi-Fi) networks only, since Gemini image+text requests are not
 * something we want silently burning the user's mobile data in the background.
 */
@HiltWorker
class FoodAnalysisWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val foodAnalyser: FoodAnalyser,
    private val repository: HealthRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val imagePath = inputData.getString(KEY_IMAGE_PATH) ?: return Result.failure()
        val mealType = inputData.getString(KEY_MEAL_TYPE) ?: DEFAULT_MEAL_TYPE

        val file = File(imagePath)
        if (!file.exists()) return Result.failure()

        val bitmap = try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (t: Throwable) {
            null
        } ?: return Result.failure()

        val analysisResult = foodAnalyser.analyse(bitmap)
        val analysis = analysisResult.getOrElse { return Result.retry() }

        try {
            val timestamp = System.currentTimeMillis()
            val resolvedMealType = analysis.mealType.ifBlank { mealType }
            analysis.foodItems.forEach { item ->
                repository.saveNutritionEntry(item.toNutritionEntry(timestamp, resolvedMealType))
            }
        } catch (t: Throwable) {
            return Result.retry()
        } finally {
            // Best-effort cleanup of the cached capture; not fatal if it fails.
            file.delete()
        }

        return Result.success()
    }

    companion object {
        private const val KEY_IMAGE_PATH = "image_path"
        private const val KEY_MEAL_TYPE = "meal_type"
        private const val DEFAULT_MEAL_TYPE = "snack"

        /**
         * Enqueues a one-time, uniquely-named background analysis job for the photo cached at
         * [imagePath]. Safe to call repeatedly; a new capture replaces any pending job with the
         * same unique work name so only the latest photo is analysed in the background.
         */
        fun enqueue(context: Context, imagePath: String, mealType: String) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build()

            val inputData: Data = workDataOf(
                KEY_IMAGE_PATH to imagePath,
                KEY_MEAL_TYPE to mealType,
            )

            val request = OneTimeWorkRequestBuilder<FoodAnalysisWorker>()
                .setConstraints(constraints)
                .setInputData(inputData)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                Constants.WORK_FOOD_ANALYSIS,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
