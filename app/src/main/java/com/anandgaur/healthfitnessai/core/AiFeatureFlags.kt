package com.anandgaur.healthfitnessai.core

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Central AI kill switch (NON-NEGOTIABLE DESIGN PRINCIPLE #7).
 *
 * Every AI feature checks the relevant flag before running. Flipping a flag to `false`
 * disables the corresponding AI capability instantly across the whole app. Flags are
 * persisted in plain [android.content.SharedPreferences] (they hold no health data — only
 * booleans) and exposed as [StateFlow]s so UI can react immediately.
 */
@Singleton
class AiFeatureFlags @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _masterEnabled = MutableStateFlow(get(KEY_MASTER, true))
    private val _poseEnabled = MutableStateFlow(get(KEY_POSE, true))
    private val _foodEnabled = MutableStateFlow(get(KEY_FOOD, true))
    private val _anomalyEnabled = MutableStateFlow(get(KEY_ANOMALY, true))
    private val _insightsEnabled = MutableStateFlow(get(KEY_INSIGHTS, true))
    private val _cloudBackupEnabled = MutableStateFlow(get(KEY_CLOUD_BACKUP, false))

    /** Global master switch. When false, ALL AI features are disabled. */
    val masterEnabled: StateFlow<Boolean> = _masterEnabled.asStateFlow()
    val poseEnabled: StateFlow<Boolean> = _poseEnabled.asStateFlow()
    val foodEnabled: StateFlow<Boolean> = _foodEnabled.asStateFlow()
    val anomalyEnabled: StateFlow<Boolean> = _anomalyEnabled.asStateFlow()
    val insightsEnabled: StateFlow<Boolean> = _insightsEnabled.asStateFlow()

    /**
     * Health data NEVER leaves the device unless the user explicitly opts in here
     * (NON-NEGOTIABLE DESIGN PRINCIPLE #3). Defaults to false.
     */
    val cloudBackupEnabled: StateFlow<Boolean> = _cloudBackupEnabled.asStateFlow()

    fun isPoseEnabled(): Boolean = _masterEnabled.value && _poseEnabled.value
    fun isFoodEnabled(): Boolean = _masterEnabled.value && _foodEnabled.value
    fun isAnomalyEnabled(): Boolean = _masterEnabled.value && _anomalyEnabled.value
    fun isInsightsEnabled(): Boolean = _masterEnabled.value && _insightsEnabled.value
    fun isCloudBackupEnabled(): Boolean = _cloudBackupEnabled.value

    fun setMasterEnabled(enabled: Boolean) = set(KEY_MASTER, enabled, _masterEnabled)
    fun setPoseEnabled(enabled: Boolean) = set(KEY_POSE, enabled, _poseEnabled)
    fun setFoodEnabled(enabled: Boolean) = set(KEY_FOOD, enabled, _foodEnabled)
    fun setAnomalyEnabled(enabled: Boolean) = set(KEY_ANOMALY, enabled, _anomalyEnabled)
    fun setInsightsEnabled(enabled: Boolean) = set(KEY_INSIGHTS, enabled, _insightsEnabled)
    fun setCloudBackupEnabled(enabled: Boolean) = set(KEY_CLOUD_BACKUP, enabled, _cloudBackupEnabled)

    private fun get(key: String, default: Boolean) = prefs.getBoolean(key, default)

    private fun set(key: String, value: Boolean, flow: MutableStateFlow<Boolean>) {
        prefs.edit { putBoolean(key, value) }
        flow.value = value
    }

    private companion object {
        const val PREFS_NAME = "vitalai_feature_flags"
        const val KEY_MASTER = "ai_master_enabled"
        const val KEY_POSE = "ai_pose_enabled"
        const val KEY_FOOD = "ai_food_enabled"
        const val KEY_ANOMALY = "ai_anomaly_enabled"
        const val KEY_INSIGHTS = "ai_insights_enabled"
        const val KEY_CLOUD_BACKUP = "cloud_backup_enabled"
    }
}
