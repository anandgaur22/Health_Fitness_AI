package com.anandgaur.healthfitnessai.feature.insights

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.anandgaur.healthfitnessai.core.Constants
import java.util.concurrent.TimeUnit

/**
 * Entry point for scheduling the weekly cross-domain [WeeklyInsightWorker] background job.
 *
 * This is a plain object (rather than a Hilt-injected singleton) because it is invoked
 * directly from [com.anandgaur.healthfitnessai.VitalAIApplication.onCreate] before any
 * Hilt component graph involvement is required — WorkManager's own Hilt-aware
 * [androidx.hilt.work.HiltWorkerFactory] takes care of injecting [WeeklyInsightWorker]'s
 * dependencies when the job actually runs.
 */
object InsightScheduler {

    /**
     * Enqueues the recurring weekly insight-generation job if it isn't already scheduled.
     * Safe to call on every app start (e.g. from [android.app.Application.onCreate]).
     */
    fun scheduleWeekly(context: Context) {
        val request = PeriodicWorkRequestBuilder<WeeklyInsightWorker>(7, TimeUnit.DAYS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            Constants.WORK_WEEKLY_INSIGHTS,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    /**
     * Optional helper to trigger an immediate, one-off insight generation run —
     * e.g. from a "Generate insights" button — without disturbing the weekly schedule.
     */
    fun runNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<WeeklyInsightWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "${Constants.WORK_WEEKLY_INSIGHTS}_manual",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
