package com.anandgaur.healthfitnessai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A single pose-corrected workout. Written by Feature 1 (Pose Correction) and
 * mirrored to Health Connect by Feature 4 (WorkoutSaver).
 */
@Entity(tableName = "exercise_session")
data class ExerciseSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseType: String,
    /** Epoch millis. */
    val startTime: Long,
    val endTime: Long,
    val repsCompleted: Int,
    /** 0f..100f average form quality from the biomechanics rules engine. */
    val avgFormScore: Float,
    /** Heart-rate samples captured during the session (bpm). Stored via TypeConverter. */
    val heartRateSamples: List<Int> = emptyList(),
)
