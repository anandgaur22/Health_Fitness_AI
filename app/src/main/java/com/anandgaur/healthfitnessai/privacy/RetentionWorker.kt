package com.anandgaur.healthfitnessai.privacy

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Daily WorkManager job that deletes any health data older than the 90-day retention window.
 * Runs entirely on-device; touches only the local encrypted store.
 */
@HiltWorker
class RetentionWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: HealthRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = try {
        repository.purgeDataOlderThan(Constants.DATA_RETENTION_DAYS)
        Result.success()
    } catch (t: Throwable) {
        Result.retry()
    }
}
