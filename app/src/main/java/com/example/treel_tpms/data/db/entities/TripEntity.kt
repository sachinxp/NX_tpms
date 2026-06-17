package com.example.treel_tpms.data.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val tripId: Long = 0,
    val profileId: Int = 1,
    val startMs: Long,
    val endMs: Long? = null,
    val maxTemp: Int = 0,
    val minPressure: Float = 0f,
    val maxPressure: Float = 0f
)
