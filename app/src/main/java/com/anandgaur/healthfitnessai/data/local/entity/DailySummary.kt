package com.anandgaur.healthfitnessai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Per-day aggregate of vitals. Populated by Feature 4 (Health Connect reader) and consumed
 * by Feature 3 (anomaly baseline) and the Insight Engine. `date` is the primary key so there
 * is exactly one row per calendar day.
 */
@Entity(tableName = "daily_summary")
data class DailySummary(
    /** ISO-8601 local date, e.g. "2026-07-08". */
    @PrimaryKey val date: String,
    val avgHeartRate: Float,
    val restingHeartRate: Float,
    val hrvMs: Float,
    val avgSpO2: Float,
    val stepCount: Int,
    val sleepHours: Float,
    /** 0f..100f derived stress proxy (from HRV + resting HR). */
    val stressScore: Float,
)
