package com.example.treel_tpms.update

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val manager: UpdateManager
) : ViewModel() {
    val state: StateFlow<UpdateManager.State> = manager.state
    val currentVersionName: String get() = manager.currentVersionName
    fun check(force: Boolean = false) = manager.check(force)
    fun install() = manager.install()
}
