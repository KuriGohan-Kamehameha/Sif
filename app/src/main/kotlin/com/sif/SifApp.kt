package com.sif

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SifApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerForegroundObserver()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    /**
     * Observes the process lifecycle to track whether any Activity is in the
     * foreground. The gear icon on the bottom screen is gated on this state
     * so it never appears while a game is covering the top screen.
     */
    private fun registerForegroundObserver() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                _isForeground.value = true
            }

            override fun onStop(owner: LifecycleOwner) {
                _isForeground.value = false
            }
        })
    }

    companion object {
        const val CHANNEL_ID = "sif_capture"

        private val _isForeground = MutableStateFlow(false)

        /** True when any Activity in this process is visible to the user. */
        val isForeground: StateFlow<Boolean> = _isForeground.asStateFlow()
    }
}
