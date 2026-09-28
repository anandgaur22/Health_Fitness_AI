package com.anandgaur.healthfitnessai.privacy

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.anandgaur.healthfitnessai.core.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the data-retention policy: schedules a once-per-day [RetentionWorker] that purges
 * anything older than [Constants.DATA_RETENTION_DAYS]. Enforces data minimisation without any
 * network access.
 */
@Singleton
class AIDataRetentionManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun scheduleDailyPurge() {
        val request = PeriodicWorkRequestBuilder<RetentionWorker>(1, TimeUnit.DAYS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            Constants.WORK_RETENTION,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(Constants.WORK_RETENTION)
    }
}
