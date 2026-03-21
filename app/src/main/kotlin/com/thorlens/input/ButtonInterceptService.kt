package com.thorlens.input

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.thorlens.service.CaptureSessionService
import com.thorlens.settings.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * AccessibilityService that intercepts hardware key events globally.
 * When the configured trigger button is pressed, it notifies the CaptureSessionService.
 */
class ButtonInterceptService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Cached from DataStore for zero-latency key event handling
    private var triggerKeycode: Int = 108 // KEYCODE_BUTTON_START
    private var consumeKeyEvent: Boolean = false

    override fun onServiceConnected() {
        super.onServiceConnected()

        // Programmatically ensure key event filtering is enabled.
        // This supplements the XML config which may not be applied on all devices.
        serviceInfo = serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        }
        Log.d(TAG, "ButtonInterceptService connected, flags=0x${serviceInfo.flags.toString(16)}")

        val repo = UserPreferencesRepository(applicationContext)
        scope.launch {
            repo.preferencesFlow.collectLatest { prefs ->
                triggerKeycode = prefs.triggerKeycode
                consumeKeyEvent = prefs.consumeKeyEvent
                Log.d(TAG, "Preferences updated: keycode=$triggerKeycode, consume=$consumeKeyEvent")
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            Log.d(TAG, "Key DOWN: keyCode=${event.keyCode} (${KeyEvent.keyCodeToString(event.keyCode)}), looking for $triggerKeycode")
            if (event.keyCode == triggerKeycode) {
                Log.d(TAG, "TRIGGER MATCH! Firing capture.")
                CaptureSessionService.onTriggerEvent()
                return consumeKeyEvent
            }
        }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not used — we only need key event filtering
    }

    override fun onInterrupt() {
        Log.d(TAG, "ButtonInterceptService interrupted")
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ButtonIntercept"
    }
}
