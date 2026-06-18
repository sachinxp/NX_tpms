package com.example.treel_tpms.alarm

import android.os.Handler
import android.os.Looper
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SnoozeManager @Inject constructor() {
    private val handler = Handler(Looper.getMainLooper())
    private val snoozedSensors = mutableMapOf<String, Long>()
    var snoozeDurationMs = 5 * 60 * 1000L

    fun snooze(sensorMac: String, onExpired: (String) -> Unit) {
        snoozedSensors[sensorMac] = System.currentTimeMillis()
        
        // Remove any existing snooze timer for this sensor
        handler.removeCallbacksAndMessages(sensorMac)
        
        handler.postDelayed({
            snoozedSensors.remove(sensorMac)
            onExpired(sensorMac)
        }, sensorMac, snoozeDurationMs)
    }

    fun isSnoozed(sensorMac: String): Boolean {
        val snoozeTime = snoozedSensors[sensorMac] ?: return false
        if (System.currentTimeMillis() - snoozeTime > snoozeDurationMs) {
            snoozedSensors.remove(sensorMac)
            return false
        }
        return true
    }

    fun getRemainingMs(sensorMac: String): Long {
        val start = snoozedSensors[sensorMac] ?: return 0L
        val remaining = snoozeDurationMs - (System.currentTimeMillis() - start)
        return maxOf(0L, remaining)
    }

    fun clearSnooze(sensorMac: String) {
        snoozedSensors.remove(sensorMac)
        handler.removeCallbacksAndMessages(sensorMac)
    }
}
