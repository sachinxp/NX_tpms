package com.example.treel_tpms.repository

import com.example.treel_tpms.data.db.dao.VehicleProfileDao
import com.example.treel_tpms.data.db.entities.VehicleProfileEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepository @Inject constructor(
    private val profileDao: VehicleProfileDao
) {
    fun getAllProfiles(): Flow<List<VehicleProfileEntity>> = profileDao.getAllProfiles()
    
    fun getActiveProfile(): Flow<VehicleProfileEntity?> = profileDao.getActiveProfile()

    suspend fun addProfile(name: String) {
        profileDao.insertProfile(VehicleProfileEntity(name = name))
    }

    suspend fun selectProfile(profileId: Int) {
        profileDao.markActive(profileId)
    }

    suspend fun deleteProfile(profileId: Int) {
        profileDao.deleteProfile(profileId)
    }
}
