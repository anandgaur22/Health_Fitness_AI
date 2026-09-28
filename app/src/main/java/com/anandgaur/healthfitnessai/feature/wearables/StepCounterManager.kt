package com.anandgaur.healthfitnessai.feature.wearables

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Counts today's steps directly from the phone's hardware [Sensor.TYPE_STEP_COUNTER], so walking is
 * tracked even without a wearable or Health Connect source.
 *
 * The hardware sensor reports **cumulative steps since the last device boot**. We convert that to a
 * per-day count by storing a daily baseline: today's steps = current cumulative − baseline captured
 * at the start of the day. The baseline resets when the date rolls over or when the device reboots
 * (detected as the cumulative value dropping below the stored baseline).
 */
@Singleton
class StepCounterManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val stepSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _stepsToday = MutableStateFlow(prefs.getInt(KEY_TODAY, 0))
    val stepsToday: StateFlow<Int> = _stepsToday.asStateFlow()

    /** True when this device actually has a step-counter sensor. */
    fun isAvailable(): Boolean = stepSensor != null

    /** Begin listening. Safe to call repeatedly. */
    fun start() {
        val sensor = stepSensor ?: return
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    /** Stop listening (e.g. when the dashboard leaves the screen). */
    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val total = event.values.firstOrNull()?.toLong() ?: return
        val today = LocalDate.now().toString()
        val savedDate = prefs.getString(KEY_DATE, null)
        var baseline = prefs.getLong(KEY_BASELINE, -1L)

        // New day, first ever reading, or device rebooted (counter reset) → re-anchor the baseline.
        if (savedDate != today || baseline < 0L || total < baseline) {
            baseline = total
            prefs.edit {
                putString(KEY_DATE, today)
                putLong(KEY_BASELINE, baseline)
            }
        }

        val steps = (total - baseline).coerceAtLeast(0L).toInt()
        prefs.edit { putInt(KEY_TODAY, steps) }
        _stepsToday.value = steps
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) { /* no-op */ }

    private companion object {
        const val PREFS = "vitalai_step_counter"
        const val KEY_DATE = "step_date"
        const val KEY_BASELINE = "step_baseline"
        const val KEY_TODAY = "step_today"
    }
}
