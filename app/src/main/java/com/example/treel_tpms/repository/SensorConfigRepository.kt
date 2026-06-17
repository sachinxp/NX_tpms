package com.example.treel_tpms.repository

import com.example.treel_tpms.data.db.dao.SensorConfigDao
import com.example.treel_tpms.data.db.entities.SensorConfigEntity
import com.example.treel_tpms.data.model.TyrePosition
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SensorConfigRepository @Inject constructor(
    private val configDao: SensorConfigDao
) {
    fun getAllConfigs(): Flow<List<SensorConfigEntity>> = configDao.getAllConfigs()

    suspend fun saveConfig(mac: String, position: TyrePosition, name: String = "") {
        configDao.insertConfig(
            SensorConfigEntity(
                sensorMac = mac,
                displayName = name.ifBlank { position.name },
                tyrePosition = position,
                enabled = true
            )
        )
    }

    suspend fun deleteConfig(mac: String) {
        configDao.deleteConfig(mac)
    }
}
