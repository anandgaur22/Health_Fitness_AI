package com.anandgaur.healthfitnessai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A cross-domain insight synthesised weekly by the HealthInsightEngine (Gemini). Ties together
 * exercise, nutrition, sleep and vitals. Never diagnostic — observation + actionable suggestion.
 */
@Entity(tableName = "health_insight")
data class HealthInsight(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Epoch millis the insight batch was generated. */
    val generatedDate: Long,
    val title: String,
    val observation: String,
    val suggestion: String,
    /** LOW | MEDIUM | HIGH */
    val priority: String,
)
