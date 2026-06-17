package com.example.treel_tpms.data.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vehicle_profiles")
data class VehicleProfileEntity(
    @PrimaryKey(autoGenerate = true) val profileId: Int = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isActive: Boolean = false
)
