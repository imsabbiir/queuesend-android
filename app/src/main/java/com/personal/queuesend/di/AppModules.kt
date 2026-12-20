package com.personal.queuesend.di

import android.content.Context
import androidx.room.Room
import com.personal.queuesend.data.local.db.AppDatabase
import com.personal.queuesend.data.local.db.CalibrationDao
import com.personal.queuesend.data.local.db.PresetDao
import com.personal.queuesend.data.local.db.RunLogDao
import com.personal.queuesend.data.local.prefs.UserPreferencesDataStore
import com.personal.queuesend.data.repository.CalibrationRepositoryImpl
import com.personal.queuesend.data.repository.PresetRepositoryImpl
import com.personal.queuesend.data.repository.RunLogRepositoryImpl
import com.personal.queuesend.domain.repository.CalibrationRepository
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.domain.repository.PresetRepository
import com.personal.queuesend.domain.repository.RunLogRepository
import com.personal.queuesend.engine.accessibility.AccessibilityActionDriver
import com.personal.queuesend.engine.orchestrator.AutomationActionDriver
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "queuesend.db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun providePresetDao(db: AppDatabase): PresetDao = db.presetDao()

    @Provides
    fun provideCalibrationDao(db: AppDatabase): CalibrationDao = db.calibrationDao()

    @Provides
    fun provideRunLogDao(db: AppDatabase): RunLogDao = db.runLogDao()

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {

    @Binds
    @Singleton
    abstract fun bindPresetRepository(impl: PresetRepositoryImpl): PresetRepository

    @Binds
    @Singleton
    abstract fun bindCalibrationRepository(impl: CalibrationRepositoryImpl): CalibrationRepository

    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(impl: UserPreferencesDataStore): PreferencesRepository

    @Binds
    @Singleton
    abstract fun bindRunLogRepository(impl: RunLogRepositoryImpl): RunLogRepository

    @Binds
    @Singleton
    abstract fun bindAutomationActionDriver(impl: AccessibilityActionDriver): AutomationActionDriver
}
