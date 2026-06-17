package com.example.treel_tpms.trip

import com.example.treel_tpms.ble.SensorReading
import com.example.treel_tpms.data.db.dao.TripDao
import com.example.treel_tpms.data.db.entities.TripEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TripDetector @Inject constructor(
    private val tripDao: TripDao
) {
    private val detectorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var currentTrip: TripEntity? = null
    
    // A trip ends after 10 minutes of no activity
    private var lastActivityTime = 0L
    private val TRIP_IDLE_TIMEOUT = 10 * 60 * 1000L

    fun onReadingReceived(reading: SensorReading) {
        val now = System.currentTimeMillis()
        if (currentTrip == null || (now - lastActivityTime > TRIP_IDLE_TIMEOUT)) {
            if (currentTrip != null) endTrip()
            startNewTrip()
        }
        lastActivityTime = now
        updateTripStats(reading)
    }

    private fun startNewTrip() {
        currentTrip = TripEntity(
            startMs = System.currentTimeMillis()
        )
        detectorScope.launch {
            currentTrip?.let { tripDao.insertTrip(it) }
        }
    }

    private fun updateTripStats(reading: SensorReading) {
        currentTrip = currentTrip?.let { trip ->
            trip.copy(
                maxTemp = maxOf(trip.maxTemp, reading.tempC),
                minPressure = if (trip.minPressure == 0f) reading.pressurePsi else minOf(trip.minPressure, reading.pressurePsi),
                maxPressure = maxOf(trip.maxPressure, reading.pressurePsi)
            )
        }
        // Periodically update the active trip in DB
        detectorScope.launch {
            currentTrip?.let { tripDao.insertTrip(it) }
        }
    }

    fun endTrip() {
        currentTrip?.let { trip ->
            val finalTrip = trip.copy(endMs = System.currentTimeMillis())
            detectorScope.launch {
                tripDao.insertTrip(finalTrip)
            }
            currentTrip = null
        }
    }
}
