package com.arythma.mobile.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

@Database(
    entities = [
        SessionEntity::class,
        SensorBatchEntity::class,
        EcgRecordingEntity::class,
        EpisodeEntity::class,
        WindowResultEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class ArythmaDatabase : RoomDatabase() {
    abstract fun sessions(): SessionDao
    abstract fun batches(): SensorBatchDao
    abstract fun ecg(): EcgRecordingDao
    abstract fun episodes(): EpisodeDao
    abstract fun windowResults(): WindowResultDao

    companion object {
        const val NAME = "arythma.db"
    }
}

class Converters {
    @TypeConverter
    fun fromStatus(status: EpisodeStatus): String = status.name

    @TypeConverter
    fun toStatus(value: String): EpisodeStatus = EpisodeStatus.valueOf(value)
}
