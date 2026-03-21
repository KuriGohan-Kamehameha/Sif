package com.thorlens.input

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads raw input events from the gamepad device file (/dev/input/event*)
 * to detect trigger button presses.
 *
 * This bypasses AccessibilityService.onKeyEvent() which is disabled on the
 * AYN Thor firmware (InputFilterEnabled=false), and works without any hidden
 * API reflection.
 *
 * Each Linux input_event on 64-bit ARM is 24 bytes:
 *   uint64_t sec, uint64_t usec, uint16_t type, uint16_t code, int32_t value
 */
class GamepadInputMonitor(
    private val onTrigger: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val readerThreads = mutableMapOf<String, Thread>()
    @Volatile private var running = false

    var triggerKeycode: Int = KeyEvent.KEYCODE_BUTTON_START
    @Volatile var triggerScanCode: Int? = defaultScanCodeFor(KeyEvent.KEYCODE_BUTTON_START)

    fun start() {
        if (running) return

        val devicePaths = findCandidateDevicePaths()
        if (devicePaths.isEmpty()) {
            Log.e(TAG, "No input event devices found")
            return
        }

        running = true

        devicePaths.forEach { devicePath ->
            val reader = Thread({
                readInputEvents(devicePath)
            }, "InputReader-${devicePath.substringAfterLast('/')}" ).apply {
                isDaemon = true
                start()
            }
            readerThreads[devicePath] = reader
        }
        Log.d(TAG, "Started input event readers on ${devicePaths.joinToString()}")
    }

    fun stop() {
        running = false
        readerThreads.values.forEach { it.interrupt() }
        readerThreads.clear()
        Log.d(TAG, "Stopped input event reader")
    }

    private fun readInputEvents(devicePath: String) {
        try {
            FileInputStream(devicePath).use { fis ->
                Log.d(TAG, "Opened $devicePath for reading")
                val buf = ByteArray(INPUT_EVENT_SIZE)
                val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)

                while (running) {
                    // Blocking read — will wake up on each input event
                    var bytesRead = 0
                    while (bytesRead < INPUT_EVENT_SIZE) {
                        val n = fis.read(buf, bytesRead, INPUT_EVENT_SIZE - bytesRead)
                        if (n < 0) {
                            Log.d(TAG, "EOF on input device")
                            return
                        }
                        bytesRead += n
                    }

                    bb.rewind()
                    bb.getLong() // tv_sec (skip)
                    bb.getLong() // tv_usec (skip)
                    val type = bb.getShort().toInt() and 0xFFFF
                    val code = bb.getShort().toInt() and 0xFFFF
                    val value = bb.getInt()

                    // EV_KEY = 1, value 1 = press, value 0 = release
                    if (type == EV_KEY && value == 1 && shouldTrigger(code)) {
                        Log.d(
                            TAG,
                            "Trigger press detected on $devicePath: scanCode=0x${code.toString(16)} " +
                                "(keycode=$triggerKeycode, configuredScan=${formatScanCode(triggerScanCode)})"
                        )
                        mainHandler.post { onTrigger() }
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission denied reading $devicePath: $e")
        } catch (e: java.io.FileNotFoundException) {
            Log.e(TAG, "Device not found: $devicePath: $e")
        } catch (e: java.io.IOException) {
            if (running) {
                Log.e(TAG, "IO error reading input events: $e")
            }
        } catch (e: InterruptedException) {
            Log.d(TAG, "Reader thread interrupted")
        }
    }

    private fun shouldTrigger(scanCode: Int): Boolean {
        val configuredScanCode = triggerScanCode
        if (configuredScanCode != null && configuredScanCode > 0) {
            return scanCode == configuredScanCode
        }

        val fallbackScanCode = defaultScanCodeFor(triggerKeycode)
        return fallbackScanCode != null && scanCode == fallbackScanCode
    }

    /**
     * Find all /dev/input/eventN paths exposed by the device so global trigger
     * matching does not depend on which app currently owns input focus.
     */
    private fun findCandidateDevicePaths(): List<String> {
        try {
            val devicesContent = java.io.File("/proc/bus/input/devices").readText()
            val paths = Regex("\\bevent(\\d+)\\b")
                .findAll(devicesContent)
                .map { "/dev/input/${it.value}" }
                .distinct()
                .toList()

            if (paths.isNotEmpty()) {
                Log.d(TAG, "Found candidate input devices: ${paths.joinToString()}")
                return paths
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse /proc/bus/input/devices: $e")
        }

        return FALLBACK_DEVICE_PATHS
    }

    companion object {
        private const val TAG = "GamepadInput"
        private const val EV_KEY = 1
        // 64-bit ARM: struct input_event = 8+8+2+2+4 = 24 bytes
        private const val INPUT_EVENT_SIZE = 24

        private val KEYCODE_TO_SCAN_CODE = mapOf(
            KeyEvent.KEYCODE_BUTTON_START to 0x13b,
            KeyEvent.KEYCODE_BUTTON_SELECT to 0x13a,
            KeyEvent.KEYCODE_BUTTON_A to 0x130,
            KeyEvent.KEYCODE_BUTTON_B to 0x131,
            KeyEvent.KEYCODE_BUTTON_X to 0x133,
            KeyEvent.KEYCODE_BUTTON_Y to 0x134,
            KeyEvent.KEYCODE_BUTTON_L1 to 0x136,
            KeyEvent.KEYCODE_BUTTON_R1 to 0x137,
            KeyEvent.KEYCODE_BUTTON_L2 to 0x138,
            KeyEvent.KEYCODE_BUTTON_R2 to 0x139,
            KeyEvent.KEYCODE_BUTTON_THUMBL to 0x13d,
            KeyEvent.KEYCODE_BUTTON_THUMBR to 0x13e,
            KeyEvent.KEYCODE_BUTTON_MODE to 0x13c
        )

        private val FALLBACK_DEVICE_PATHS = listOf(
            "/dev/input/event9"
        )

        fun defaultScanCodeFor(keycode: Int): Int? = KEYCODE_TO_SCAN_CODE[keycode]

        private fun formatScanCode(scanCode: Int?): String = if (scanCode != null && scanCode > 0) {
            "0x${scanCode.toString(16)}"
        } else {
            "unset"
        }
    }
}
