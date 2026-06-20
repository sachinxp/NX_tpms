package com.example.treel_tpms.ble

import com.example.treel_tpms.data.datastore.PacketConfig
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PacketParser @Inject constructor() {

    // NOTE: Android's ScanRecord.manufacturerSpecificData strips the 2-byte
    // company ID (0x4C00), so the byte array is 2 bytes shorter than the
    // ESP32/Arduino getManufacturerData() view. Offsets here are relative to
    // the Android array: total 23 bytes, pressure @21, temp @22.
    private var currentConfig = PacketConfig(
        packetLength = 23,
        pressureByteOffset = 21,
        tempByteOffset = 22,
        pressureScaling = 1.0f,
        tempOffset = 110
    )

    fun updateConfig(config: PacketConfig) {
        currentConfig = config
    }

    /**
     * Parses manufacturer data bytes from a TREEL BLE packet.
     * Returns a Pair of (PressurePsi, TempC) or null if invalid.
     */
    fun parse(data: ByteArray?): Pair<Float, Int>? {
        if (data == null) return null

        val config = currentConfig
        val maxRequiredIndex = maxOf(config.pressureByteOffset, config.tempByteOffset)

        if (data.size < config.packetLength || data.size <= maxRequiredIndex) {
            return null
        }

        return try {
            val rawPressure = data[config.pressureByteOffset].toInt() and 0xFF
            val rawTemp = data[config.tempByteOffset].toInt() and 0xFF

            val pressurePsi = rawPressure * config.pressureScaling
            val tempC = rawTemp - config.tempOffset

            Pair(pressurePsi, tempC)
        } catch (e: Exception) {
            null
        }
    }
}
