package com.thorlens.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = UserPreferencesRepository(application)

    val preferences: StateFlow<ThorLensPreferences> = repository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThorLensPreferences())

    fun setTriggerButton(keycode: Int, scanCode: Int?) {
        viewModelScope.launch { repository.updateTriggerButton(keycode, scanCode) }
    }

    fun setCooldownMs(ms: Long) {
        viewModelScope.launch { repository.updateCooldownMs(ms) }
    }

    fun setCaptureDelayMs(ms: Long) {
        viewModelScope.launch { repository.updateCaptureDelayMs(ms) }
    }

    fun setAlignment(alignment: ThorLensPreferences.Alignment) {
        viewModelScope.launch { repository.updateAlignment(alignment) }
    }

    fun setPixelShiftEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updatePixelShiftEnabled(enabled) }
    }

    fun setAutoDimEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateAutoDimEnabled(enabled) }
    }

    fun setAutoDimMinutes(minutes: Int) {
        viewModelScope.launch { repository.updateAutoDimMinutes(minutes) }
    }

    fun setInversionEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateInversionEnabled(enabled) }
    }

    fun setInversionIntervalMin(minutes: Int) {
        viewModelScope.launch { repository.updateInversionIntervalMin(minutes) }
    }

    fun setStaleReminderMinutes(minutes: Int) {
        viewModelScope.launch { repository.updateStaleReminderMinutes(minutes) }
    }

    fun setConsumeKeyEvent(consume: Boolean) {
        viewModelScope.launch { repository.updateConsumeKeyEvent(consume) }
    }
}
