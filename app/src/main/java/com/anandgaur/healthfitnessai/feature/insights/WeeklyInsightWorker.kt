package com.anandgaur.healthfitnessai.feature.insights

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Weekly background job that regenerates cross-domain health insights via
 * [HealthInsightEngine] and persists them for the Insights screen to observe.
 */
@HiltWorker
class WeeklyInsightWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val engine: HealthInsightEngine,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val result = engine.generate()
        return if (result.isSuccess) {
            Result.success()
        } else {
            Result.retry()
        }
    }
}
