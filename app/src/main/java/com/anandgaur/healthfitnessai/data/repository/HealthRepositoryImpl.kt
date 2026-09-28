package com.anandgaur.healthfitnessai.data.repository

import com.anandgaur.healthfitnessai.data.local.dao.AnomalyDao
import com.anandgaur.healthfitnessai.data.local.dao.DailySummaryDao
import com.anandgaur.healthfitnessai.data.local.dao.ExerciseSessionDao
import com.anandgaur.healthfitnessai.data.local.dao.InsightDao
import com.anandgaur.healthfitnessai.data.local.dao.NutritionDao
import com.anandgaur.healthfitnessai.data.local.entity.AnomalyRecord
import com.anandgaur.healthfitnessai.data.local.entity.DailySummary
import com.anandgaur.healthfitnessai.data.local.entity.ExerciseSession
import com.anandgaur.healthfitnessai.data.local.entity.HealthInsight
import com.anandgaur.healthfitnessai.data.local.entity.NutritionEntry
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HealthRepositoryImpl @Inject constructor(
    private val exerciseDao: ExerciseSessionDao,
    private val nutritionDao: NutritionDao,
    private val dailySummaryDao: DailySummaryDao,
    private val anomalyDao: AnomalyDao,
    private val insightDao: InsightDao,
) : HealthRepository {

    override suspend fun saveExerciseSession(session: ExerciseSession): Long =
        exerciseDao.insert(session)

    override fun observeExerciseSessions(): Flow<List<ExerciseSession>> = exerciseDao.observeAll()
    override fun observeLatestExerciseSession(): Flow<ExerciseSession?> = exerciseDao.observeLatest()
    override suspend fun exerciseSessionsSince(sinceMillis: Long): List<ExerciseSession> =
        exerciseDao.since(sinceMillis)

    override suspend fun saveNutritionEntry(entry: NutritionEntry): Long = nutritionDao.insert(entry)
    override fun observeNutritionEntries(): Flow<List<NutritionEntry>> = nutritionDao.observeAll()
    override fun observeCaloriesBetween(startMillis: Long, endMillis: Long): Flow<Int> =
        nutritionDao.observeCaloriesBetween(startMillis, endMillis)

    override fun observeNutritionBetween(startMillis: Long, endMillis: Long): Flow<List<NutritionEntry>> =
        nutritionDao.observeBetween(startMillis, endMillis)

    override suspend fun nutritionSince(sinceMillis: Long): List<NutritionEntry> =
        nutritionDao.since(sinceMillis)

    override suspend fun upsertDailySummary(summary: DailySummary) = dailySummaryDao.upsert(summary)
    override fun observeDailySummaries(): Flow<List<DailySummary>> = dailySummaryDao.observeAll()
    override fun observeLatestDailySummary(): Flow<DailySummary?> = dailySummaryDao.observeLatest()
    override suspend fun dailySummaryForDate(isoDate: String): DailySummary? =
        dailySummaryDao.forDate(isoDate)

    override suspend fun latestDailySummaries(limit: Int): List<DailySummary> =
        dailySummaryDao.latest(limit)

    override suspend fun dailySummaryCount(): Int = dailySummaryDao.count()

    override suspend fun saveAnomaly(record: AnomalyRecord): Long = anomalyDao.insert(record)
    override fun observeUnresolvedAnomalies(): Flow<List<AnomalyRecord>> =
        anomalyDao.observeUnresolved()

    override fun observeRecentAnomalies(limit: Int): Flow<List<AnomalyRecord>> =
        anomalyDao.observeRecent(limit)

    override suspend fun resolveAnomaly(id: Long) = anomalyDao.markResolved(id)

    override suspend fun saveInsights(insights: List<HealthInsight>) = insightDao.insertAll(insights)
    override fun observeInsights(): Flow<List<HealthInsight>> = insightDao.observeAll()
    override fun observeLatestInsightBatch(): Flow<List<HealthInsight>> =
        insightDao.observeLatestBatch()

    override suspend fun purgeDataOlderThan(retentionDays: Long) {
        val nowMillis = System.currentTimeMillis()
        val cutoffMillis = nowMillis - retentionDays * MILLIS_PER_DAY
        val cutoffIsoDate = LocalDate.now(ZoneId.systemDefault())
            .minusDays(retentionDays)
            .toString()

        exerciseDao.deleteOlderThan(cutoffMillis)
        nutritionDao.deleteOlderThan(cutoffMillis)
        dailySummaryDao.deleteOlderThan(cutoffIsoDate)
        anomalyDao.deleteOlderThan(cutoffIsoDate)
        insightDao.deleteOlderThan(cutoffMillis)
    }

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }
}
