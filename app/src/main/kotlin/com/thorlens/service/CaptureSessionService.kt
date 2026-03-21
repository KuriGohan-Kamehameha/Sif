package com.thorlens.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.thorlens.MainActivity
import com.thorlens.R
import com.thorlens.ThorLensApp
import com.thorlens.capture.BitmapHolder
import com.thorlens.capture.CaptureManager
import com.thorlens.display.SecondaryDisplayManager
import com.thorlens.input.GamepadInputMonitor
import com.thorlens.input.TriggerCoordinator
import com.thorlens.oled.BurnInProtection
import com.thorlens.settings.ThorLensPreferences
import com.thorlens.settings.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service that holds the MediaProjection session alive
 * and coordinates the capture pipeline.
 */
class CaptureSessionService : LifecycleService() {

    private var captureManager: CaptureManager? = null
    private var secondaryDisplayManager: SecondaryDisplayManager? = null
    private var triggerCoordinator: TriggerCoordinator? = null
    private var gamepadMonitor: GamepadInputMonitor? = null
    private var burnInProtection: BurnInProtection? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        Log.d(TAG, "Service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        when (intent?.action) {
            ACTION_STOP -> {
                stopSession()
                return START_NOT_STICKY
            }
        }

        // RESULT_OK == -1 in Android, so we can't use -1 as a sentinel.
        // Instead check for the key's presence.
        val resultCode = if (intent?.hasExtra(EXTRA_RESULT_CODE) == true) {
            intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        } else {
            null
        }
        @Suppress("DEPRECATION")
        val resultData = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)

        if (resultCode == null || resultData == null) {
            Log.e(TAG, "Invalid MediaProjection result (resultCode=$resultCode, data=$resultData)")
            // Must still call startForeground before stopping to avoid crash
            startForeground(NOTIFICATION_ID, buildNotification())
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification())

        // Guard against double-start (e.g. permission activity re-launching)
        if (_isRunning.value) {
            Log.w(TAG, "Session already running, ignoring duplicate start")
            return START_NOT_STICKY
        }

        startSession(resultCode, resultData)

        return START_NOT_STICKY
    }

    private fun startSession(resultCode: Int, resultData: Intent) {
        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = projectionManager.getMediaProjection(resultCode, resultData)

        if (projection == null) {
            Log.e(TAG, "Failed to get MediaProjection")
            stopSelf()
            return
        }

        // Initialize BurnInProtection BEFORE showing the Presentation so that
        // BottomScreenContent can observe the real state flows on first composition
        // instead of falling back to static no-op flows.
        val burnIn = BurnInProtection()
        burnIn.start()
        burnInProtection = burnIn

        // Start the Presentation on the real bottom screen BEFORE creating the
        // VirtualDisplay for capture. This ensures SecondaryDisplayManager finds
        // the physical display and doesn't accidentally latch onto the capture
        // VirtualDisplay.
        val displayMgr = SecondaryDisplayManager(this)
        displayMgr.start()
        secondaryDisplayManager = displayMgr

        val capture = CaptureManager(projection)
        capture.setUp()
        captureManager = capture

        val trigger = TriggerCoordinator(onCapture = { capture.captureOnce() })
        triggerCoordinator = trigger

        // Use direct gamepad polling instead of AccessibilityService.
        // The AYN Thor firmware disables the accessibility InputFilter,
        // so onKeyEvent() never receives gamepad button presses.
        val gamepad = GamepadInputMonitor(onTrigger = { trigger.onTrigger() })
        gamepad.start()
        gamepadMonitor = gamepad

        // Observe preferences for live updates
        val repo = UserPreferencesRepository(applicationContext)
        lifecycleScope.launch {
            repo.preferencesFlow.collectLatest { prefs ->
                trigger.cooldownMs = prefs.cooldownMs
                trigger.captureDelayMs = prefs.captureDelayMs
                gamepad.triggerKeycode = prefs.triggerKeycode
                gamepad.triggerScanCode = prefs.triggerScanCode
                burnIn.pixelShiftEnabled = prefs.pixelShiftEnabled
                burnIn.autoDimEnabled = prefs.autoDimEnabled
                burnIn.autoDimMinutes = prefs.autoDimMinutes
                burnIn.inversionEnabled = prefs.inversionEnabled
                burnIn.inversionIntervalMin = prefs.inversionIntervalMin
                burnIn.staleReminderMinutes = prefs.staleReminderMinutes
                _currentAlignment.value = prefs.alignment
            }
        }

        _isRunning.value = true
        Log.d(TAG, "Session started")
    }

    private fun stopSession() {
        gamepadMonitor?.stop()
        gamepadMonitor = null

        triggerCoordinator?.cancel()
        triggerCoordinator = null

        burnInProtection?.stop()
        burnInProtection = null

        secondaryDisplayManager?.stop()
        secondaryDisplayManager = null

        captureManager?.tearDown()
        captureManager = null

        BitmapHolder.clear()

        _isRunning.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        Log.d(TAG, "Session stopped")
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, CaptureSessionService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, ThorLensApp.CHANNEL_ID)
            .setContentTitle("Sif")
            .setContentText("Capture session active")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    override fun onDestroy() {
        stopSession()
        instance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "CaptureSession"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "com.thorlens.STOP"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"

        @Volatile
        private var instance: CaptureSessionService? = null

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _currentAlignment = MutableStateFlow(ThorLensPreferences.Alignment.TOP)
        val currentAlignment: StateFlow<ThorLensPreferences.Alignment> = _currentAlignment.asStateFlow()

        val currentBurnInProtection: BurnInProtection? get() = instance?.burnInProtection

        fun start(context: Context, resultCode: Int, resultData: Intent) {
            val intent = Intent(context, CaptureSessionService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, CaptureSessionService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun onTriggerEvent() {
            instance?.triggerCoordinator?.onTrigger()
        }

        /** TapCap: immediate capture bypassing cooldown and delay. */
        fun captureNow() {
            instance?.captureManager?.captureOnce()
        }
    }
}
