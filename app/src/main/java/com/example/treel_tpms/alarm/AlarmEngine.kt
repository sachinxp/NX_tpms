package com.example.treel_tpms.alarm

import com.example.treel_tpms.ble.SensorReading
import com.example.treel_tpms.data.datastore.AlarmConfig
import com.example.treel_tpms.watchdog.SensorState
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmEngine @Inject constructor() {

    private var currentConfig = AlarmConfig(
        pressureLow = 25f,
        pressureHigh = 45f,
        tempHigh = 80,
        snoozeMin = 5,
        alertDelaySec = 0
    )
    
    private val sensorAlarmStates = mutableMapOf<String, AlarmState>()

    fun updateConfig(config: AlarmConfig) {
        currentConfig = config
    }

    fun evaluate(reading: SensorReading, sensorState: SensorState): AlarmState {
        val mac = reading.sensorMac
        val currentState = sensorAlarmStates[mac] ?: AlarmState.CLEAR

        // If snoozed, we stay snoozed. The SnoozeManager handles expiration by clearing this state.
        if (currentState == AlarmState.SNOOZED) return AlarmState.SNOOZED

        val isViolated = reading.pressurePsi < currentConfig.pressureLow ||
                reading.pressurePsi > currentConfig.pressureHigh ||
                reading.tempC > currentConfig.tempHigh ||
                sensorState == SensorState.DEAD

        val newState = if (isViolated) {
            AlarmState.TRIGGERED
        } else {
            AlarmState.CLEAR
        }

        sensorAlarmStates[mac] = newState
        return newState
    }

    fun snooze(sensorMac: String) {
        sensorAlarmStates[sensorMac] = AlarmState.SNOOZED
    }

    fun clear(sensorMac: String) {
        sensorAlarmStates[sensorMac] = AlarmState.CLEAR
    }
}
