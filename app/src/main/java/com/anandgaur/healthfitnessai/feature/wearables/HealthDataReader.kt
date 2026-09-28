package com.anandgaur.healthfitnessai.feature.wearables

import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.anandgaur.healthfitnessai.data.local.entity.DailySummary
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Reads vitals out of Health Connect (from ANY connected source — phone sensors, watches,
 * rings, etc. — Health Connect merges them) and turns them into the shared [DailySummary]
 * shape used by the rest of the app.
 *
 * Every method degrades gracefully to an empty/zero result when Health Connect is
 * unavailable, permissions are missing, or no data exists for the requested window
 * (NON-NEGOTIABLE DESIGN PRINCIPLE #8).
 */
@Singleton
class HealthDataReader @Inject constructor(
    private val manager: HealthConnectManager,
    private val repository: HealthRepository,
) {

    private val zoneId: ZoneId = ZoneId.systemDefault()
    private val isoFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    private fun startOfTodayInstant(): Instant =
        LocalDate.now(zoneId).atStartOfDay(zoneId).toInstant()

    private fun nowInstant(): Instant = Instant.now()

    private suspend fun canRead(): Boolean = manager.isAvailable() && manager.checkPermissions()

    /** Raw heart-rate samples (bpm) recorded today, flattened across all HeartRateRecord entries. */
    suspend fun readTodayHeartRate(): List<Long> {
        val client = manager.client ?: return emptyList()
        if (!canRead()) return emptyList()

        return try {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startOfTodayInstant(), nowInstant()),
                ),
            )
            response.records.flatMap { record -> record.samples.map { it.beatsPerMinute } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Average nightly sleep duration (hours) over the last [days] days. */
    suspend fun readSleepHistory(days: Int): Float {
        val client = manager.client ?: return 0f
        if (!canRead()) return 0f

        return try {
            val end = nowInstant()
            val start = end.minusSeconds(days.toLong() * 24 * 60 * 60)
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = SleepSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                ),
            )
            if (response.records.isEmpty()) return 0f

            val totalSeconds = response.records.sumOf { record ->
                java.time.Duration.between(record.startTime, record.endTime).seconds
            }
            val totalHours = totalSeconds / 3600.0
            (totalHours / days.coerceAtLeast(1)).toFloat()
        } catch (_: Exception) {
            0f
        }
    }

    /** Resting heart rate estimated as the 5th percentile of today's heart-rate samples. */
    suspend fun computeRestingHeartRate(): Float {
        val samples = readTodayHeartRate()
        if (samples.isEmpty()) return 0f

        val sorted = samples.sorted()
        val index = (0.05 * (sorted.size - 1)).roundToInt().coerceIn(0, sorted.size - 1)
        return sorted[index].toFloat()
    }

    /** Total steps recorded today, aggregated across all sources. */
    suspend fun readSteps(): Int {
        val client = manager.client ?: return 0
        if (!canRead()) return 0

        return try {
            val result: AggregationResult = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startOfTodayInstant(), nowInstant()),
                ),
            )
            result[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0
        } catch (_: Exception) {
            0
        }
    }

    /** Average blood oxygen saturation (%) recorded today. */
    suspend fun readSpo2(): Float {
        val client = manager.client ?: return 0f
        if (!canRead()) return 0f

        return try {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = OxygenSaturationRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startOfTodayInstant(), nowInstant()),
                ),
            )
            if (response.records.isEmpty()) return 0f
            val avg = response.records.map { it.percentage.value }.average()
            avg.toFloat()
        } catch (_: Exception) {
            0f
        }
    }

    /** Average heart-rate variability (RMSSD, ms) recorded today. */
    suspend fun readHrv(): Float {
        val client = manager.client ?: return 0f
        if (!canRead()) return 0f

        return try {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateVariabilityRmssdRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startOfTodayInstant(), nowInstant()),
                ),
            )
            if (response.records.isEmpty()) return 0f
            val avg = response.records.map { it.heartRateVariabilityMillis }.average()
            avg.toFloat()
        } catch (_: Exception) {
            0f
        }
    }

    /**
     * Pulls today's vitals from Health Connect, derives a stress score, and persists a
     * [DailySummary] via the shared repository. Safe to call when Health Connect is
     * unavailable or unauthorised — it will simply no-op.
     */
    suspend fun syncTodaySummary() {
        if (!canRead()) return

        val heartRateSamples = readTodayHeartRate()
        val avgHeartRate = if (heartRateSamples.isNotEmpty()) {
            heartRateSamples.average().toFloat()
        } else {
            0f
        }
        val restingHeartRate = computeRestingHeartRate()
        val hrv = readHrv()
        val spo2 = readSpo2()
        val steps = readSteps()
        val sleepHours = readSleepHistory(days = 1)
        val stressScore = deriveStressScore(hrv = hrv, restingHeartRate = restingHeartRate)

        val today = LocalDate.now(zoneId).format(isoFormatter)
        val summary = DailySummary(
            date = today,
            avgHeartRate = avgHeartRate,
            restingHeartRate = restingHeartRate,
            hrvMs = hrv,
            avgSpO2 = spo2,
            stepCount = steps,
            sleepHours = sleepHours,
            stressScore = stressScore,
        )
        repository.upsertDailySummary(summary)
    }

    /**
     * Simple, explainable heuristic: stress rises as HRV drops and as resting heart rate
     * climbs above a normal baseline. Clamped to 0..100 so it always renders sensibly.
     *
     * This is a coarse on-device estimate, not a clinical stress measurement.
     */
    private fun deriveStressScore(hrv: Float, restingHeartRate: Float): Float {
        if (hrv <= 0f && restingHeartRate <= 0f) return 0f

        // Lower HRV (below ~50ms) suggests higher stress; scale contribution 0..60.
        val hrvComponent = if (hrv > 0f) {
            ((50f - hrv).coerceIn(0f, 50f) / 50f) * 60f
        } else {
            0f
        }

        // Elevated resting HR (above ~60bpm) suggests higher stress; scale contribution 0..40.
        val hrComponent = if (restingHeartRate > 0f) {
            ((restingHeartRate - 60f).coerceIn(0f, 40f) / 40f) * 40f
        } else {
            0f
        }

        return (hrvComponent + hrComponent).coerceIn(0f, 100f)
    }
}
