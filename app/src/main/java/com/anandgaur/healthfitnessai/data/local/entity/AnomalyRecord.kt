package com.anandgaur.healthfitnessai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A detected deviation from the user's PERSONAL baseline. Written by Feature 3. */
@Entity(tableName = "anomaly_record")
data class AnomalyRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** ISO-8601 local date. */
    val date: String,
    /** RESTING_HR | HRV | SPO2 | SLEEP | OVERALL */
    val anomalyType: String,
    /** LOW | MEDIUM | HIGH */
    val severity: String,
    /** 0f..1f anomaly score, normalised against personal norms. */
    val score: Float,
    val resolved: Boolean = false,
)
