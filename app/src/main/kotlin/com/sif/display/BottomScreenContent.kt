package com.sif.display

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sif.SifApp
import com.sif.capture.BitmapHolder
import com.sif.oled.BurnInProtection
import com.sif.service.CaptureSessionService
import com.sif.settings.SettingsScreen
import com.sif.settings.SifPreferences
import com.sif.ui.theme.SifTheme
import kotlinx.coroutines.flow.MutableStateFlow

// Fallback flows when BurnInProtection is not yet available
private val fallbackOffset = MutableStateFlow(Offset.Zero)
private val fallbackAlpha = MutableStateFlow(1f)
private val fallbackBool = MutableStateFlow(false)

/** Gear icon auto-hide timeout in milliseconds. */
private const val GEAR_AUTO_HIDE_MS = 5000L

/**
 * Compose UI displayed on the bottom screen via ThorPresentation.
 * Shows the captured bitmap with pinch-to-zoom, pan, OLED protection overlays,
 * a foreground-only gear icon for settings access, and a slide-in settings panel.
 */
@Composable
fun BottomScreenContent() {
    val bitmap by BitmapHolder.bitmapFlow.collectAsState()

    // OLED protection state with safe fallbacks
    val burnIn: BurnInProtection? = CaptureSessionService.currentBurnInProtection
    val pixelShiftOffset by (burnIn?.pixelShiftAnimator?.offset ?: fallbackOffset).collectAsState()
    val dimAlpha by (burnIn?.dimAlpha ?: fallbackAlpha).collectAsState()
    val isInverted by (burnIn?.isInverted ?: fallbackBool).collectAsState()
    val showStaleReminder by (burnIn?.showStaleReminder ?: fallbackBool).collectAsState()

    // Alignment from preferences
    val alignment by CaptureSessionService.currentAlignment.collectAsState()

    // Service state
    val isServiceRunning by CaptureSessionService.isRunning.collectAsState()

    // Foreground state drives gear icon visibility
    val isForeground by SifApp.isForeground.collectAsState()

    // Settings panel open/closed state
    var isSettingsOpen by remember { mutableStateOf(false) }

    // Gear icon visibility with auto-hide timer
    var showGear by remember { mutableStateOf(true) }

    // Reset auto-hide timer when foreground state changes
    LaunchedEffect(isForeground) {
        if (isForeground) {
            showGear = true
            delay(GEAR_AUTO_HIDE_MS)
            if (!isSettingsOpen) {
                showGear = false
            }
        }
    }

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
        SifPreferences.Alignment.TOP -> Alignment.TopCenter
        SifPreferences.Alignment.CENTER -> Alignment.Center
        SifPreferences.Alignment.BOTTOM -> Alignment.BottomCenter
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Main capture display layer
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

        // Gear icon — only visible when the app process is in the foreground.
        // Auto-hides after GEAR_AUTO_HIDE_MS to avoid OLED burn-in and to
        // stay out of the way during normal use.
        AnimatedVisibility(
            visible = isForeground && showGear && !isSettingsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Box(
                modifier = Modifier
                    .padding(12.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable { isSettingsOpen = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = rememberGearPainter(),
                    contentDescription = "Settings",
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Settings panel — slides in from the right edge
        AnimatedVisibility(
            visible = isSettingsOpen,
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it })
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
            ) {
                SifTheme {
                    SettingsScreen(onClose = { isSettingsOpen = false })
                }
            }
        }
    }
}

/**
 * Builds a simple gear/cog vector icon at compose time.
 * Avoids a drawable resource so the icon is self-contained and resolution-independent.
 */
@Composable
private fun rememberGearPainter(): Painter {
    val vector = remember {
        ImageVector.Builder(
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            addPath(
                pathData = listOf(
                    PathNode.MoveTo(19.14f, 12.94f),
                    PathNode.CurveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f),
                    PathNode.CurveTo(19.2f, 11.68f, 19.18f, 11.36f, 19.13f, 11.06f),
                    PathNode.LineTo(21.16f, 9.48f),
                    PathNode.CurveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f),
                    PathNode.LineTo(19.36f, 5.55f),
                    PathNode.CurveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f),
                    PathNode.LineTo(16.36f, 6.29f),
                    PathNode.CurveTo(15.86f, 5.91f, 15.32f, 5.59f, 14.74f, 5.35f),
                    PathNode.LineTo(14.4f, 2.81f),
                    PathNode.CurveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f),
                    PathNode.LineTo(10.08f, 2.4f),
                    PathNode.CurveTo(9.84f, 2.4f, 9.65f, 2.57f, 9.61f, 2.81f),
                    PathNode.LineTo(9.27f, 5.35f),
                    PathNode.CurveTo(8.69f, 5.59f, 8.15f, 5.92f, 7.65f, 6.29f),
                    PathNode.LineTo(5.24f, 5.33f),
                    PathNode.CurveTo(5.02f, 5.25f, 4.77f, 5.33f, 4.65f, 5.55f),
                    PathNode.LineTo(2.73f, 8.87f),
                    PathNode.CurveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f),
                    PathNode.LineTo(4.89f, 11.06f),
                    PathNode.CurveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f),
                    PathNode.CurveTo(4.8f, 12.31f, 4.82f, 12.64f, 4.87f, 12.94f),
                    PathNode.LineTo(2.84f, 14.52f),
                    PathNode.CurveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f),
                    PathNode.LineTo(4.64f, 18.45f),
                    PathNode.CurveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f),
                    PathNode.LineTo(7.64f, 17.71f),
                    PathNode.CurveTo(8.14f, 18.09f, 8.68f, 18.41f, 9.26f, 18.65f),
                    PathNode.LineTo(9.6f, 21.19f),
                    PathNode.CurveTo(9.65f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f),
                    PathNode.LineTo(13.92f, 21.6f),
                    PathNode.CurveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.39f, 21.19f),
                    PathNode.LineTo(14.73f, 18.65f),
                    PathNode.CurveTo(15.31f, 18.41f, 15.85f, 18.08f, 16.35f, 17.71f),
                    PathNode.LineTo(18.76f, 18.67f),
                    PathNode.CurveTo(18.98f, 18.75f, 19.23f, 18.67f, 19.35f, 18.45f),
                    PathNode.LineTo(21.27f, 15.13f),
                    PathNode.CurveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.15f, 14.52f),
                    PathNode.LineTo(19.14f, 12.94f),
                    PathNode.Close,
                    PathNode.MoveTo(12f, 15.6f),
                    PathNode.CurveTo(10.01f, 15.6f, 8.4f, 13.99f, 8.4f, 12f),
                    PathNode.CurveTo(8.4f, 10.01f, 10.01f, 8.4f, 12f, 8.4f),
                    PathNode.CurveTo(13.99f, 8.4f, 15.6f, 10.01f, 15.6f, 12f),
                    PathNode.CurveTo(15.6f, 13.99f, 13.99f, 15.6f, 12f, 15.6f),
                    PathNode.Close
                ),
                fill = androidx.compose.ui.graphics.SolidColor(Color.White)
            )
        }.build()
    }
    return rememberVectorPainter(vector)
}
