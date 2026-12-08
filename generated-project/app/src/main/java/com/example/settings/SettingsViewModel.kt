package com.example.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AnalyzedAppRepository
import com.example.data.AsiSettingsState
import com.example.data.SettingsPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferences: SettingsPreferences,
    private val repository: AnalyzedAppRepository
) : ViewModel() {

    val settingsState: StateFlow<AsiSettingsState> = preferences.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AsiSettingsState()
    )

    fun setAutoSave(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoSave(enabled) }
    }

    fun setStrictZipValidation(enabled: Boolean) {
        viewModelScope.launch { preferences.setStrictZipValidation(enabled) }
    }

    fun setExtractIcons(enabled: Boolean) {
        viewModelScope.launch { preferences.setExtractIcons(enabled) }
    }

    fun setMaxBinaryReadMb(megabytes: Int) {
        viewModelScope.launch { preferences.setMaxBinaryReadMb(megabytes) }
    }

    fun clearAllRecords() {
        viewModelScope.launch { repository.clearAllRecords() }
    }

    class Factory(
        private val preferences: SettingsPreferences,
        private val repository: AnalyzedAppRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(preferences, repository) as T
        }
    }
}
