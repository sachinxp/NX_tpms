package com.example.treel_tpms.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.treel_tpms.data.db.entities.VehicleProfileEntity
import com.example.treel_tpms.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val profileRepository: ProfileRepository
) : ViewModel() {

    val allProfiles: StateFlow<List<VehicleProfileEntity>> = profileRepository.getAllProfiles()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeProfile: StateFlow<VehicleProfileEntity?> = profileRepository.getActiveProfile()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    fun addProfile(name: String) {
        viewModelScope.launch {
            profileRepository.addProfile(name)
        }
    }

    fun selectProfile(profileId: Int) {
        viewModelScope.launch {
            profileRepository.selectProfile(profileId)
        }
    }

    fun deleteProfile(profileId: Int) {
        viewModelScope.launch {
            profileRepository.deleteProfile(profileId)
        }
    }
}
