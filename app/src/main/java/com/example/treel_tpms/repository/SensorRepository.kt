package com.example.treel_tpms.repository

import com.example.treel_tpms.alarm.AlarmState
import com.example.treel_tpms.ble.SensorReading
import com.example.treel_tpms.data.db.dao.SensorConfigDao
import com.example.treel_tpms.data.db.dao.SensorReadingDao
import com.example.treel_tpms.data.db.entities.SensorReadingEntity
import com.example.treel_tpms.watchdog.SensorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SensorRepository @Inject constructor(
    private val readingDao: SensorReadingDao,
    private val configDao: SensorConfigDao
) {
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sensorReadings = MutableStateFlow<Map<String, SensorReading>>(emptyMap())
    val sensorReadings: StateFlow<Map<String, SensorReading>> = _sensorReadings.asStateFlow()

    private val _sensorStates = MutableStateFlow<Map<String, SensorState>>(emptyMap())
    val sensorStates: StateFlow<Map<String, SensorState>> = _sensorStates.asStateFlow()

    private val _alarmStates = MutableStateFlow<Map<String, AlarmState>>(emptyMap())
    val alarmStates: StateFlow<Map<String, AlarmState>> = _alarmStates.asStateFlow()

    fun updateReading(reading: SensorReading) {
        // Update Memory State
        val current = _sensorReadings.value.toMutableMap()
        current[reading.sensorMac] = reading
        _sensorReadings.value = current

        // Persist to Database
        repositoryScope.launch {
            readingDao.insert(
                SensorReadingEntity(
                    sensorMac = reading.sensorMac,
                    tyrePosition = reading.tyrePosition,
                    pressurePsi = reading.pressurePsi,
                    tempC = reading.tempC,
                    batteryPct = reading.batteryPct,
                    rssi = reading.rssi,
                    timestampMs = reading.timestampMs
                )
            )
        }
    }

    fun updateState(sensorMac: String, state: SensorState) {
        val current = _sensorStates.value.toMutableMap()
        if (current[sensorMac] != state) {
            current[sensorMac] = state
            _sensorStates.value = current
        }
    }

    fun updateAlarm(sensorMac: String, alarm: AlarmState) {
        val current = _alarmStates.value.toMutableMap()
        if (current[sensorMac] != alarm) {
            current[sensorMac] = alarm
            _alarmStates.value = current
        }
    }

    fun getConfigs() = configDao.getAllConfigs()
}
