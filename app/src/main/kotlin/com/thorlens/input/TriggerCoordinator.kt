package com.thorlens.input

import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Manages cooldown and delay logic between button press and screenshot capture.
 *
 * Flow: button press → cooldown check → animation delay → capture callback
 */
class TriggerCoordinator(
    private val onCapture: () -> Unit
) {
    var cooldownMs: Long = 3000L
    var captureDelayMs: Long = 700L

    private val handler = Handler(Looper.getMainLooper())
    private var lastTriggerTimestamp: Long = 0L
    private var pendingCapture: Runnable? = null

    fun onTrigger() {
        val now = System.currentTimeMillis()
        val elapsed = now - lastTriggerTimestamp

        if (elapsed < cooldownMs) {
            Log.d(TAG, "Trigger ignored: within cooldown (${elapsed}ms < ${cooldownMs}ms)")
            return
        }

        // Cancel any pending capture from a previous trigger
        pendingCapture?.let { handler.removeCallbacks(it) }

        lastTriggerTimestamp = now
        Log.d(TAG, "Trigger accepted, scheduling capture in ${captureDelayMs}ms")

        val capture = Runnable {
            pendingCapture = null
            onCapture()
        }
        pendingCapture = capture
        handler.postDelayed(capture, captureDelayMs)
    }

    fun cancel() {
        pendingCapture?.let { handler.removeCallbacks(it) }
        pendingCapture = null
    }

    companion object {
        private const val TAG = "TriggerCoordinator"
    }
}
