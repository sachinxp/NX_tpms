package com.example.treel_tpms.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.treel_tpms.alarm.AlarmState
import com.example.treel_tpms.alarm.SnoozeManager
import com.example.treel_tpms.ble.SensorReading
import com.example.treel_tpms.data.datastore.SettingsDataStore
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.repository.SensorConfigRepository
import com.example.treel_tpms.repository.SensorRepository
import com.example.treel_tpms.watchdog.SensorState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TyreUiState(
    val position: TyrePosition,
    val sensorMac: String? = null,
    val reading: SensorReading? = null,
    val sensorState: SensorState = SensorState.DEAD,
    val alarmState: AlarmState = AlarmState.CLEAR,
    val snoozeRemainingSec: Int = 0
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val sensorRepository: SensorRepository,
    private val snoozeManager: SnoozeManager,
    private val configRepository: SensorConfigRepository,
    settingsDataStore: SettingsDataStore
) : ViewModel() {

    val carPhotoPath: StateFlow<String?> = settingsDataStore.settingsFlow
        .map { it.carPhotoPath }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val tyreStates: StateFlow<List<TyreUiState>> = combine(
        sensorRepository.sensorReadings,
        sensorRepository.sensorStates,
        sensorRepository.alarmStates,
        configRepository.getAllConfigs()
    ) { readings, states, alarms, configs ->
        val positionToMac = configs.associate { it.tyrePosition to it.sensorMac }
        val macToPosition = configs.associate { it.sensorMac to it.tyrePosition }

        TyrePosition.entries.map { position ->
            val mac = positionToMac[position]
            val reading = mac?.let { readings[it] }
                ?: readings.values.find { it.tyrePosition == position }

            val state = mac?.let { states[it] } ?: SensorState.DEAD
            val alarm = mac?.let { alarms[it] } ?: AlarmState.CLEAR
            val snoozeRemaining = if (alarm == AlarmState.SNOOZED && mac != null) {
                (snoozeManager.getRemainingMs(mac) / 1000).toInt()
            } else 0

            TyreUiState(
                position = position,
                sensorMac = mac,
                reading = reading,
                sensorState = state,
                alarmState = alarm,
                snoozeRemainingSec = snoozeRemaining
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TyrePosition.entries.map { TyreUiState(it) }
    )

    val activeAlarmCount: StateFlow<Int> = tyreStates.map { list ->
        list.count { it.alarmState == AlarmState.TRIGGERED }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    fun snoozeAlarm(sensorMac: String) {
        // Never let a failure here close the app.
        runCatching {
            snoozeManager.snooze(sensorMac) { expiredMac ->
                // When snooze expires, the next evaluation re-triggers it if the condition persists.
                runCatching { sensorRepository.updateAlarm(expiredMac, AlarmState.CLEAR) }
            }
            sensorRepository.updateAlarm(sensorMac, AlarmState.SNOOZED)
        }
    }
}
