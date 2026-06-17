package com.example.treel_tpms.ble

import com.example.treel_tpms.data.model.TyrePosition

data class SensorReading(
    val sensorMac: String,
    val tyrePosition: TyrePosition,
    val pressurePsi: Float,
    val tempC: Int,
    val batteryPct: Int,
    val rssi: Int,
    val timestampMs: Long = System.currentTimeMillis()
)
