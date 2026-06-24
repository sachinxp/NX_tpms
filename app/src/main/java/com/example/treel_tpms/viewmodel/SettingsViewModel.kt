package com.example.treel_tpms.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.treel_tpms.data.datastore.AlarmConfig
import com.example.treel_tpms.data.datastore.AlarmConfigStore
import com.example.treel_tpms.data.datastore.PacketConfig
import com.example.treel_tpms.data.datastore.PacketConfigStore
import com.example.treel_tpms.data.datastore.SettingsDataStore
import com.example.treel_tpms.data.datastore.SettingsState
import com.example.treel_tpms.data.db.dao.SensorReadingDao
import com.example.treel_tpms.data.db.entities.SensorConfigEntity
import com.example.treel_tpms.export.CsvExporter
import com.example.treel_tpms.repository.SensorConfigRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val alarmConfigStore: AlarmConfigStore,
    private val packetConfigStore: PacketConfigStore,
    private val sensorConfigRepository: SensorConfigRepository,
    private val csvExporter: CsvExporter,
    private val readingDao: SensorReadingDao
) : ViewModel() {

    val settingsState: StateFlow<SettingsState?> = settingsDataStore.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val alarmConfig: StateFlow<AlarmConfig?> = alarmConfigStore.config
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val packetConfig: StateFlow<PacketConfig?> = packetConfigStore.config
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val sensorConfigs: StateFlow<List<SensorConfigEntity>> = sensorConfigRepository.getAllConfigs()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun updatePressureUnit(unit: String) {
        viewModelScope.launch { settingsDataStore.updatePressureUnit(unit) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setKeepScreenOn(enabled) }
    }

    fun setCarPhotoPath(path: String?) {
        viewModelScope.launch { settingsDataStore.setCarPhotoPath(path) }
    }

    fun setOrientationMode(mode: String) {
        viewModelScope.launch { settingsDataStore.setOrientationMode(mode) }
    }

    fun updateAlarmThresholds(low: Float, high: Float, temp: Int) {
        viewModelScope.launch { alarmConfigStore.updateThresholds(low, high, temp) }
    }

    fun updateSnoozeMin(min: Int) {
        viewModelScope.launch { alarmConfigStore.updateSnoozeMin(min) }
    }

    fun updateAlertDelaySec(sec: Int) {
        viewModelScope.launch { alarmConfigStore.updateAlertDelaySec(sec) }
    }

    fun toggleSensorMuted(mac: String) {
        viewModelScope.launch { settingsDataStore.toggleSensorMuted(mac) }
    }

    fun updateTimeouts(warningMin: Int, deadMin: Int) {
        viewModelScope.launch {
            settingsDataStore.setWarningThreshold(warningMin)
            settingsDataStore.setDeadTimeout(deadMin)
        }
    }

    fun updatePacketConfig(config: PacketConfig) {
        viewModelScope.launch { packetConfigStore.updateConfig(config) }
    }

    fun exportData(sensorMac: String, callback: (File?) -> Unit) {
        viewModelScope.launch {
            val file = csvExporter.exportLatestReadings(sensorMac)
            callback(file)
        }
    }

    fun exportAllData(callback: (File?) -> Unit) {
        viewModelScope.launch {
            val allReadings = readingDao.getAllReadings().first()
            if (allReadings.isEmpty()) { callback(null); return@launch }
            val file = csvExporter.exportLatestReadings(allReadings.first().sensorMac)
            callback(file)
        }
    }
}
