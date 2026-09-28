package com.anandgaur.healthfitnessai.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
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

/**
 * The single encrypted Room database shared by ALL four features and the insight engine.
 * Encryption is applied at construction time in [com.anandgaur.healthfitnessai.di.DatabaseModule]
 * via the SQLCipher SupportFactory keyed from the Android Keystore.
 */
@Database(
    entities = [
        ExerciseSession::class,
        NutritionEntry::class,
        DailySummary::class,
        AnomalyRecord::class,
        HealthInsight::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class VitalAIDatabase : RoomDatabase() {
    abstract fun exerciseSessionDao(): ExerciseSessionDao
    abstract fun nutritionDao(): NutritionDao
    abstract fun dailySummaryDao(): DailySummaryDao
    abstract fun anomalyDao(): AnomalyDao
    abstract fun insightDao(): InsightDao
}
