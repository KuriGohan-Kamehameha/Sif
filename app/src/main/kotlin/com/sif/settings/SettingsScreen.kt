package com.sif.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sif.input.GamepadInputMonitor
import com.sif.capture.CapturePermissionActivity
import com.sif.service.CaptureSessionService

@Composable
fun SettingsScreen(
    onClose: (() -> Unit)? = null,
    viewModel: SettingsViewModel = viewModel()
) {
    val prefs by viewModel.preferences.collectAsState()
    val context = LocalContext.current
    val isRunning by CaptureSessionService.isRunning.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sif",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Capture top screen, display on bottom",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
            }
            if (onClose != null) {
                OutlinedButton(onClick = onClose) {
                    Text("Close")
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Overlay permission — required for bottom screen to work while game is running
        val hasOverlayPermission = Settings.canDrawOverlays(context)
        if (!hasOverlayPermission) {
            SectionCard(title = "Permissions") {
                Text(
                    text = "Overlay permission is required so the bottom screen stays active while a game is running.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:com.sif")
                        )
                        context.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Grant Overlay Permission")
                }
            }
        }

        // Service Control
        SectionCard(title = "Service") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(isRunning)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isRunning) "Active" else "Inactive",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (isRunning) {
                    Button(
                        onClick = { CaptureSessionService.stop(context) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Stop")
                    }
                } else {
                    Button(onClick = { CapturePermissionActivity.launch(context) }) {
                        Text("Start")
                    }
                }
            }
        }

        // Trigger Button
        SectionCard(title = "Trigger Button") {
            TriggerButtonSelector(
                currentKeycode = prefs.triggerKeycode,
                currentScanCode = prefs.triggerScanCode,
                onTriggerSelected = { keycode, scanCode ->
                    viewModel.setTriggerButton(keycode, scanCode)
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Consume key event", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                Switch(
                    checked = prefs.consumeKeyEvent,
                    onCheckedChange = { viewModel.setConsumeKeyEvent(it) }
                )
            }
            Text(
                text = "When on, the game won't receive the button press",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }

        // Timing
        SectionCard(title = "Timing") {
            LabeledSlider(
                label = "Capture delay",
                value = prefs.captureDelayMs.toFloat(),
                valueRange = 300f..2000f,
                steps = 16,
                valueLabel = "${prefs.captureDelayMs}ms",
                onValueChange = { viewModel.setCaptureDelayMs(it.toLong()) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            LabeledSlider(
                label = "Cooldown",
                value = prefs.cooldownMs.toFloat(),
                valueRange = 1000f..10000f,
                steps = 8,
                valueLabel = "${prefs.cooldownMs / 1000.0}s",
                onValueChange = { viewModel.setCooldownMs(it.toLong()) }
            )
        }

        // Display Alignment
        SectionCard(title = "Display Alignment") {
            SifPreferences.Alignment.entries.forEach { alignment ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RadioButton(
                        selected = prefs.alignment == alignment,
                        onClick = { viewModel.setAlignment(alignment) }
                    )
                    Text(
                        text = alignment.name.lowercase().replaceFirstChar { it.uppercase() },
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // OLED Protection
        SectionCard(title = "OLED Protection") {
            ToggleRow("Pixel shifting", prefs.pixelShiftEnabled) {
                viewModel.setPixelShiftEnabled(it)
            }
            Spacer(modifier = Modifier.height(8.dp))
            ToggleRow("Auto-dim", prefs.autoDimEnabled) {
                viewModel.setAutoDimEnabled(it)
            }
            if (prefs.autoDimEnabled) {
                LabeledSlider(
                    label = "Dim after",
                    value = prefs.autoDimMinutes.toFloat(),
                    valueRange = 1f..15f,
                    steps = 13,
                    valueLabel = "${prefs.autoDimMinutes} min",
                    onValueChange = { viewModel.setAutoDimMinutes(it.toInt()) }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            ToggleRow("Color inversion", prefs.inversionEnabled) {
                viewModel.setInversionEnabled(it)
            }
            if (prefs.inversionEnabled) {
                LabeledSlider(
                    label = "Interval",
                    value = prefs.inversionIntervalMin.toFloat(),
                    valueRange = 5f..60f,
                    steps = 10,
                    valueLabel = "${prefs.inversionIntervalMin} min",
                    onValueChange = { viewModel.setInversionIntervalMin(it.toInt()) }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LabeledSlider(
                label = "Stale reminder",
                value = prefs.staleReminderMinutes.toFloat(),
                valueRange = 10f..120f,
                steps = 10,
                valueLabel = "${prefs.staleReminderMinutes} min",
                onValueChange = { viewModel.setStaleReminderMinutes(it.toInt()) }
            )
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun TriggerButtonSelector(
    currentKeycode: Int,
    currentScanCode: Int?,
    onTriggerSelected: (Int, Int?) -> Unit
) {
    var detectMode by remember { mutableStateOf(false) }
    var detectedKeycode by remember { mutableIntStateOf(-1) }
    var detectedScanCode by remember { mutableIntStateOf(currentScanCode ?: -1) }
    val focusRequester = remember { FocusRequester() }

    val presets = listOf(
        Triple("START", 108, GamepadInputMonitor.defaultScanCodeFor(108) ?: 0x13b),
        Triple("SELECT", 109, GamepadInputMonitor.defaultScanCodeFor(109) ?: 0x13a),
    )

    presets.forEach { (name, keycode, scanCode) ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            RadioButton(
                selected = currentKeycode == keycode && !detectMode,
                onClick = {
                    detectMode = false
                    onTriggerSelected(keycode, scanCode)
                }
            )
            Text(
                text = "$name (keycode $keycode)",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    if (detectMode) {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .focusable()
                .onKeyEvent { event ->
                    if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                        detectedKeycode = event.nativeKeyEvent.keyCode
                        detectedScanCode = event.nativeKeyEvent.scanCode
                        onTriggerSelected(detectedKeycode, detectedScanCode.takeIf { it > 0 })
                        detectMode = false
                        true
                    } else false
                }
                .background(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    shape = MaterialTheme.shapes.small
                )
                .padding(12.dp)
        ) {
            Text(
                text = "Press any button to detect its keycode...",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 14.sp
            )
            if (detectedKeycode > 0) {
                Text(
                    text = "Last detected: keycode $detectedKeycode, scan code $detectedScanCode",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
            }
        }
    } else {
        OutlinedButton(onClick = { detectMode = true }) {
            Text("Detect Custom Button")
        }
        if (currentKeycode != 108 && currentKeycode != 109) {
            Text(
                text = if ((currentScanCode ?: -1) > 0) {
                    "Current: keycode $currentKeycode, scan code $currentScanCode"
                } else {
                    "Current: keycode $currentKeycode"
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: String,
    onValueChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            modifier = Modifier.weight(0.3f)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.weight(0.5f)
        )
        Text(
            text = valueLabel,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            fontSize = 12.sp,
            modifier = Modifier.weight(0.2f)
        )
    }
}

@Composable
private fun StatusDot(active: Boolean) {
    val color = if (active) Color(0xFF4CAF50) else Color(0xFF757575)
    Spacer(
        modifier = Modifier
            .size(10.dp)
            .background(color, CircleShape)
    )
}
