package com.example.treel_tpms.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.treel_tpms.data.backup.ConfigBackupManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ConfigBackupViewModel @Inject constructor(
    private val manager: ConfigBackupManager
) : ViewModel() {

    fun export(onDone: (Result<String>) -> Unit) {
        viewModelScope.launch { onDone(runCatching { manager.export() }) }
    }

    fun import(text: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch { onDone(runCatching { manager.import(text) }) }
    }
}
