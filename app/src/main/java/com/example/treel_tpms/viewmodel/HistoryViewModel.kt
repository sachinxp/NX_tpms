package com.example.treel_tpms.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.treel_tpms.data.db.dao.SensorReadingDao
import com.example.treel_tpms.data.db.entities.SensorReadingEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val readingDao: SensorReadingDao
) : ViewModel() {

    private val _readings = MutableStateFlow<List<SensorReadingEntity>>(emptyList())
    val readings: StateFlow<List<SensorReadingEntity>> = _readings.asStateFlow()

    fun loadHistory(mac: String) {
        viewModelScope.launch {
            readingDao.getLatestReadings(mac).collect {
                _readings.value = it
            }
        }
    }

    fun loadAllHistory() {
        viewModelScope.launch {
            readingDao.getAllReadings().collect {
                _readings.value = it
            }
        }
    }
}
