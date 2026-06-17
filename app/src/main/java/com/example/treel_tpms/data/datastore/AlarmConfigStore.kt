package com.example.treel_tpms.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmConfigStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("alarm_config") }
    )

    companion object {
        private val PRESSURE_LOW = floatPreferencesKey("pressure_low")
        private val PRESSURE_HIGH = floatPreferencesKey("pressure_high")
        private val TEMP_HIGH = intPreferencesKey("temp_high")
        private val SNOOZE_MIN = intPreferencesKey("snooze_min")
        private val ALERT_DELAY_SEC = intPreferencesKey("alert_delay_sec")
    }

    val config = dataStore.data.map { prefs ->
        AlarmConfig(
            pressureLow = prefs[PRESSURE_LOW] ?: 25f,
            pressureHigh = prefs[PRESSURE_HIGH] ?: 45f,
            tempHigh = prefs[TEMP_HIGH] ?: 80,
            snoozeMin = prefs[SNOOZE_MIN] ?: 5,
            alertDelaySec = prefs[ALERT_DELAY_SEC] ?: 0
        )
    }

    suspend fun updateThresholds(low: Float, high: Float, temp: Int) {
        dataStore.edit {
            it[PRESSURE_LOW] = low
            it[PRESSURE_HIGH] = high
            it[TEMP_HIGH] = temp
        }
    }

    suspend fun updateSnoozeMin(min: Int) {
        dataStore.edit { it[SNOOZE_MIN] = min }
    }

    suspend fun updateAlertDelaySec(sec: Int) {
        dataStore.edit { it[ALERT_DELAY_SEC] = sec }
    }
}

data class AlarmConfig(
    val pressureLow: Float,
    val pressureHigh: Float,
    val tempHigh: Int,
    val snoozeMin: Int,
    val alertDelaySec: Int
)
