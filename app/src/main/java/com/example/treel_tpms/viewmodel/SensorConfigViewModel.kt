package com.example.treel_tpms.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.treel_tpms.data.db.entities.SensorConfigEntity
import com.example.treel_tpms.data.model.TyrePosition
import com.example.treel_tpms.repository.SensorConfigRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SensorConfigViewModel @Inject constructor(
    private val configRepository: SensorConfigRepository
) : ViewModel() {

    val sensorConfigs: StateFlow<List<SensorConfigEntity>> = configRepository.getAllConfigs()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun saveSensorAssignment(mac: String, position: TyrePosition, name: String) {
        viewModelScope.launch {
            // Overwrite: if another sensor already occupies this position, unassign it first.
            sensorConfigs.value
                .firstOrNull { it.tyrePosition == position && it.sensorMac != mac }
                ?.let { configRepository.deleteConfig(it.sensorMac) }
            configRepository.saveConfig(mac, position, name)
        }
    }

    fun deleteSensor(mac: String) {
        viewModelScope.launch {
            configRepository.deleteConfig(mac)
        }
    }

    /**
     * Exchange (swap) the sensors assigned to two tyre positions — e.g. after a tyre
     * rotation. If one position is empty, the other sensor simply moves into it.
     */
    fun exchangePositions(a: TyrePosition, b: TyrePosition) {
        if (a == b) return
        viewModelScope.launch {
            val list = sensorConfigs.value
            val ca = list.firstOrNull { it.tyrePosition == a }
            val cb = list.firstOrNull { it.tyrePosition == b }
            if (ca == null && cb == null) return@launch
            ca?.let { configRepository.saveConfig(it.sensorMac, b, it.displayName) }
            cb?.let { configRepository.saveConfig(it.sensorMac, a, it.displayName) }
        }
    }
}
