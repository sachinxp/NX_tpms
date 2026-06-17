package com.example.treel_tpms.watchdog

import android.os.Handler
import android.os.Looper
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SensorTimeoutWatchdog @Inject constructor() {
    private val handler = Handler(Looper.getMainLooper())
    private val lastSeenMap = mutableMapOf<String, Long>()
    
    // Configurable thresholds (defaults from doc)
    var staleThresholdMs = 5000L // 5 seconds
    var deadTimeoutMs = 300000L // 5 minutes

    private var onStateChanged: ((String, SensorState) -> Unit)? = null

    private val ticker = object : Runnable {
        override fun run() {
            evaluateStates()
            handler.postDelayed(this, 1000) // Tick every 1s
        }
    }

    fun start(callback: (String, SensorState) -> Unit) {
        this.onStateChanged = callback
        handler.post(ticker)
    }

    fun stop() {
        handler.removeCallbacks(ticker)
    }

    fun updateSeen(sensorMac: String) {
        lastSeenMap[sensorMac] = System.currentTimeMillis()
    }

    private fun evaluateStates() {
        val now = System.currentTimeMillis()
        lastSeenMap.forEach { (mac, lastSeen) ->
            val diff = now - lastSeen
            val newState = when {
                diff >= deadTimeoutMs -> SensorState.DEAD
                diff >= staleThresholdMs -> SensorState.STALE
                else -> SensorState.ACTIVE
            }
            onStateChanged?.invoke(mac, newState)
        }
    }
}
