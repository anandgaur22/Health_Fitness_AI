package com.anandgaur.healthfitnessai.feature.wearables

import android.content.Context
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Central gateway to Health Connect for the wearables feature (Feature 4).
 *
 * Guards every access point against Health Connect being unavailable on the device (not
 * installed / unsupported OS version) so the rest of the app can degrade gracefully
 * (NON-NEGOTIABLE DESIGN PRINCIPLE #8) instead of crashing.
 */
@Singleton
class HealthConnectManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** Null when Health Connect is not installed/supported on this device. */
    val client: HealthConnectClient? by lazy {
        if (isAvailable()) HealthConnectClient.getOrCreate(context) else null
    }

    /**
     * True when the Health Connect SDK is available on this device, i.e. either already
     * installed or installable via the Play Store on a supported OS version.
     */
    fun isAvailable(): Boolean {
        val status = HealthConnectClient.getSdkStatus(context)
        return status == HealthConnectClient.SDK_AVAILABLE
    }

    /**
     * The minimal set of permissions this feature needs: read access to the vitals we
     * summarise on the dashboard, plus write access to persist workouts we record ourselves.
     *
     * // TODO: Health Connect 1.3+ (2024-2025 data types) — once the app targets a newer
     * // Health Connect release, add read permissions for:
     * //   - BloodGlucoseRecord (continuous glucose monitor / CGM integration)
     * //   - SkinTemperatureRecord
     * //   - Electrodermal activity (no stable Health Connect record type yet as of this
     * //     client version; watch for it alongside stress/skin-response wearable APIs).
     */
    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
    )

    /** True only when every permission in [permissions] has been granted by the user. */
    suspend fun checkPermissions(): Boolean {
        val healthConnectClient = client ?: return false
        val granted = healthConnectClient.permissionController.getGrantedPermissions()
        return granted.containsAll(permissions)
    }

    /** Activity result contract used to launch the Health Connect permission request UI. */
    fun permissionRequestContract(): ActivityResultContract<Set<String>, Set<String>> =
        PermissionController.createRequestPermissionResultContract()
}
