package com.example.treel_tpms.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.treel_tpms.data.db.entities.SensorConfigEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SensorConfigDao {
    @Query("SELECT * FROM sensor_config")
    fun getAllConfigs(): Flow<List<SensorConfigEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConfig(config: SensorConfigEntity)

    @Query("DELETE FROM sensor_config WHERE sensorMac = :mac")
    suspend fun deleteConfig(mac: String)
}
