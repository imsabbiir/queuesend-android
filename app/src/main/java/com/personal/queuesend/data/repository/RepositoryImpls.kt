package com.personal.queuesend.data.repository

import com.personal.queuesend.data.local.db.AppCalibrationEntity
import com.personal.queuesend.data.local.db.CalibrationDao
import com.personal.queuesend.data.local.db.MessagePresetEntity
import com.personal.queuesend.data.local.db.PresetDao
import com.personal.queuesend.data.local.db.PresetWithMessages
import com.personal.queuesend.data.local.db.QueueMessageEntity
import com.personal.queuesend.data.local.db.RunLogDao
import com.personal.queuesend.data.local.db.RunLogEntity
import com.personal.queuesend.domain.model.AppCalibration
import com.personal.queuesend.domain.model.LoopMode
import com.personal.queuesend.domain.model.MessagePreset
import com.personal.queuesend.domain.model.QueueMessage
import com.personal.queuesend.domain.model.RunLog
import com.personal.queuesend.domain.repository.CalibrationRepository
import com.personal.queuesend.domain.repository.PresetRepository
import com.personal.queuesend.domain.repository.RunLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PresetRepositoryImpl @Inject constructor(
    private val presetDao: PresetDao
) : PresetRepository {

    override fun observeAll(): Flow<List<MessagePreset>> {
        return presetDao.observeAllWithMessages().map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun getById(id: Long): MessagePreset? {
        return presetDao.getWithMessages(id)?.toDomain()
    }

    override suspend fun save(preset: MessagePreset): Long {
        val now = System.currentTimeMillis()
        val entity = MessagePresetEntity(
            id = preset.id,
            name = preset.name.trim(),
            targetPackage = preset.targetPackage,
            loopMode = preset.loopMode,
            repeatCount = preset.repeatCount.coerceAtLeast(1),
            delayMs = preset.delayMs,
            jitterEnabled = preset.jitterEnabled,
            jitterPercent = preset.jitterPercent.coerceIn(0, 50),
            createdAt = if (preset.id == 0L) now else preset.createdAt,
            updatedAt = now
        )
        val msgEntities = preset.messages.mapIndexed { idx, msg ->
            QueueMessageEntity(
                id = 0L,
                presetId = preset.id,
                orderIndex = idx,
                text = msg.text,
                perMessageRepeat = msg.perMessageRepeat,
                isEnabled = msg.isEnabled
            )
        }
        return presetDao.upsertPresetWithMessages(entity, msgEntities)
    }

    override suspend fun duplicate(presetId: Long): Long? {
        val existing = getById(presetId) ?: return null
        val now = System.currentTimeMillis()
        return save(
            existing.copy(
                id = 0L,
                name = "${existing.name} (Copy)",
                createdAt = now,
                updatedAt = now,
                messages = existing.messages.map { it.copy(id = 0L, presetId = 0L) }
            )
        )
    }

    override suspend fun delete(presetId: Long) {
        presetDao.deletePreset(presetId)
    }

    override suspend fun seedStarterPresetsIfEmpty(sandboxPackageName: String) {
        if (presetDao.count() > 0) return
        val now = System.currentTimeMillis()
        save(
            MessagePreset(
                name = "Quick Single Ping",
                targetPackage = sandboxPackageName,
                loopMode = LoopMode.FULL_SEQUENCE,
                repeatCount = 5,
                delayMs = 2500L,
                jitterEnabled = true,
                jitterPercent = 25,
                messages = listOf(
                    QueueMessage(orderIndex = 0, text = "Assalamu Alaikum! কেমন আছেন?")
                ),
                createdAt = now,
                updatedAt = now
            )
        )
        save(
            MessagePreset(
                name = "3-Msg Serial Demo",
                targetPackage = sandboxPackageName,
                loopMode = LoopMode.FULL_SEQUENCE,
                repeatCount = 3,
                delayMs = 2500L,
                jitterEnabled = true,
                jitterPercent = 25,
                messages = listOf(
                    QueueMessage(orderIndex = 0, text = "Hello! Starting serial test #1"),
                    QueueMessage(orderIndex = 1, text = "আপনার অর্ডার রেডি হয়েছে ✅"),
                    QueueMessage(orderIndex = 2, text = "Confirm korle pathiye dibo")
                ),
                createdAt = now + 1,
                updatedAt = now + 1
            )
        )
    }

    private fun PresetWithMessages.toDomain(): MessagePreset {
        return MessagePreset(
            id = preset.id,
            name = preset.name,
            targetPackage = preset.targetPackage,
            loopMode = preset.loopMode,
            repeatCount = preset.repeatCount,
            delayMs = preset.delayMs,
            jitterEnabled = preset.jitterEnabled,
            jitterPercent = preset.jitterPercent,
            messages = messages
                .sortedBy { it.orderIndex }
                .map {
                    QueueMessage(
                        id = it.id,
                        presetId = it.presetId,
                        orderIndex = it.orderIndex,
                        text = it.text,
                        perMessageRepeat = it.perMessageRepeat,
                        isEnabled = it.isEnabled
                    )
                },
            createdAt = preset.createdAt,
            updatedAt = preset.updatedAt
        )
    }
}

@Singleton
class CalibrationRepositoryImpl @Inject constructor(
    private val calibrationDao: CalibrationDao
) : CalibrationRepository {

    override fun observeAll(): Flow<List<AppCalibration>> {
        return calibrationDao.observeAll().map { list -> list.map { it.toDomain() } }
    }

    override suspend fun get(packageName: String, orientation: Int): AppCalibration? {
        return calibrationDao.get(packageName, orientation)?.toDomain()
    }

    override suspend fun save(calibration: AppCalibration) {
        calibrationDao.upsert(
            AppCalibrationEntity(
                packageName = calibration.packageName,
                orientation = calibration.orientation,
                inputNormX = calibration.inputNormX,
                inputNormY = calibration.inputNormY,
                sendNormX = calibration.sendNormX,
                sendNormY = calibration.sendNormY,
                imeWasVisible = calibration.imeWasVisible,
                preferGestureFallback = calibration.preferGestureFallback,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun deleteByPackage(packageName: String) {
        calibrationDao.deleteByPackage(packageName)
    }

    private fun AppCalibrationEntity.toDomain(): AppCalibration {
        return AppCalibration(
            packageName = packageName,
            orientation = orientation,
            inputNormX = inputNormX,
            inputNormY = inputNormY,
            sendNormX = sendNormX,
            sendNormY = sendNormY,
            imeWasVisible = imeWasVisible,
            preferGestureFallback = preferGestureFallback,
            updatedAt = updatedAt
        )
    }
}

@Singleton
class RunLogRepositoryImpl @Inject constructor(
    private val runLogDao: RunLogDao
) : RunLogRepository {

    override fun observeRecent(): Flow<List<RunLog>> {
        return runLogDao.observeRecent().map { list ->
            list.map {
                RunLog(
                    id = it.id,
                    presetId = it.presetId,
                    targetPackage = it.targetPackage,
                    startedAt = it.startedAt,
                    endedAt = it.endedAt,
                    sentCount = it.sentCount,
                    plannedCount = it.plannedCount,
                    terminalState = it.terminalState,
                    errorDetail = it.errorDetail
                )
            }
        }
    }

    override suspend fun record(log: RunLog) {
        runLogDao.insertAndPrune(
            RunLogEntity(
                presetId = log.presetId,
                targetPackage = log.targetPackage,
                startedAt = log.startedAt,
                endedAt = log.endedAt,
                sentCount = log.sentCount,
                plannedCount = log.plannedCount,
                terminalState = log.terminalState,
                errorDetail = log.errorDetail
            ),
            maxRows = 50
        )
    }
}
