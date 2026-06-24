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
}
