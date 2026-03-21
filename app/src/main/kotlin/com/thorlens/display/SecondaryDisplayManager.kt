package com.thorlens.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.util.Log
import android.view.Display

/**
 * Detects the physical bottom (secondary) display and manages the Presentation lifecycle.
 * Filters out VirtualDisplays created by MediaProjection to avoid feedback loops.
 */
class SecondaryDisplayManager(private val context: Context) {

    private val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private var presentation: ThorPresentation? = null
    private var currentDisplayId: Int = -1

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            Log.d(TAG, "Display added: $displayId")
            tryShowPresentation()
        }

        override fun onDisplayRemoved(displayId: Int) {
            Log.d(TAG, "Display removed: $displayId")
            if (displayId == currentDisplayId) {
                dismissPresentation()
            }
        }

        override fun onDisplayChanged(displayId: Int) {
            // No-op
        }
    }

    fun start() {
        displayManager.registerDisplayListener(displayListener, null)
        tryShowPresentation()
    }

    fun stop() {
        displayManager.unregisterDisplayListener(displayListener)
        dismissPresentation()
    }

    private fun tryShowPresentation() {
        if (presentation != null) return

        val bottomDisplay = findBottomScreen() ?: run {
            Log.d(TAG, "No physical secondary display found")
            return
        }

        Log.d(TAG, "Showing presentation on display ${bottomDisplay.displayId} (${bottomDisplay.name})")
        currentDisplayId = bottomDisplay.displayId

        val displayContext = context.createDisplayContext(bottomDisplay)
        presentation = ThorPresentation(displayContext, bottomDisplay).also {
            it.show()
        }
    }

    private fun dismissPresentation() {
        presentation?.dismiss()
        presentation = null
        currentDisplayId = -1
    }

    /**
     * Finds the real physical bottom screen by filtering for:
     * - Not the default display (display 0 = top screen)
     * - Is a built-in/INTERNAL display (not VIRTUAL)
     * - Has the presentation flag
     *
     * On the AYN Thor, this is display 4, named "Screen-2", 1080x1240.
     */
    private fun findBottomScreen(): Display? {
        val candidates = displayManager.displays.filter { display ->
            display.displayId != Display.DEFAULT_DISPLAY
        }

        Log.d(TAG, "Found ${candidates.size} non-default displays:")
        candidates.forEach { display ->
            Log.d(TAG, "  id=${display.displayId}, name=${display.name}, " +
                    "flags=0x${display.flags.toString(16)}, " +
                    "isValid=${display.isValid}")
        }

        // Prefer a display with FLAG_PRESENTATION that is NOT a virtual display.
        // Virtual displays created by MediaProjection have FLAG_PRIVATE (0x8).
        // The real bottom screen has FLAG_PRESENTATION (0x2) and FLAG_SECURE (0x4).
        return candidates.firstOrNull { display ->
            val hasPresentation = (display.flags and Display.FLAG_PRESENTATION) != 0
            val isPrivate = (display.flags and Display.FLAG_PRIVATE) != 0
            hasPresentation && !isPrivate
        } ?: candidates.firstOrNull { display ->
            // Fallback: any non-private, non-default display
            val isPrivate = (display.flags and Display.FLAG_PRIVATE) != 0
            !isPrivate
        }
    }

    companion object {
        private const val TAG = "SecondaryDisplay"
    }
}
