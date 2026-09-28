package com.anandgaur.healthfitnessai.feature.insights

import com.anandgaur.healthfitnessai.core.AiFeatureFlags
import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.data.local.entity.DailySummary
import com.anandgaur.healthfitnessai.data.local.entity.ExerciseSession
import com.anandgaur.healthfitnessai.data.local.entity.HealthInsight
import com.anandgaur.healthfitnessai.data.local.entity.NutritionEntry
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json

// TODO: Firebase AI Logic setup required before this engine will work at runtime.
//  1. Create/attach a Firebase project and download google-services.json into app/.
//  2. Uncomment the `alias(libs.plugins.google.services)` line in app/build.gradle.kts.
//  3. Enable the Gemini API (Firebase AI Logic) for the project in the Firebase console.
//  See project README "Firebase setup" section.

/**
 * Synthesizes cross-domain health insights (exercise, nutrition, sleep & vitals) using
 * Gemini via Firebase AI Logic. All raw health data stays on-device; only a compact,
 * de-identified textual summary is sent to the model — never raw entity payloads.
 */
@Singleton
class HealthInsightEngine @Inject constructor(
    private val repository: HealthRepository,
    private val flags: AiFeatureFlags,
) {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Generates and persists a fresh batch of insights based on the last [daysBack] days
     * of locally recorded health data. Returns an empty list (not a failure) when the
     * feature is disabled or there isn't enough data yet to say anything meaningful.
     */
    suspend fun generate(daysBack: Int = 30): Result<List<HealthInsight>> {
        if (!flags.isInsightsEnabled()) return Result.success(emptyList())

        return try {
            val sinceMillis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(daysBack.toLong())

            val exerciseSessions = repository.exerciseSessionsSince(sinceMillis)
            val nutritionEntries = repository.nutritionSince(sinceMillis)
            val dailySummaries = repository.latestDailySummaries(daysBack)

            if (exerciseSessions.isEmpty() && nutritionEntries.isEmpty() && dailySummaries.isEmpty()) {
                return Result.success(emptyList())
            }

            val prompt = buildPrompt(exerciseSessions, nutritionEntries, dailySummaries)

            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = "gemini-2.0-flash",
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    temperature = Constants.GEMINI_TEMPERATURE
                },
            )

            val response = model.generateContent(content { text(prompt) })
            val rawJson = response.text?.trim().orEmpty()
            if (rawJson.isEmpty()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response"))
            }

            val dtos = json.decodeFromString<List<InsightDto>>(rawJson)
            val now = System.currentTimeMillis()
            val insights = dtos.map { it.toEntity(generatedDate = now) }

            if (insights.isNotEmpty()) {
                repository.saveInsights(insights)
            }

            Result.success(insights)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun buildPrompt(
        exerciseSessions: List<ExerciseSession>,
        nutritionEntries: List<NutritionEntry>,
        dailySummaries: List<DailySummary>,
    ): String {
        val dataSummary = buildString {
            appendLine("EXERCISE SESSIONS (most recent first):")
            if (exerciseSessions.isEmpty()) {
                appendLine("- none recorded")
            } else {
                exerciseSessions.sortedByDescending { it.startTime }.forEach { session ->
                    val durationMin = TimeUnit.MILLISECONDS.toMinutes(session.endTime - session.startTime)
                    appendLine(
                        "- ${isoDate(session.startTime)} ${timeOfDay(session.startTime)}: " +
                            "${session.exerciseType}, ${durationMin}min, " +
                            "${session.repsCompleted} reps, avgFormScore=${"%.1f".format(session.avgFormScore)}",
                    )
                }
            }

            appendLine()
            appendLine("NUTRITION (daily calories & macros, most recent first):")
            if (nutritionEntries.isEmpty()) {
                appendLine("- none recorded")
            } else {
                nutritionEntries
                    .groupBy { isoDate(it.timestamp) }
                    .toSortedMap(compareByDescending { it })
                    .forEach { (date, entries) ->
                        val totalCalories = entries.sumOf { it.calories }
                        val totalProtein = entries.sumOf { it.proteinG.toDouble() }
                        val totalCarbs = entries.sumOf { it.carbsG.toDouble() }
                        val totalFat = entries.sumOf { it.fatG.toDouble() }
                        val totalFibre = entries.sumOf { it.fibreG.toDouble() }
                        appendLine(
                            "- $date: ${totalCalories}kcal, protein=${"%.0f".format(totalProtein)}g, " +
                                "carbs=${"%.0f".format(totalCarbs)}g, fat=${"%.0f".format(totalFat)}g, " +
                                "fibre=${"%.0f".format(totalFibre)}g, meals=${entries.size}",
                        )
                    }
            }

            appendLine()
            appendLine("SLEEP & VITALS (daily summaries, most recent first):")
            if (dailySummaries.isEmpty()) {
                appendLine("- none recorded")
            } else {
                dailySummaries.sortedByDescending { it.date }.forEach { summary ->
                    appendLine(
                        "- ${summary.date}: sleep=${"%.1f".format(summary.sleepHours)}h, " +
                            "avgHR=${"%.0f".format(summary.avgHeartRate)}bpm, " +
                            "restingHR=${"%.0f".format(summary.restingHeartRate)}bpm, " +
                            "hrv=${"%.0f".format(summary.hrvMs)}ms, " +
                            "spo2=${"%.0f".format(summary.avgSpO2)}%, " +
                            "steps=${summary.stepCount}, stressScore=${"%.1f".format(summary.stressScore)}",
                    )
                }
            }
        }

        return """
            You are a supportive, encouraging health coach helping a user understand patterns in
            their own personal health data. You are NOT a doctor and must NEVER diagnose a medical
            condition, name a disease, or suggest a diagnosis. Stay strictly within the role of an
            encouraging, honest coach offering practical, actionable lifestyle suggestions.

            Below is this user's own recent data across four domains: exercise sessions, nutrition,
            and sleep/vitals (from daily summaries). Look for MEANINGFUL cross-domain correlations
            between these streams (for example, how sleep affects workout quality, how late workouts
            affect sleep, how nutrition timing or macros relate to energy/HRV/stress, etc.).

            Identify 3 to 5 of the most meaningful correlations you can find in this data. For each
            one, be encouraging but honest — celebrate what's working, and be direct but kind about
            what isn't. Every suggestion must be practical and actionable (something the user can
            actually change this week), never vague.

            Style example (for tone and specificity only, do not copy the numbers):
            "Your sleep quality drops on days you exercise after 8 PM. On mornings after 7+ hours
            sleep, your workout form scores are 23% higher."

            USER DATA:
            $dataSummary

            Respond with ONLY a JSON array (no markdown, no prose) of 3 to 5 objects, each with
            exactly these fields:
            - "title": short headline for the insight (string)
            - "observation": the honest, specific cross-domain observation (string)
            - "suggestion": one practical, actionable next step (string)
            - "priority": one of "LOW", "MEDIUM", "HIGH" reflecting how impactful acting on this
              would be for the user's wellbeing

            Example shape: [{"title": "...", "observation": "...", "suggestion": "...", "priority": "MEDIUM"}]
        """.trimIndent()
    }

    private fun isoDate(millis: Long): String = dateFormatter.format(Date(millis))

    private fun timeOfDay(millis: Long): String {
        val hour = timeFormatter.format(Date(millis)).toInt()
        return when (hour) {
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..20 -> "evening"
            else -> "night"
        }
    }

    private companion object {
        val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        val timeFormatter = SimpleDateFormat("HH", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
    }
}
