package com.personal.queuesend.data.local.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter
import com.personal.queuesend.domain.model.LoopMode

class Converters {
    @TypeConverter
    fun fromLoopMode(value: LoopMode): String = value.name

    @TypeConverter
    fun toLoopMode(value: String): LoopMode {
        return runCatching { LoopMode.valueOf(value) }.getOrDefault(LoopMode.FULL_SEQUENCE)
    }
}

@Entity(tableName = "message_presets")
data class MessagePresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val targetPackage: String?,
    val loopMode: LoopMode,
    val repeatCount: Int,
    val delayMs: Long,
    val jitterEnabled: Boolean,
    val jitterPercent: Int,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "queue_messages",
    foreignKeys = [
        ForeignKey(
            entity = MessagePresetEntity::class,
            parentColumns = ["id"],
            childColumns = ["presetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["presetId"])]
)
data class QueueMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val presetId: Long,
    val orderIndex: Int,
    val text: String,
    val perMessageRepeat: Int? = null,
    val isEnabled: Boolean = true
)

data class PresetWithMessages(
    @Embedded val preset: MessagePresetEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "presetId"
    )
    val messages: List<QueueMessageEntity>
)

@Entity(
    tableName = "app_calibrations",
    primaryKeys = ["packageName", "orientation"]
)
data class AppCalibrationEntity(
    val packageName: String,
    val orientation: Int,
    val inputNormX: Float?,
    val inputNormY: Float?,
    val sendNormX: Float,
    val sendNormY: Float,
    val imeWasVisible: Boolean,
    val preferGestureFallback: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "run_logs")
data class RunLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val presetId: Long?,
    val targetPackage: String,
    val startedAt: Long,
    val endedAt: Long,
    val sentCount: Int,
    val plannedCount: Int,
    val terminalState: String,
    val errorDetail: String?
)
