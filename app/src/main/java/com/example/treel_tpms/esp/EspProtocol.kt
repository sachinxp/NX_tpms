package com.example.treel_tpms.esp

import java.util.Locale

/**
 * Serial protocol between the app and the ESP32 BLE adapter (see esp32_adapter/NxTpmsEsp32/nx_protocol.h).
 * Pure Kotlin (no Android classes) so it is unit-testable on the JVM.
 *
 *   frame = '$' + body + '*' + 2 hex digits (XOR of the body bytes) + '\n'
 */
object NxProtocol {
    const val VERSION = 1
    const val DEVICE_ID = "NXTPMS-ESP32"

    fun checksum(body: String): Int {
        var c = 0
        for (b in body.toByteArray(Charsets.US_ASCII)) c = c xor (b.toInt() and 0xFF)
        return c
    }

    fun frame(body: String): String =
        "\$" + body + "*" + String.format(Locale.US, "%02X", checksum(body)) + "\n"

    /** @return the fields of a valid frame (first field is always "NX"), or null for garbage / bad checksum. */
    fun unframe(line: String): List<String>? {
        val s = line.trim()
        if (s.length < 5 || s[0] != '$' || s[s.length - 3] != '*') return null
        val cs = s.substring(s.length - 2).toIntOrNull(16) ?: return null
        val body = s.substring(1, s.length - 3)
        if (checksum(body) != cs) return null
        val f = body.split(',')
        return if (f.isNotEmpty() && f[0] == "NX") f else null
    }

    fun hello(): String = frame("NX,HELLO,$VERSION")

    fun config(cfg: EspConfig): String =
        frame("NX,CFG,${cfg.mode},${cfg.throttleMs},${cfg.minLen},${cfg.macs.joinToString(";") { it.uppercase(Locale.US) }}")

    /** NX,ADV,<mac>,<rssi>,<companyIdHex4>,<name>,<payloadHex> */
    fun parseAdv(f: List<String>): EspAdv? {
        if (f.size < 7 || f[1] != "ADV") return null
        val rssi = f[3].toIntOrNull() ?: return null
        val cid = f[4].toIntOrNull(16) ?: return null
        val payload = hexToBytes(f[6]) ?: return null
        return EspAdv(f[2].uppercase(Locale.US), rssi, cid, f[5], payload)
    }

    fun hexToBytes(s: String): ByteArray? {
        if (s.length % 2 != 0) return null
        val out = ByteArray(s.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(s[i * 2], 16)
            val lo = Character.digit(s[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}

/** One advertisement forwarded by the ESP32. [payload] = manufacturer data WITHOUT the 2-byte company id
 *  (identical to what Android's ScanRecord.manufacturerSpecificData.valueAt(0) returns). */
class EspAdv(
    val mac: String,
    val rssi: Int,
    val companyId: Int,
    val name: String,
    val payload: ByteArray
)

/** mode 'F' = forward only [macs]; 'D' = discover (forward every device with >= [minLen] bytes of
 *  manufacturer data, minLen -1 = every device). */
data class EspConfig(val mode: Char, val throttleMs: Int, val minLen: Int, val macs: List<String>)

/** Device seen during discovery (scan screen). */
data class EspDevice(
    val mac: String,
    val name: String,
    val rssi: Int,
    val companyId: Int,
    val payload: ByteArray,
    val lastSeenMs: Long
)
