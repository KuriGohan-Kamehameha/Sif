package com.thorlens.oled

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.thorlens.capture.BitmapHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Orchestrates OLED burn-in protection strategies:
 * - Pixel shifting (tiny periodic offsets)
 * - Auto-dim after inactivity
 * - Periodic color inversion
 * - Stale image reminder
 */
class BurnInProtection {

    val pixelShiftAnimator = PixelShiftAnimator()

    // Configurable from preferences
    var pixelShiftEnabled = true
    var autoDimEnabled = true
    var autoDimMinutes = 5
    var inversionIntervalMin = 15
    var staleReminderMinutes = 30

    // Inversion needs special handling: schedule/cancel runnable on toggle
    var inversionEnabled: Boolean = false
        set(value) {
            val wasEnabled = field
            field = value
            if (isActive && value && !wasEnabled) {
                // Newly enabled — schedule the first inversion
                handler.postDelayed(inversionRunnable, inversionIntervalMin * 60_000L)
            } else if (!value && wasEnabled) {
                // Disabled — cancel pending and reset state
                handler.removeCallbacks(inversionRunnable)
                _isInverted.value = false
            }
        }

    // Observable state for UI
    private val _dimAlpha = MutableStateFlow(1f)
    val dimAlpha: StateFlow<Float> = _dimAlpha.asStateFlow()

    private val _isInverted = MutableStateFlow(false)
    val isInverted: StateFlow<Boolean> = _isInverted.asStateFlow()

    private val _showStaleReminder = MutableStateFlow(false)
    val showStaleReminder: StateFlow<Boolean> = _showStaleReminder.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private var isActive = false
    private var lastInteractionTimestamp = 0L

    // Pixel shift: runs every 60 seconds
    private val pixelShiftRunnable = object : Runnable {
        override fun run() {
            if (!isActive) return
            if (pixelShiftEnabled) {
                pixelShiftAnimator.advance()
            }
            handler.postDelayed(this, PIXEL_SHIFT_INTERVAL_MS)
        }
    }

    // Auto-dim check: runs every 30 seconds
    private val autoDimRunnable = object : Runnable {
        override fun run() {
            if (!isActive) return
            if (autoDimEnabled) {
                val now = System.currentTimeMillis()
                val lastActivity = maxOf(BitmapHolder.captureTimestamp.value, lastInteractionTimestamp)
                val elapsed = now - lastActivity
                val thresholdMs = autoDimMinutes * 60_000L
                _dimAlpha.value = if (elapsed > thresholdMs && BitmapHolder.bitmapFlow.value != null) 0.5f else 1f
            } else {
                _dimAlpha.value = 1f
            }
            handler.postDelayed(this, DIM_CHECK_INTERVAL_MS)
        }
    }

    // Color inversion toggle
    private val inversionRunnable = object : Runnable {
        override fun run() {
            if (!isActive || !inversionEnabled) return
            if (!_isInverted.value) {
                // Start inversion period
                _isInverted.value = true
                handler.postDelayed(this, INVERSION_DURATION_MS)
            } else {
                // End inversion period, schedule next
                _isInverted.value = false
                handler.postDelayed(this, inversionIntervalMin * 60_000L)
            }
        }
    }

    // Stale image reminder check
    private val staleReminderRunnable = object : Runnable {
        override fun run() {
            if (!isActive) return
            val elapsed = System.currentTimeMillis() - BitmapHolder.captureTimestamp.value
            val thresholdMs = staleReminderMinutes * 60_000L
            _showStaleReminder.value = elapsed > thresholdMs && BitmapHolder.bitmapFlow.value != null
            handler.postDelayed(this, STALE_CHECK_INTERVAL_MS)
        }
    }

    fun start() {
        isActive = true
        handler.postDelayed(pixelShiftRunnable, PIXEL_SHIFT_INTERVAL_MS)
        handler.postDelayed(autoDimRunnable, DIM_CHECK_INTERVAL_MS)
        if (inversionEnabled) {
            handler.postDelayed(inversionRunnable, inversionIntervalMin * 60_000L)
        }
        handler.postDelayed(staleReminderRunnable, STALE_CHECK_INTERVAL_MS)
        Log.d(TAG, "Burn-in protection started")
    }

    fun stop() {
        isActive = false
        handler.removeCallbacksAndMessages(null)
        _dimAlpha.value = 1f
        _isInverted.value = false
        _showStaleReminder.value = false
        pixelShiftAnimator.reset()
        Log.d(TAG, "Burn-in protection stopped")
    }

    fun onUserInteraction() {
        // Reset dim on touch and record timestamp so the timer doesn't immediately re-dim
        lastInteractionTimestamp = System.currentTimeMillis()
        _dimAlpha.value = 1f
    }

    companion object {
        private const val TAG = "BurnInProtection"
        private const val PIXEL_SHIFT_INTERVAL_MS = 60_000L
        private const val DIM_CHECK_INTERVAL_MS = 30_000L
        private const val INVERSION_DURATION_MS = 30_000L
        private const val STALE_CHECK_INTERVAL_MS = 60_000L
    }
}
