package com.example.treel_tpms.data.db.dao

import androidx.room.*
import com.example.treel_tpms.data.db.entities.VehicleProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VehicleProfileDao {
    @Query("SELECT * FROM vehicle_profiles ORDER BY createdAt DESC")
    fun getAllProfiles(): Flow<List<VehicleProfileEntity>>

    @Query("SELECT * FROM vehicle_profiles WHERE isActive = 1 LIMIT 1")
    fun getActiveProfile(): Flow<VehicleProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: VehicleProfileEntity)

    @Update
    suspend fun updateProfile(profile: VehicleProfileEntity)

    @Query("UPDATE vehicle_profiles SET isActive = 0")
    suspend fun deactivateAll()

    @Query("UPDATE vehicle_profiles SET isActive = 1 WHERE profileId = :profileId")
    suspend fun markActive(profileId: Int)

    @Transaction
    suspend fun setActiveProfile(profileId: Int) {
        deactivateAll()
        markActive(profileId)
    }

    @Query("DELETE FROM vehicle_profiles WHERE profileId = :profileId")
    suspend fun deleteProfile(profileId: Int)
}
