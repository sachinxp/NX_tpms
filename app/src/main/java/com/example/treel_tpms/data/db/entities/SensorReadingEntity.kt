package com.example.treel_tpms.data.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.treel_tpms.data.model.TyrePosition

@Entity(tableName = "sensor_readings")
data class SensorReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sensorMac: String,
    val tyrePosition: TyrePosition,
    val pressurePsi: Float,
    val tempC: Int,
    val batteryPct: Int,
    val rssi: Int,
    val timestampMs: Long,
    val profileId: Int = 1
)
