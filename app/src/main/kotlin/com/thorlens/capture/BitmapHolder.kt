package com.thorlens.capture

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Singleton holding the most recent captured bitmap.
 *
 * Previous bitmaps are NOT manually recycled — Compose may still be rendering
 * them on a different frame. The GC will reclaim them once all references are
 * dropped. At one ~8 MB bitmap per manual trigger this is negligible pressure.
 */
object BitmapHolder {

    private val _bitmapFlow = MutableStateFlow<Bitmap?>(null)
    val bitmapFlow: StateFlow<Bitmap?> = _bitmapFlow.asStateFlow()

    private val _captureTimestamp = MutableStateFlow(0L)
    val captureTimestamp: StateFlow<Long> = _captureTimestamp.asStateFlow()

    fun update(newBitmap: Bitmap) {
        _bitmapFlow.value = newBitmap
        _captureTimestamp.value = System.currentTimeMillis()
    }

    fun clear() {
        _bitmapFlow.value = null
        _captureTimestamp.value = 0L
    }
}
