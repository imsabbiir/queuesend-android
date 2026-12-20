package com.personal.queuesend.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        MessagePresetEntity::class,
        QueueMessageEntity::class,
        AppCalibrationEntity::class,
        RunLogEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao
    abstract fun calibrationDao(): CalibrationDao
    abstract fun runLogDao(): RunLogDao
}
