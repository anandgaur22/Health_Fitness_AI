package com.anandgaur.healthfitnessai.domain.repository

import com.anandgaur.healthfitnessai.data.local.entity.AnomalyRecord
import com.anandgaur.healthfitnessai.data.local.entity.DailySummary
import com.anandgaur.healthfitnessai.data.local.entity.ExerciseSession
import com.anandgaur.healthfitnessai.data.local.entity.HealthInsight
import com.anandgaur.healthfitnessai.data.local.entity.NutritionEntry
import kotlinx.coroutines.flow.Flow

/**
 * Single point of access to the shared encrypted health store. Every feature reads and writes
 * through this interface, which is what lets pose insights inform anomaly detection, food data
 * combine with wearable calorie data, and the insight engine synthesise across all streams.
 */
interface HealthRepository {

    // --- Feature 1: Exercise sessions (pose correction) ---
    suspend fun saveExerciseSession(session: ExerciseSession): Long
    fun observeExerciseSessions(): Flow<List<ExerciseSession>>
    fun observeLatestExerciseSession(): Flow<ExerciseSession?>
    suspend fun exerciseSessionsSince(sinceMillis: Long): List<ExerciseSession>

    // --- Feature 2: Nutrition (food recognition) ---
    suspend fun saveNutritionEntry(entry: NutritionEntry): Long
    fun observeNutritionEntries(): Flow<List<NutritionEntry>>
    fun observeCaloriesBetween(startMillis: Long, endMillis: Long): Flow<Int>
    fun observeNutritionBetween(startMillis: Long, endMillis: Long): Flow<List<NutritionEntry>>
    suspend fun nutritionSince(sinceMillis: Long): List<NutritionEntry>

    // --- Feature 4: Daily vitals summaries (wearables) ---
    suspend fun upsertDailySummary(summary: DailySummary)
    fun observeDailySummaries(): Flow<List<DailySummary>>
    fun observeLatestDailySummary(): Flow<DailySummary?>
    suspend fun dailySummaryForDate(isoDate: String): DailySummary?
    suspend fun latestDailySummaries(limit: Int): List<DailySummary>
    suspend fun dailySummaryCount(): Int

    // --- Feature 3: Anomalies ---
    suspend fun saveAnomaly(record: AnomalyRecord): Long
    fun observeUnresolvedAnomalies(): Flow<List<AnomalyRecord>>
    fun observeRecentAnomalies(limit: Int): Flow<List<AnomalyRecord>>
    suspend fun resolveAnomaly(id: Long)

    // --- Insight engine ---
    suspend fun saveInsights(insights: List<HealthInsight>)
    fun observeInsights(): Flow<List<HealthInsight>>
    fun observeLatestInsightBatch(): Flow<List<HealthInsight>>

    // --- Retention (privacy) ---
    suspend fun purgeDataOlderThan(retentionDays: Long)
}
