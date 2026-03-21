package com.thorlens.oled

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Produces tiny pixel offsets in a zig-zag cycle to prevent OLED burn-in.
 * Offsets are 1-2 density-independent pixels — imperceptible during use.
 */
class PixelShiftAnimator {

    private val offsets = listOf(
        Offset(0f, 0f),
        Offset(1f, 0f),
        Offset(2f, 1f),
        Offset(2f, 2f),
        Offset(1f, 2f),
        Offset(0f, 1f),
    )

    private var index = 0
    private val _offset = MutableStateFlow(Offset.Zero)
    val offset: StateFlow<Offset> = _offset.asStateFlow()

    fun advance() {
        index = (index + 1) % offsets.size
        _offset.value = offsets[index]
    }

    fun reset() {
        index = 0
        _offset.value = offsets[0]
    }
}
