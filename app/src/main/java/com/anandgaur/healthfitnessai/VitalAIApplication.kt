package com.anandgaur.healthfitnessai

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.anandgaur.healthfitnessai.privacy.AIDataRetentionManager
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application entry point. Wires Hilt, the WorkManager Hilt worker factory, and schedules the
 * recurring privacy/insight background jobs on first launch.
 */
@HiltAndroidApp
class VitalAIApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var retentionManager: AIDataRetentionManager

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()

        // Firebase App Check — required because AI Logic (Gemini) enforces App Check.
        // Debug builds use the debug provider (register the token printed in Logcat under
        // "DebugAppCheckProvider" at Firebase Console > App Check > Manage debug tokens).
        // Release builds use Play Integrity (register the app's SHA-256 + enable Play Integrity).
        val appCheck = FirebaseAppCheck.getInstance()
        if (BuildConfig.DEBUG) {
            appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
        } else {
            appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        }

        // Privacy: schedule the daily 90-day retention purge (NON-NEGOTIABLE #3 / data minimisation).
        retentionManager.scheduleDailyPurge()
        // NOTE: the weekly HealthInsightEngine job is scheduled from InsightScheduler (see below,
        // wired in onCreate after the insight module is present).
        com.anandgaur.healthfitnessai.feature.insights.InsightScheduler.scheduleWeekly(this)
    }
}
