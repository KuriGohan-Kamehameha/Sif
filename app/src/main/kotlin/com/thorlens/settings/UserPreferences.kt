package com.thorlens.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "thorlens_prefs")

object PreferenceKeys {
    val TRIGGER_KEYCODE = intPreferencesKey("trigger_keycode")
    val TRIGGER_SCAN_CODE = intPreferencesKey("trigger_scan_code")
    val COOLDOWN_MS = longPreferencesKey("cooldown_ms")
    val CAPTURE_DELAY_MS = longPreferencesKey("capture_delay_ms")
    val ALIGNMENT = stringPreferencesKey("alignment")
    val PIXEL_SHIFT_ENABLED = booleanPreferencesKey("pixel_shift")
    val AUTO_DIM_ENABLED = booleanPreferencesKey("auto_dim")
    val AUTO_DIM_MINUTES = intPreferencesKey("auto_dim_minutes")
    val INVERSION_ENABLED = booleanPreferencesKey("inversion_enabled")
    val INVERSION_INTERVAL_MIN = intPreferencesKey("inversion_interval")
    val STALE_REMINDER_MINUTES = intPreferencesKey("stale_reminder_minutes")
    val CONSUME_KEY_EVENT = booleanPreferencesKey("consume_key_event")
}

data class ThorLensPreferences(
    val triggerKeycode: Int = 108, // KEYCODE_BUTTON_START default
    val triggerScanCode: Int? = 0x13b,
    val cooldownMs: Long = 3000L,
    val captureDelayMs: Long = 700L,
    val alignment: Alignment = Alignment.TOP,
    val pixelShiftEnabled: Boolean = true,
    val autoDimEnabled: Boolean = true,
    val autoDimMinutes: Int = 5,
    val inversionEnabled: Boolean = false,
    val inversionIntervalMin: Int = 15,
    val staleReminderMinutes: Int = 30,
    val consumeKeyEvent: Boolean = false,
) {
    enum class Alignment { TOP, CENTER, BOTTOM }
}

class UserPreferencesRepository(private val context: Context) {

    val preferencesFlow: Flow<ThorLensPreferences> = context.dataStore.data.map { prefs ->
        ThorLensPreferences(
            triggerKeycode = prefs[PreferenceKeys.TRIGGER_KEYCODE] ?: 108,
            triggerScanCode = prefs[PreferenceKeys.TRIGGER_SCAN_CODE] ?: 0x13b,
            cooldownMs = prefs[PreferenceKeys.COOLDOWN_MS] ?: 3000L,
            captureDelayMs = prefs[PreferenceKeys.CAPTURE_DELAY_MS] ?: 700L,
            alignment = when (prefs[PreferenceKeys.ALIGNMENT]) {
                "center" -> ThorLensPreferences.Alignment.CENTER
                "bottom" -> ThorLensPreferences.Alignment.BOTTOM
                else -> ThorLensPreferences.Alignment.TOP
            },
            pixelShiftEnabled = prefs[PreferenceKeys.PIXEL_SHIFT_ENABLED] ?: true,
            autoDimEnabled = prefs[PreferenceKeys.AUTO_DIM_ENABLED] ?: true,
            autoDimMinutes = prefs[PreferenceKeys.AUTO_DIM_MINUTES] ?: 5,
            inversionEnabled = prefs[PreferenceKeys.INVERSION_ENABLED] ?: false,
            inversionIntervalMin = prefs[PreferenceKeys.INVERSION_INTERVAL_MIN] ?: 15,
            staleReminderMinutes = prefs[PreferenceKeys.STALE_REMINDER_MINUTES] ?: 30,
            consumeKeyEvent = prefs[PreferenceKeys.CONSUME_KEY_EVENT] ?: false,
        )
    }

    suspend fun updateTriggerButton(keycode: Int, scanCode: Int?) {
        context.dataStore.edit {
            it[PreferenceKeys.TRIGGER_KEYCODE] = keycode
            if (scanCode != null) {
                it[PreferenceKeys.TRIGGER_SCAN_CODE] = scanCode
            } else {
                it.remove(PreferenceKeys.TRIGGER_SCAN_CODE)
            }
        }
    }

    suspend fun updateCooldownMs(ms: Long) {
        context.dataStore.edit { it[PreferenceKeys.COOLDOWN_MS] = ms }
    }

    suspend fun updateCaptureDelayMs(ms: Long) {
        context.dataStore.edit { it[PreferenceKeys.CAPTURE_DELAY_MS] = ms }
    }

    suspend fun updateAlignment(alignment: ThorLensPreferences.Alignment) {
        context.dataStore.edit {
            it[PreferenceKeys.ALIGNMENT] = alignment.name.lowercase()
        }
    }

    suspend fun updatePixelShiftEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferenceKeys.PIXEL_SHIFT_ENABLED] = enabled }
    }

    suspend fun updateAutoDimEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferenceKeys.AUTO_DIM_ENABLED] = enabled }
    }

    suspend fun updateAutoDimMinutes(minutes: Int) {
        context.dataStore.edit { it[PreferenceKeys.AUTO_DIM_MINUTES] = minutes }
    }

    suspend fun updateInversionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferenceKeys.INVERSION_ENABLED] = enabled }
    }

    suspend fun updateInversionIntervalMin(minutes: Int) {
        context.dataStore.edit { it[PreferenceKeys.INVERSION_INTERVAL_MIN] = minutes }
    }

    suspend fun updateStaleReminderMinutes(minutes: Int) {
        context.dataStore.edit { it[PreferenceKeys.STALE_REMINDER_MINUTES] = minutes }
    }

    suspend fun updateConsumeKeyEvent(consume: Boolean) {
        context.dataStore.edit { it[PreferenceKeys.CONSUME_KEY_EVENT] = consume }
    }
}
