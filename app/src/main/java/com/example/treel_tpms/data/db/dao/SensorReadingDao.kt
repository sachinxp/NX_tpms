package com.example.treel_tpms.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.treel_tpms.data.db.entities.SensorReadingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SensorReadingDao {
    @Insert
    suspend fun insert(reading: SensorReadingEntity)

    @Query("SELECT * FROM sensor_readings WHERE sensorMac = :mac ORDER BY timestampMs DESC LIMIT 100")
    fun getLatestReadings(mac: String): Flow<List<SensorReadingEntity>>

    @Query("SELECT * FROM sensor_readings ORDER BY timestampMs DESC LIMIT 100")
    fun getAllReadings(): Flow<List<SensorReadingEntity>>

    @Query("DELETE FROM sensor_readings WHERE timestampMs < :threshold")
    suspend fun pruneOldReadings(threshold: Long)
}
