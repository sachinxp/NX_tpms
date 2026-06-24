package com.example.treel_tpms.watchdog

import android.os.Handler
import android.os.Looper
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SensorTimeoutWatchdog @Inject constructor() {
    private val handler = Handler(Looper.getMainLooper())
    private val lastSeenMap = mutableMapOf<String, Long>()
    
    // Configurable thresholds. Defaults: Warning at 7 min, Dead at 10 min.
    var staleThresholdMs = 7 * 60 * 1000L  // 7 minutes (Warning)
    var deadTimeoutMs = 10 * 60 * 1000L    // 10 minutes (Dead)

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

    /** Clears tracked sensors — used when the monitoring engine is restarted. */
    fun reset() {
        lastSeenMap.clear()
    }

    private fun evaluateStates() {
        val now = System.currentTimeMillis()
        lastSeenMap.forEach { (mac, lastSeen) ->
            val diff = now - lastSeen
            val newState = when {
                diff >= deadTimeoutMs -> SensorState.DEAD
                diff >= staleThresholdMs -> SensorState.WARNING
                else -> SensorState.ACTIVE
            }
            onStateChanged?.invoke(mac, newState)
        }
    }
}
