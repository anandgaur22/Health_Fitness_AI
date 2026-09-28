package com.anandgaur.healthfitnessai.di

import android.content.Context
import androidx.room.Room
import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.data.crypto.DatabaseKeyProvider
import com.anandgaur.healthfitnessai.data.local.VitalAIDatabase
import com.anandgaur.healthfitnessai.data.local.dao.AnomalyDao
import com.anandgaur.healthfitnessai.data.local.dao.DailySummaryDao
import com.anandgaur.healthfitnessai.data.local.dao.ExerciseSessionDao
import com.anandgaur.healthfitnessai.data.local.dao.InsightDao
import com.anandgaur.healthfitnessai.data.local.dao.NutritionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

/**
 * Provides the SINGLE encrypted Room database shared by every feature.
 *
 * The database file is transparently encrypted with SQLCipher (AES-256). The passphrase is
 * generated once and sealed behind an Android Keystore master key via [DatabaseKeyProvider],
 * so no health data is ever readable at rest and nothing leaves the device.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabaseKeyProvider(
        @ApplicationContext context: Context,
    ): DatabaseKeyProvider = DatabaseKeyProvider(context)

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        keyProvider: DatabaseKeyProvider,
    ): VitalAIDatabase {
        // Load native SQLCipher libraries before opening any connection.
        System.loadLibrary("sqlcipher")
        val factory = SupportOpenHelperFactory(keyProvider.getOrCreatePassphrase())
        return Room.databaseBuilder(context, VitalAIDatabase::class.java, Constants.DATABASE_NAME)
            .openHelperFactory(factory)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    @Provides
    fun provideExerciseDao(db: VitalAIDatabase): ExerciseSessionDao = db.exerciseSessionDao()

    @Provides
    fun provideNutritionDao(db: VitalAIDatabase): NutritionDao = db.nutritionDao()

    @Provides
    fun provideDailySummaryDao(db: VitalAIDatabase): DailySummaryDao = db.dailySummaryDao()

    @Provides
    fun provideAnomalyDao(db: VitalAIDatabase): AnomalyDao = db.anomalyDao()

    @Provides
    fun provideInsightDao(db: VitalAIDatabase): InsightDao = db.insightDao()
}
