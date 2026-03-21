package com.thorlens.capture

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Manages MediaProjection capture pipeline.
 * Creates a VirtualDisplay targeting an ImageReader, captures single frames on demand.
 *
 * A permanent OnImageAvailableListener continuously drains the ImageReader so the
 * BufferQueue never fills up and the compositor always pushes fresh frames.
 * When [captureOnce] is called, the very next frame is converted to a Bitmap
 * and published to [BitmapHolder] instead of being discarded.
 */
class CaptureManager(
    private val mediaProjection: MediaProjection
) {
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val handler = Handler(Looper.getMainLooper())

    private var isSetUp = false

    @Volatile
    private var captureRequested = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by system")
            // Don't call tearDown() here — it would recursively call mediaProjection.stop()
            // Just clean up our resources
            releaseResources()
        }
    }

    @Synchronized
    private fun releaseResources() {
        if (!isSetUp) return
        isSetUp = false
        captureRequested = false
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
    }

    fun setUp(width: Int = TOP_SCREEN_WIDTH, height: Int = TOP_SCREEN_HEIGHT, dpi: Int = TOP_SCREEN_DPI) {
        if (isSetUp) return

        mediaProjection.registerCallback(projectionCallback, handler)

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).also { reader ->
            // Continuously drain frames so the BufferQueue never fills up.
            // Without this, the producer (SurfaceFlinger) stops pushing after
            // the initial 2-3 frames and every capture returns a stale image
            // from service startup.
            reader.setOnImageAvailableListener({ r ->
                val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                if (captureRequested) {
                    captureRequested = false
                    processFrame(image)
                } else {
                    image.close()
                }
            }, handler)

            // AUTO_MIRROR mirrors the default (top) display content into our ImageReader.
            // The VirtualDisplay will appear in DisplayManager but is flagged PRIVATE,
            // so SecondaryDisplayManager filters it out when searching for the real
            // bottom screen.
            virtualDisplay = mediaProjection.createVirtualDisplay(
                "SifCapture",
                width,
                height,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
        }

        isSetUp = true
        Log.d(TAG, "Capture pipeline set up: ${width}x${height} @ ${dpi}dpi")
    }

    fun captureOnce() {
        if (imageReader == null) {
            Log.e(TAG, "ImageReader not initialized")
            return
        }
        captureRequested = true
        Log.d(TAG, "Capture requested, waiting for next frame")
    }

    private fun processFrame(image: Image) {
        try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val width = image.width
            val height = image.height
            val rowPadding = rowStride - pixelStride * width

            // Create bitmap accounting for row padding
            val bitmapWidth = width + rowPadding / pixelStride
            val rawBitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
            rawBitmap.copyPixelsFromBuffer(buffer)

            // Crop to exact dimensions if there was padding
            val finalBitmap = if (rowPadding > 0) {
                val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, width, height)
                rawBitmap.recycle()
                cropped
            } else {
                rawBitmap
            }

            BitmapHolder.update(finalBitmap)
            Log.d(TAG, "Captured frame: ${width}x${height}")
        } finally {
            image.close()
        }
    }

    fun tearDown() {
        releaseResources()
        try {
            mediaProjection.unregisterCallback(projectionCallback)
            mediaProjection.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping projection", e)
        }
        Log.d(TAG, "Capture pipeline torn down")
    }

    companion object {
        private const val TAG = "CaptureManager"
        const val TOP_SCREEN_WIDTH = 1080
        const val TOP_SCREEN_HEIGHT = 1920
        const val TOP_SCREEN_DPI = 420
    }
}
