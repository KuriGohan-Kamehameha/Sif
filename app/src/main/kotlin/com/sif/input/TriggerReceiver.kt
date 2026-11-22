package com.sif.input

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.sif.service.CaptureSessionService

/**
 * Receives trigger broadcasts from the ADB shell gamepad daemon.
 *
 * The daemon (started via adb shell) reads raw gamepad input events
 * and sends: am broadcast -a com.sif.TRIGGER -p com.sif
 */
class TriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TRIGGER) {
            Log.d(TAG, "Trigger broadcast received")
            CaptureSessionService.onTriggerEvent()
        }
    }

    companion object {
        private const val TAG = "TriggerReceiver"
        const val ACTION_TRIGGER = "com.sif.TRIGGER"
    }
}
