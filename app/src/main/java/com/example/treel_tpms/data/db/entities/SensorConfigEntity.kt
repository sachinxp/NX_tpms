package com.example.treel_tpms.data.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.treel_tpms.data.model.TyrePosition

@Entity(tableName = "sensor_config")
data class SensorConfigEntity(
    @PrimaryKey val sensorMac: String,
    val displayName: String,
    val tyrePosition: TyrePosition,
    val enabled: Boolean = true,
    val profileId: Int = 1
)
