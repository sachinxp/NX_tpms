package com.example.treel_tpms.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("settings") }
    )

    companion object {
        val PRESSURE_UNIT = stringPreferencesKey("pressure_unit")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_START = booleanPreferencesKey("auto_start")
        val WARNING_THRESHOLD_MIN = intPreferencesKey("warning_threshold_min")
        val DEAD_TIMEOUT_MIN = intPreferencesKey("dead_timeout_min")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val REDUCE_ANIMATIONS = booleanPreferencesKey("reduce_animations")
        val MUTED_SENSORS = stringSetPreferencesKey("muted_sensors")
        val CAR_PHOTO_PATH = stringPreferencesKey("car_photo_path")
        val ORIENTATION_MODE = stringPreferencesKey("orientation_mode")
    }

    val settingsFlow = dataStore.data.map { prefs ->
        SettingsState(
            pressureUnit = prefs[PRESSURE_UNIT] ?: "PSI",
            keepScreenOn = prefs[KEEP_SCREEN_ON] ?: true,
            autoStart = prefs[AUTO_START] ?: true,
            warningThresholdMin = prefs[WARNING_THRESHOLD_MIN] ?: 7,
            deadTimeoutMin = prefs[DEAD_TIMEOUT_MIN] ?: 10,
            soundEnabled = prefs[SOUND_ENABLED] ?: true,
            reduceAnimations = prefs[REDUCE_ANIMATIONS] ?: false,
            mutedSensors = prefs[MUTED_SENSORS] ?: emptySet(),
            carPhotoPath = prefs[CAR_PHOTO_PATH],
            orientationMode = prefs[ORIENTATION_MODE] ?: "landscape"
        )
    }

    suspend fun updatePressureUnit(unit: String) {
        dataStore.edit { it[PRESSURE_UNIT] = unit }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setAutoStart(enabled: Boolean) {
        dataStore.edit { it[AUTO_START] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[SOUND_ENABLED] = enabled }
    }

    suspend fun setReduceAnimations(enabled: Boolean) {
        dataStore.edit { it[REDUCE_ANIMATIONS] = enabled }
    }
    
    suspend fun setWarningThreshold(minutes: Int) {
        dataStore.edit { it[WARNING_THRESHOLD_MIN] = minutes }
    }
    
    suspend fun setDeadTimeout(minutes: Int) {
        dataStore.edit { it[DEAD_TIMEOUT_MIN] = minutes }
    }

    suspend fun toggleSensorMuted(mac: String) {
        dataStore.edit { prefs ->
            val current = prefs[MUTED_SENSORS] ?: emptySet()
            prefs[MUTED_SENSORS] = if (mac in current) current - mac else current + mac
        }
    }

    suspend fun setCarPhotoPath(path: String?) {
        dataStore.edit { prefs ->
            if (path == null) prefs.remove(CAR_PHOTO_PATH) else prefs[CAR_PHOTO_PATH] = path
        }
    }

    suspend fun setOrientationMode(mode: String) {
        dataStore.edit { it[ORIENTATION_MODE] = mode }
    }
}

data class SettingsState(
    val pressureUnit: String,
    val keepScreenOn: Boolean,
    val autoStart: Boolean,
    val warningThresholdMin: Int,
    val deadTimeoutMin: Int,
    val soundEnabled: Boolean,
    val reduceAnimations: Boolean,
    val mutedSensors: Set<String> = emptySet(),
    val carPhotoPath: String? = null,
    val orientationMode: String = "landscape"
)
