package com.personal.queuesend.domain.repository

import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.RunLog
import kotlinx.coroutines.flow.Flow

interface PresetRepository {
    fun observeAll(): Flow<List<MessagePreset>>
    suspend fun getById(id: Long): MessagePreset?
    suspend fun save(preset: MessagePreset): Long
    suspend fun duplicate(presetId: Long): Long?
    suspend fun delete(presetId: Long)
    suspend fun seedStarterPresetsIfEmpty(sandboxPackageName: String)
}

interface CalibrationRepository {
    fun observeAll(): Flow<List<com.personal.queuesend.domain.model.AppCalibration>>
    suspend fun get(packageName: String, orientation: Int): com.personal.queuesend.domain.model.AppCalibration?
    suspend fun save(calibration: com.personal.queuesend.domain.model.AppCalibration)
    suspend fun deleteByPackage(packageName: String)
}

interface PreferencesRepository {
    val preferences: Flow<com.personal.queuesend.domain.model.UserPreferences>
    suspend fun update(transform: (com.personal.queuesend.domain.model.UserPreferences) -> com.personal.queuesend.domain.model.UserPreferences)
}

interface RunLogRepository {
    fun observeRecent(): Flow<List<RunLog>>
    suspend fun record(log: RunLog)
}
