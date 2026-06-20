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
class PacketConfigStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("packet_config") }
    )

    companion object {
        val PACKET_LENGTH = intPreferencesKey("packet_length")
        val PRESSURE_OFFSET = intPreferencesKey("pressure_offset")
        val TEMP_OFFSET = intPreferencesKey("temp_offset")
        val PRESSURE_SCALING = floatPreferencesKey("pressure_scaling")
        val TEMP_SUBTRACTOR = intPreferencesKey("temp_subtract")
    }

    val config = dataStore.data.map { prefs ->
        PacketConfig(
            packetLength = prefs[PACKET_LENGTH] ?: 23,
            pressureByteOffset = prefs[PRESSURE_OFFSET] ?: 21,
            tempByteOffset = prefs[TEMP_OFFSET] ?: 22,
            pressureScaling = prefs[PRESSURE_SCALING] ?: 1.0f,
            tempOffset = prefs[TEMP_SUBTRACTOR] ?: 110
        )
    }

    suspend fun updateConfig(newConfig: PacketConfig) {
        dataStore.edit { prefs ->
            prefs[PACKET_LENGTH] = newConfig.packetLength
            prefs[PRESSURE_OFFSET] = newConfig.pressureByteOffset
            prefs[TEMP_OFFSET] = newConfig.tempByteOffset
            prefs[PRESSURE_SCALING] = newConfig.pressureScaling
            prefs[TEMP_SUBTRACTOR] = newConfig.tempOffset
        }
    }
}

data class PacketConfig(
    val packetLength: Int,
    val pressureByteOffset: Int,
    val tempByteOffset: Int,
    val pressureScaling: Float,
    val tempOffset: Int
)
