package com.example.treel_tpms.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.treel_tpms.data.db.dao.SensorConfigDao
import com.example.treel_tpms.data.db.dao.SensorReadingDao
import com.example.treel_tpms.data.db.dao.TripDao
import com.example.treel_tpms.data.db.dao.VehicleProfileDao
import com.example.treel_tpms.data.db.entities.DeadEventEntity
import com.example.treel_tpms.data.db.entities.SensorConfigEntity
import com.example.treel_tpms.data.db.entities.SensorReadingEntity
import com.example.treel_tpms.data.db.entities.TripEntity
import com.example.treel_tpms.data.db.entities.VehicleProfileEntity

@Database(
    entities = [
        SensorReadingEntity::class,
        SensorConfigEntity::class,
        TripEntity::class,
        DeadEventEntity::class,
        VehicleProfileEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sensorReadingDao(): SensorReadingDao
    abstract fun sensorConfigDao(): SensorConfigDao
    abstract fun tripDao(): TripDao
    abstract fun vehicleProfileDao(): VehicleProfileDao
}
