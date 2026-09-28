package com.anandgaur.healthfitnessai.feature.settings

import androidx.lifecycle.ViewModel
import com.anandgaur.healthfitnessai.core.AiFeatureFlags
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Exposes the AI kill switches and the explicit cloud-backup opt-in. Flipping any switch here
 * takes effect instantly across the app (NON-NEGOTIABLE DESIGN PRINCIPLE #7).
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val flags: AiFeatureFlags,
) : ViewModel() {

    val masterEnabled: StateFlow<Boolean> = flags.masterEnabled
    val poseEnabled: StateFlow<Boolean> = flags.poseEnabled
    val foodEnabled: StateFlow<Boolean> = flags.foodEnabled
    val anomalyEnabled: StateFlow<Boolean> = flags.anomalyEnabled
    val insightsEnabled: StateFlow<Boolean> = flags.insightsEnabled
    val cloudBackupEnabled: StateFlow<Boolean> = flags.cloudBackupEnabled

    fun setMaster(enabled: Boolean) = flags.setMasterEnabled(enabled)
    fun setPose(enabled: Boolean) = flags.setPoseEnabled(enabled)
    fun setFood(enabled: Boolean) = flags.setFoodEnabled(enabled)
    fun setAnomaly(enabled: Boolean) = flags.setAnomalyEnabled(enabled)
    fun setInsights(enabled: Boolean) = flags.setInsightsEnabled(enabled)
    fun setCloudBackup(enabled: Boolean) = flags.setCloudBackupEnabled(enabled)
}
