package com.anandgaur.healthfitnessai.feature.wearables

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.Metadata
import com.anandgaur.healthfitnessai.data.local.entity.ExerciseSession
import java.time.Instant
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes locally-recorded workouts (from the pose-correction feature) back into Health
 * Connect, so they show up alongside data from watches/rings and other fitness apps.
 */
@Singleton
class WorkoutSaver @Inject constructor(
    private val manager: HealthConnectManager,
) {

    /**
     * Persists [session] as an [ExerciseSessionRecord] (plus a [HeartRateRecord] when samples
     * were captured). No-ops gracefully if Health Connect is unavailable or permissions have
     * not been granted (NON-NEGOTIABLE DESIGN PRINCIPLE #8) — the session remains safely
     * stored in the app's own encrypted database regardless.
     */
    suspend fun save(session: ExerciseSession) {
        val client = manager.client ?: return
        if (!manager.isAvailable() || !manager.checkPermissions()) return

        val startInstant = Instant.ofEpochMilli(session.startTime)
        val endInstant = Instant.ofEpochMilli(session.endTime)
        val zoneOffset = ZoneOffset.systemDefault().rules.getOffset(startInstant)

        val exerciseType = mapExerciseType(session.exerciseType)
        val title = "${session.exerciseType} — ${session.repsCompleted} reps"
        val notes = "Form score: ${session.avgFormScore.toInt()}/100 " +
            "(${session.repsCompleted} reps completed). Logged by VitalAI."

        try {
            val exerciseRecord = ExerciseSessionRecord(
                startTime = startInstant,
                startZoneOffset = zoneOffset,
                endTime = endInstant,
                endZoneOffset = zoneOffset,
                exerciseType = exerciseType,
                title = title,
                notes = notes,
                metadata = Metadata.manualEntry(),
            )

            val records = mutableListOf<Record>(exerciseRecord)

            if (session.heartRateSamples.isNotEmpty()) {
                val sampleSpanMillis = (session.endTime - session.startTime)
                    .coerceAtLeast(session.heartRateSamples.size.toLong())
                val stepMillis = sampleSpanMillis / session.heartRateSamples.size.coerceAtLeast(1)

                val heartRateSamples = session.heartRateSamples.mapIndexed { index, bpm ->
                    HeartRateRecord.Sample(
                        time = startInstant.plusMillis(stepMillis * index),
                        beatsPerMinute = bpm.toLong(),
                    )
                }

                val heartRateRecord = HeartRateRecord(
                    startTime = startInstant,
                    startZoneOffset = zoneOffset,
                    endTime = endInstant,
                    endZoneOffset = zoneOffset,
                    samples = heartRateSamples,
                    metadata = Metadata.manualEntry(),
                )
                records.add(heartRateRecord)
            }

            client.insertRecords(records)
        } catch (_: Exception) {
            // Best-effort sync to Health Connect; the session is already safely stored
            // locally, so failures here are non-fatal.
        }
    }

    /**
     * Maps our free-text exercise type strings onto Health Connect's fixed exercise type set.
     * Health Connect has no dedicated SQUAT/PLANK/LUNGE types, so bodyweight/strength moves
     * from the pose-correction feature are logged under EXERCISE_TYPE_STRENGTH_TRAINING, with
     * the specific move name preserved in the record [title]/[notes].
     */
    private fun mapExerciseType(exerciseType: String): Int = when (exerciseType.trim().lowercase()) {
        "squat", "squats", "push-up", "pushup", "push ups", "push-ups",
        "lunge", "lunges", "plank", "strength_training", "strength training", "weight training",
        -> ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
        "yoga" -> ExerciseSessionRecord.EXERCISE_TYPE_YOGA
        "running", "run" -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
        "walking", "walk" -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
        "cycling", "bike" -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
        else -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
    }
}
