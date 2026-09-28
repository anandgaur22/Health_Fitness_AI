package com.anandgaur.healthfitnessai.feature.food

import com.anandgaur.healthfitnessai.data.local.entity.NutritionEntry
import kotlinx.serialization.Serializable

/**
 * A single identified food item as returned by the Gemini deep-analysis stage.
 */
@Serializable
data class FoodItem(
    val name: String,
    val portionEstimate: String,
    val calories: Int,
    val protein: Float,
    val carbs: Float,
    val fat: Float,
    val fibre: Float,
    val confidence: Float,
)

/**
 * The full structured response from the Gemini food-analysis prompt. `identificationConfidence`
 * is the model's overall confidence in having correctly identified what's on the plate (distinct
 * from each item's own [FoodItem.confidence]); `notes` carries any uncertainty or caveats the
 * model wants to surface to the user (e.g. "portion size estimated from a single angle").
 */
@Serializable
data class FoodAnalysis(
    val foodItems: List<FoodItem>,
    val totalCalories: Int,
    val mealType: String,
    val identificationConfidence: Float,
    val notes: String,
)

/**
 * Maps a single identified [FoodItem] onto the shared [NutritionEntry] persistence model so it
 * can be written to the encrypted health store via `HealthRepository.saveNutritionEntry`.
 */
fun FoodItem.toNutritionEntry(timestamp: Long, mealType: String): NutritionEntry = NutritionEntry(
    timestamp = timestamp,
    foodName = name,
    portionEstimate = portionEstimate,
    calories = calories,
    proteinG = protein,
    carbsG = carbs,
    fatG = fat,
    fibreG = fibre,
    confidence = confidence,
    mealType = mealType,
)
