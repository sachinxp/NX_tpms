package com.example.treel_tpms.data.backup

import com.example.treel_tpms.data.datastore.AlarmConfigStore
import com.example.treel_tpms.data.datastore.PacketConfig
import com.example.treel_tpms.data.datastore.PacketConfigStore
import com.example.treel_tpms.data.datastore.SettingsDataStore
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.repository.SensorConfigRepository
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Exports / imports all user configuration as one JSON document:
 *  sensors, alarm thresholds, timeouts, packet format and general settings. */
@Singleton
class ConfigBackupManager @Inject constructor(
    private val alarmStore: AlarmConfigStore,
    private val settingsStore: SettingsDataStore,
    private val packetStore: PacketConfigStore,
    private val sensorRepo: SensorConfigRepository
) {
    suspend fun export(): String {
        val alarm = alarmStore.config.first()
        val s = settingsStore.settingsFlow.first()
        val p = packetStore.config.first()
        val sensors = sensorRepo.getAllConfigs().first()

        return JSONObject().apply {
            put("app", "NX TPMS")
            put("version", 1)
            put("alarm", JSONObject().apply {
                put("pressureLow", alarm.pressureLow.toDouble())
                put("pressureHigh", alarm.pressureHigh.toDouble())
                put("tempHigh", alarm.tempHigh)
                put("snoozeMin", alarm.snoozeMin)
                put("alertDelaySec", alarm.alertDelaySec)
            })
            put("settings", JSONObject().apply {
                put("pressureUnit", s.pressureUnit)
                put("keepScreenOn", s.keepScreenOn)
                put("autoStart", s.autoStart)
                put("soundEnabled", s.soundEnabled)
                put("reduceAnimations", s.reduceAnimations)
                put("orientationMode", s.orientationMode)
                put("warningThresholdMin", s.warningThresholdMin)
                put("deadTimeoutMin", s.deadTimeoutMin)
                put("mutedSensors", JSONArray(s.mutedSensors.toList()))
            })
            put("packet", JSONObject().apply {
                put("packetLength", p.packetLength)
                put("pressureByteOffset", p.pressureByteOffset)
                put("tempByteOffset", p.tempByteOffset)
                put("pressureScaling", p.pressureScaling.toDouble())
                put("tempOffset", p.tempOffset)
            })
            put("sensors", JSONArray().apply {
                sensors.forEach {
                    put(JSONObject().apply {
                        put("mac", it.sensorMac)
                        put("name", it.displayName)
                        put("position", it.tyrePosition.name)
                    })
                }
            })
        }.toString(2)
    }

    /** Returns a short summary, e.g. "4 sensors, thresholds, timeouts, packet format". Throws on invalid file. */
    suspend fun import(text: String): String {
        val root = JSONObject(text)
        require(root.optString("app") == "NX TPMS") { "Not an NX TPMS configuration file" }
        val parts = mutableListOf<String>()

        root.optJSONObject("alarm")?.let { a ->
            alarmStore.updateThresholds(
                a.getDouble("pressureLow").toFloat(),
                a.getDouble("pressureHigh").toFloat(),
                a.getInt("tempHigh")
            )
            alarmStore.updateSnoozeMin(a.getInt("snoozeMin"))
            alarmStore.updateAlertDelaySec(a.getInt("alertDelaySec"))
            parts += "alarm values"
        }

        root.optJSONObject("settings")?.let { s ->
            settingsStore.updatePressureUnit(s.getString("pressureUnit"))
            settingsStore.setKeepScreenOn(s.getBoolean("keepScreenOn"))
            settingsStore.setAutoStart(s.getBoolean("autoStart"))
            settingsStore.setSoundEnabled(s.getBoolean("soundEnabled"))
            settingsStore.setReduceAnimations(s.getBoolean("reduceAnimations"))
            settingsStore.setOrientationMode(s.getString("orientationMode"))
            settingsStore.setWarningThreshold(s.getInt("warningThresholdMin"))
            settingsStore.setDeadTimeout(s.getInt("deadTimeoutMin"))
            val wanted = s.optJSONArray("mutedSensors")?.let { arr -> (0 until arr.length()).map { arr.getString(it) }.toSet() }
                ?: emptySet()
            val current = settingsStore.settingsFlow.first().mutedSensors
            (wanted - current).forEach { settingsStore.toggleSensorMuted(it) }
            (current - wanted).forEach { settingsStore.toggleSensorMuted(it) }
            parts += "settings and timeouts"
        }

        root.optJSONObject("packet")?.let { p ->
            packetStore.updateConfig(
                PacketConfig(
                    packetLength = p.getInt("packetLength"),
                    pressureByteOffset = p.getInt("pressureByteOffset"),
                    tempByteOffset = p.getInt("tempByteOffset"),
                    pressureScaling = p.getDouble("pressureScaling").toFloat(),
                    tempOffset = p.getInt("tempOffset")
                )
            )
            parts += "packet format"
        }

        root.optJSONArray("sensors")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it) }
            // Validate everything first so a bad file never leaves the sensor list half replaced.
            val parsed = list.map {
                Triple(it.getString("mac"), TyrePosition.valueOf(it.getString("position")), it.optString("name"))
            }
            sensorRepo.getAllConfigs().first().forEach { sensorRepo.deleteConfig(it.sensorMac) }
            parsed.forEach { (mac, pos, name) -> sensorRepo.saveConfig(mac, pos, name) }
            parts += "${parsed.size} sensors"
        }

        return parts.joinToString(", ").ifEmpty { "nothing found in file" }
    }
}
