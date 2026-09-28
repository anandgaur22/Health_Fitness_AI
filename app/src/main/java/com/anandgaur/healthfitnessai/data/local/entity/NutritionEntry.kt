package com.anandgaur.healthfitnessai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One logged food item. Produced by Feature 2 (Food Recognition). `confidence` is stored
 * alongside every macro so the UI can always show it (never a bare number without confidence).
 */
@Entity(tableName = "nutrition_entry")
data class NutritionEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Epoch millis. */
    val timestamp: Long,
    val foodName: String,
    val portionEstimate: String,
    val calories: Int,
    val proteinG: Float,
    val carbsG: Float,
    val fatG: Float,
    val fibreG: Float,
    /** 0f..1f identification confidence from Gemini / ML Kit. */
    val confidence: Float,
    /** breakfast | lunch | dinner | snack */
    val mealType: String,
)
