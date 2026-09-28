package com.anandgaur.healthfitnessai.feature.food

import android.graphics.Bitmap
import com.anandgaur.healthfitnessai.core.Constants
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

// TODO: Firebase AI Logic requires a `google-services.json` file in `app/` (download from the
//  Firebase console) and the `com.google.gms.google-services` Gradle plugin to be enabled
//  (currently commented out in app/build.gradle.kts). Also enable "Firebase AI Logic" (Gemini
//  Developer API or Vertex AI backend) for this project in the Firebase console before this
//  class can successfully reach the network. Until then, `analyse()` will fail gracefully and
//  return a Result.failure, so the feature degrades to on-device-only tagging via
//  [ImmediateTagger].

/**
 * Stage 2 of the two-stage food pipeline: a deep, structured nutrition breakdown produced by
 * Gemini 2.0 Flash via Firebase AI Logic. This is deliberately NOT on the critical path of the
 * camera UI — callers should launch it from a background coroutine scope or a WorkManager worker
 * (see [FoodAnalysisWorker]) so a slow or failed network call never blocks capture.
 */
@Singleton
class FoodAnalyser @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-2.0-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                temperature = Constants.GEMINI_TEMPERATURE
            },
        )
    }

    /**
     * Sends [bitmap] to Gemini with a prompt instructing it to identify the food and return a
     * strict JSON payload matching [FoodAnalysis]. Never throws: any failure (network, parsing,
     * missing Firebase config) is captured as [Result.failure] so callers can degrade gracefully.
     */
    suspend fun analyse(bitmap: Bitmap): Result<FoodAnalysis> = try {
        val response = model.generateContent(
            content {
                image(bitmap)
                text(PROMPT)
            },
        )
        val text = response.text
            ?: return Result.failure(IllegalStateException("Gemini returned no text content"))
        val analysis = json.decodeFromString(FoodAnalysis.serializer(), text)
        Result.success(analysis)
    } catch (t: Throwable) {
        Result.failure(t)
    }

    private companion object {
        const val PROMPT = """
You are a nutrition-estimation assistant analysing a photo of food. Identify every distinct food
item visible, estimate its portion size and macronutrients, and respond with EXACTLY this JSON
shape and nothing else (no markdown, no code fences, no commentary outside the JSON):

{
  "foodItems": [
    {
      "name": "string",
      "portionEstimate": "string, e.g. '1 cup (approx 150g)'",
      "calories": 0,
      "protein": 0.0,
      "carbs": 0.0,
      "fat": 0.0,
      "fibre": 0.0,
      "confidence": 0.0
    }
  ],
  "totalCalories": 0,
  "mealType": "breakfast|lunch|dinner|snack",
  "identificationConfidence": 0.0,
  "notes": "string, any uncertainty about portion size, occlusion, mixed dishes, etc."
}

All confidence values are floats between 0.0 and 1.0. If you are unsure about a food item, still
include it but reflect the uncertainty honestly in its "confidence" and in "notes". Base
"mealType" on typical serving context; if unclear, make your best guess. Respond with ONLY the
JSON object.
"""
    }
}
