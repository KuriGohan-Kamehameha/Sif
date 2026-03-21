package com.thorlens.display

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thorlens.capture.BitmapHolder
import com.thorlens.oled.BurnInProtection
import com.thorlens.service.CaptureSessionService
import com.thorlens.settings.ThorLensPreferences
import kotlinx.coroutines.flow.MutableStateFlow

// Fallback flows when BurnInProtection is not yet available
private val fallbackOffset = MutableStateFlow(Offset.Zero)
private val fallbackAlpha = MutableStateFlow(1f)
private val fallbackBool = MutableStateFlow(false)

/**
 * Compose UI displayed on the bottom screen via ThorPresentation.
 * Shows the captured bitmap with pinch-to-zoom, pan, and OLED protection overlays.
 */
@Composable
fun BottomScreenContent() {
    val bitmap by BitmapHolder.bitmapFlow.collectAsState()

    // OLED protection state — safe access with fallbacks
    val burnIn: BurnInProtection? = CaptureSessionService.currentBurnInProtection
    val pixelShiftOffset by (burnIn?.pixelShiftAnimator?.offset ?: fallbackOffset).collectAsState()
    val dimAlpha by (burnIn?.dimAlpha ?: fallbackAlpha).collectAsState()
    val isInverted by (burnIn?.isInverted ?: fallbackBool).collectAsState()
    val showStaleReminder by (burnIn?.showStaleReminder ?: fallbackBool).collectAsState()

    // Alignment from preferences
    val alignment by CaptureSessionService.currentAlignment.collectAsState()

    // Service state
    val isServiceRunning by CaptureSessionService.isRunning.collectAsState()

    // TapCap feedback state
    var showTapCapMessage by remember { mutableStateOf(false) }

    // Gesture state
    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        panOffset = if (scale <= 1.01f) Offset.Zero else panOffset + panChange
    }

    // Color inversion matrix
    val invertColorFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }

    val contentAlignment = when (alignment) {
        ThorLensPreferences.Alignment.TOP -> Alignment.TopCenter
        ThorLensPreferences.Alignment.CENTER -> Alignment.Center
        ThorLensPreferences.Alignment.BOTTOM -> Alignment.BottomCenter
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .transformable(state = transformState)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = 1f
                        panOffset = Offset.Zero
                    },
                    onTap = {
                        burnIn?.onUserInteraction()
                        if (isServiceRunning) {
                            CaptureSessionService.captureNow()
                        } else if (bitmap == null) {
                            showTapCapMessage = true
                        }
                    }
                )
            },
        contentAlignment = contentAlignment
    ) {
        val currentBitmap = bitmap
        if (currentBitmap != null) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = panOffset.x + pixelShiftOffset.x
                        translationY = panOffset.y + pixelShiftOffset.y
                        alpha = dimAlpha
                    },
                contentScale = ContentScale.Fit,
                colorFilter = if (isInverted) invertColorFilter else null
            )
        } else {
            Text(
                text = "Tap here to capture\nthe top screen",
                color = Color.Gray,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp)
            )
        }

        // TapCap: no image available message
        AnimatedVisibility(
            visible = showTapCapMessage,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            LaunchedEffect(Unit) {
                delay(2000L)
                showTapCapMessage = false
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No capture available\nStart the service first",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Stale image reminder overlay
        if (showStaleReminder && currentBitmap != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Image unchanged\nTap to refresh",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
