package com.anandgaur.healthfitnessai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.anandgaur.healthfitnessai.data.local.entity.AnomalyRecord
import com.anandgaur.healthfitnessai.data.local.entity.DailySummary
import com.anandgaur.healthfitnessai.data.local.entity.ExerciseSession
import com.anandgaur.healthfitnessai.data.local.entity.HealthInsight
import com.anandgaur.healthfitnessai.data.local.entity.NutritionEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: ExerciseSession): Long

    @Query("SELECT * FROM exercise_session ORDER BY startTime DESC")
    fun observeAll(): Flow<List<ExerciseSession>>

    @Query("SELECT * FROM exercise_session ORDER BY startTime DESC LIMIT 1")
    fun observeLatest(): Flow<ExerciseSession?>

    @Query("SELECT * FROM exercise_session WHERE startTime >= :sinceMillis ORDER BY startTime DESC")
    suspend fun since(sinceMillis: Long): List<ExerciseSession>

    @Query("DELETE FROM exercise_session WHERE startTime < :beforeMillis")
    suspend fun deleteOlderThan(beforeMillis: Long): Int
}

@Dao
interface NutritionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: NutritionEntry): Long

    @Query("SELECT * FROM nutrition_entry ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<NutritionEntry>>

    @Query("SELECT * FROM nutrition_entry WHERE timestamp BETWEEN :startMillis AND :endMillis ORDER BY timestamp DESC")
    fun observeBetween(startMillis: Long, endMillis: Long): Flow<List<NutritionEntry>>

    @Query("SELECT COALESCE(SUM(calories), 0) FROM nutrition_entry WHERE timestamp BETWEEN :startMillis AND :endMillis")
    fun observeCaloriesBetween(startMillis: Long, endMillis: Long): Flow<Int>

    @Query("SELECT * FROM nutrition_entry WHERE timestamp >= :sinceMillis ORDER BY timestamp DESC")
    suspend fun since(sinceMillis: Long): List<NutritionEntry>

    @Query("DELETE FROM nutrition_entry WHERE timestamp < :beforeMillis")
    suspend fun deleteOlderThan(beforeMillis: Long): Int
}

@Dao
interface DailySummaryDao {
    @Upsert
    suspend fun upsert(summary: DailySummary)

    @Query("SELECT * FROM daily_summary ORDER BY date DESC")
    fun observeAll(): Flow<List<DailySummary>>

    @Query("SELECT * FROM daily_summary WHERE date = :date LIMIT 1")
    suspend fun forDate(date: String): DailySummary?

    @Query("SELECT * FROM daily_summary ORDER BY date DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<DailySummary>

    @Query("SELECT * FROM daily_summary ORDER BY date DESC LIMIT 1")
    fun observeLatest(): Flow<DailySummary?>

    @Query("SELECT COUNT(*) FROM daily_summary")
    suspend fun count(): Int

    @Query("DELETE FROM daily_summary WHERE date < :beforeIsoDate")
    suspend fun deleteOlderThan(beforeIsoDate: String): Int
}

@Dao
interface AnomalyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: AnomalyRecord): Long

    @Query("SELECT * FROM anomaly_record WHERE resolved = 0 ORDER BY date DESC")
    fun observeUnresolved(): Flow<List<AnomalyRecord>>

    @Query("SELECT * FROM anomaly_record ORDER BY date DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<AnomalyRecord>>

    @Query("UPDATE anomaly_record SET resolved = 1 WHERE id = :id")
    suspend fun markResolved(id: Long)

    @Query("DELETE FROM anomaly_record WHERE date < :beforeIsoDate")
    suspend fun deleteOlderThan(beforeIsoDate: String): Int
}

@Dao
interface InsightDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(insights: List<HealthInsight>)

    @Query("SELECT * FROM health_insight ORDER BY generatedDate DESC, priority DESC")
    fun observeAll(): Flow<List<HealthInsight>>

    @Query("SELECT * FROM health_insight WHERE generatedDate = (SELECT MAX(generatedDate) FROM health_insight) ORDER BY priority DESC")
    fun observeLatestBatch(): Flow<List<HealthInsight>>

    @Query("DELETE FROM health_insight WHERE generatedDate < :beforeMillis")
    suspend fun deleteOlderThan(beforeMillis: Long): Int
}
