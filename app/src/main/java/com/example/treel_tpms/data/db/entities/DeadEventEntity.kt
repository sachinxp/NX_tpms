package com.example.treel_tpms.data.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.treel_tpms.data.model.TyrePosition

@Entity(tableName = "sensor_dead_events")
data class DeadEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sensorMac: String,
    val tyrePosition: TyrePosition,
    val deadSinceMs: Long,
    val recoveredMs: Long? = null,
    val profileId: Int = 1
)
