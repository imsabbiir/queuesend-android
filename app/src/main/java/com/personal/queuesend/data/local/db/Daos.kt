package com.personal.queuesend.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PresetDao {
    @Transaction
    @Query("SELECT * FROM message_presets ORDER BY updatedAt DESC")
    fun observeAllWithMessages(): Flow<List<PresetWithMessages>>

    @Transaction
    @Query("SELECT * FROM message_presets WHERE id = :id")
    suspend fun getWithMessages(id: Long): PresetWithMessages?

    @Query("SELECT COUNT(*) FROM message_presets")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: MessagePresetEntity): Long

    @Update
    suspend fun updatePreset(preset: MessagePresetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<QueueMessageEntity>)

    @Query("DELETE FROM queue_messages WHERE presetId = :presetId")
    suspend fun deleteMessagesForPreset(presetId: Long)

    @Query("DELETE FROM message_presets WHERE id = :presetId")
    suspend fun deletePreset(presetId: Long)

    @Transaction
    suspend fun upsertPresetWithMessages(
        preset: MessagePresetEntity,
        messages: List<QueueMessageEntity>
    ): Long {
        val presetId = if (preset.id == 0L) {
            insertPreset(preset)
        } else {
            updatePreset(preset)
            deleteMessagesForPreset(preset.id)
            preset.id
        }
        val normalized = messages.mapIndexed { idx, msg ->
            msg.copy(id = 0L, presetId = presetId, orderIndex = idx)
        }
        if (normalized.isNotEmpty()) {
            insertMessages(normalized)
        }
        return presetId
    }
}

@Dao
interface CalibrationDao {
    @Query("SELECT * FROM app_calibrations ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<AppCalibrationEntity>>

    @Query("SELECT * FROM app_calibrations WHERE packageName = :packageName AND orientation = :orientation LIMIT 1")
    suspend fun get(packageName: String, orientation: Int): AppCalibrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppCalibrationEntity)

    @Query("DELETE FROM app_calibrations WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}

@Dao
interface RunLogDao {
    @Query("SELECT * FROM run_logs ORDER BY endedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<RunLogEntity>>

    @Insert
    suspend fun insert(entity: RunLogEntity): Long

    @Query("DELETE FROM run_logs WHERE id NOT IN (SELECT id FROM run_logs ORDER BY endedAt DESC LIMIT :keepCount)")
    suspend fun pruneOlderThan(keepCount: Int = 50)

    @Transaction
    suspend fun insertAndPrune(entity: RunLogEntity, maxRows: Int = 50) {
        insert(entity)
        pruneOlderThan(maxRows)
    }
}
