package com.example.ui.screens

import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NetworkCell
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ActionCategory
import com.example.model.AllowlistedActionId
import com.example.model.DeviceTelemetry
import com.example.model.StructuredAction
import com.example.ui.components.HudPanelCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCobalt
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.HudOnCyan
import com.example.ui.theme.HudOutlineBright
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlsScreen(
    telemetry: DeviceTelemetry,
    onExecuteAction: (StructuredAction) -> Unit,
    onSetBrightness: (Int) -> Unit,
    onSetAutoBrightness: (Boolean) -> Unit,
    onSetScreenTimeout: (Int) -> Unit,
    onSetAutoRotation: (Boolean) -> Unit,
    onSetVolume: (Int, Int) -> Unit,
    onToggleFlashlight: (Boolean) -> Unit,
    onToggleDnd: (Boolean) -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var youtubeQuery by remember { mutableStateOf("") }
    var brightnessSlider by remember(telemetry.brightnessPercent) {
        mutableFloatStateOf(telemetry.brightnessPercent.toFloat())
    }
    var mediaVolSlider by remember(telemetry.mediaVolume) {
        mutableFloatStateOf(telemetry.mediaVolume.toFloat())
    }
    var ringVolSlider by remember(telemetry.ringVolume) {
        mutableFloatStateOf(telemetry.ringVolume.toFloat())
    }
    var alarmVolSlider by remember(telemetry.alarmVolume) {
        mutableFloatStateOf(telemetry.alarmVolume.toFloat())
    }
    var notifVolSlider by remember(telemetry.notifVolume) {
        mutableFloatStateOf(telemetry.notifVolume.toFloat())
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("controls_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "DEVICE CONTROL MATRIX",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Direct controls verify changes against Android APIs. OS-restricted toggles open the official Android Settings panel.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 1. Direct Display, Torch, Rotation & DND Controls
        item {
            HudPanelCard(borderColor = HudCyan) {
                Text(
                    text = "DIRECT HARDWARE & DISPLAY",
                    style = MaterialTheme.typography.labelMedium,
                    color = HudCyan
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Brightness
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Brightness6, contentDescription = "Brightness", tint = HudCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Brightness: ${brightnessSlider.roundToInt()}%",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto", style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(
                            checked = telemetry.autoBrightness,
                            onCheckedChange = onSetAutoBrightness,
                            modifier = Modifier.testTag("auto_brightness_switch")
                        )
                    }
                }
                Slider(
                    value = brightnessSlider,
                    onValueChange = { brightnessSlider = it },
                    onValueChangeFinished = { onSetBrightness(brightnessSlider.roundToInt()) },
                    valueRange = 5f..100f,
                    colors = SliderDefaults.colors(thumbColor = HudCyan, activeTrackColor = HudCyan),
                    modifier = Modifier.testTag("brightness_slider")
                )
                if (!telemetry.canWriteSettings) {
                    OutlinedButton(
                        onClick = { onOpenSystemSettings(Settings.ACTION_MANAGE_WRITE_SETTINGS) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Modify System Settings for Direct Brightness")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Screen Timeout
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, contentDescription = "Screen timeout", tint = HudCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Screen Timeout (${telemetry.screenTimeoutMs / 1000}s)",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "15s" to 15_000,
                        "30s" to 30_000,
                        "1m" to 60_000,
                        "2m" to 120_000,
                        "5m" to 300_000
                    ).forEach { (label, ms) ->
                        FilterChip(
                            selected = telemetry.screenTimeoutMs == ms,
                            onClick = { onSetScreenTimeout(ms) },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Auto-Rotate, Flashlight, Do Not Disturb
                ToggleControlRow(
                    icon = Icons.Default.ScreenRotation,
                    title = "Auto-Rotate Screen",
                    subtitle = if (telemetry.canWriteSettings) "Direct WRITE_SETTINGS verified" else "Requires Modify System Settings",
                    checked = telemetry.autoRotateOn,
                    onCheckedChange = onSetAutoRotation,
                    testTag = "rotation_switch"
                )
                ToggleControlRow(
                    icon = Icons.Default.FlashlightOn,
                    title = "Flashlight / Torch",
                    subtitle = if (telemetry.flashlightAvailable) "Camera2 TorchCallback verified" else "No flash hardware detected",
                    checked = telemetry.flashlightOn,
                    enabled = telemetry.flashlightAvailable,
                    onCheckedChange = onToggleFlashlight,
                    testTag = "flashlight_switch"
                )
                ToggleControlRow(
                    icon = Icons.Default.DoNotDisturbOn,
                    title = "Do Not Disturb",
                    subtitle = if (telemetry.dndAccessGranted) "DND Policy access granted (confirms before toggle)" else "Requires Notification Policy access",
                    checked = telemetry.dndActive,
                    onCheckedChange = onToggleDnd,
                    testTag = "dnd_switch"
                )
            }
        }

        // 2. 4-Channel Audio & Volume Controls
        item {
            HudPanelCard(borderColor = HudCobalt) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "VOLUME CHANNELS (${telemetry.ringerModeLabel.uppercase()})",
                        style = MaterialTheme.typography.labelMedium,
                        color = HudCobalt
                    )
                    FilledTonalButton(
                        onClick = {
                            onExecuteAction(
                                StructuredAction(
                                    actionId = AllowlistedActionId.OPEN_SOUND_SETTINGS,
                                    category = ActionCategory.SETTINGS,
                                    summary = "Open Sound & Volume Panel"
                                )
                            )
                        }
                    ) {
                        Text("Sound Panel")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                VolumeSliderRow(
                    label = "Media",
                    value = mediaVolSlider,
                    max = telemetry.mediaMaxVolume.toFloat(),
                    onValueChange = { mediaVolSlider = it },
                    onCommit = { onSetVolume(AudioManager.STREAM_MUSIC, mediaVolSlider.roundToInt()) }
                )
                VolumeSliderRow(
                    label = "Ring",
                    value = ringVolSlider,
                    max = telemetry.ringMaxVolume.toFloat(),
                    onValueChange = { ringVolSlider = it },
                    onCommit = { onSetVolume(AudioManager.STREAM_RING, ringVolSlider.roundToInt()) }
                )
                VolumeSliderRow(
                    label = "Alarm",
                    value = alarmVolSlider,
                    max = telemetry.alarmMaxVolume.toFloat(),
                    onValueChange = { alarmVolSlider = it },
                    onCommit = { onSetVolume(AudioManager.STREAM_ALARM, alarmVolSlider.roundToInt()) }
                )
                VolumeSliderRow(
                    label = "Notifications",
                    value = notifVolSlider,
                    max = telemetry.notifMaxVolume.toFloat(),
                    onValueChange = { notifVolSlider = it },
                    onCommit = { onSetVolume(AudioManager.STREAM_NOTIFICATION, notifVolSlider.roundToInt()) }
                )
            }
        }

        // 3. Media Session & Utilities
        item {
            HudPanelCard(borderColor = HudEmerald) {
                Text(
                    text = "MEDIA SESSION & UTILITIES",
                    style = MaterialTheme.typography.labelMedium,
                    color = HudEmerald
                )
                if (!telemetry.activeMediaTitle.isNullOrBlank()) {
                    Text(
                        text = "Active Session: ${telemetry.activeMediaTitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = HudCyan,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            onExecuteAction(
                                StructuredAction(
                                    actionId = AllowlistedActionId.MEDIA_PREVIOUS,
                                    category = ActionCategory.MEDIA,
                                    summary = "Previous media track"
                                )
                            )
                        }
                    ) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous track")
                    }
                    Button(
                        onClick = {
                            onExecuteAction(
                                StructuredAction(
                                    actionId = AllowlistedActionId.MEDIA_PLAY_PAUSE,
                                    category = ActionCategory.MEDIA,
                                    summary = "Play or pause media"
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HudCyan, contentColor = HudOnCyan)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Play/Pause")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play / Pause")
                    }
                    FilledTonalButton(
                        onClick = {
                            onExecuteAction(
                                StructuredAction(
                                    actionId = AllowlistedActionId.MEDIA_NEXT,
                                    category = ActionCategory.MEDIA,
                                    summary = "Next media track"
                                )
                            )
                        }
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next track")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = youtubeQuery,
                    onValueChange = { youtubeQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search YouTube Videos") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                onExecuteAction(
                                    StructuredAction(
                                        actionId = AllowlistedActionId.SEARCH_YOUTUBE,
                                        category = ActionCategory.MEDIA,
                                        parameters = mapOf("query" to youtubeQuery.ifBlank { "Android tech" }),
                                        summary = "Search YouTube"
                                    )
                                )
                            }
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search YouTube", tint = HudCyan)
                        }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            onExecuteAction(
                                StructuredAction(
                                    actionId = AllowlistedActionId.OPEN_YOUTUBE,
                                    category = ActionCategory.MEDIA,
                                    summary = "Open YouTube"
                                )
                            )
                        }
                    ) {
                        Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("YouTube")
                    }
                    FilledTonalButton(
                        onClick = {
                            onExecuteAction(
                                StructuredAction(
                                    actionId = AllowlistedActionId.SET_ALARM,
                                    category = ActionCategory.UTILITY,
                                    parameters = mapOf("hour" to "7", "minute" to "0", "label" to "Jarvis Morning Alarm"),
                                    summary = "Set 7:00 AM Alarm"
                                )
                            )
                        }
                    ) {
                        Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Alarm 7 AM")
                    }
                    FilledTonalButton(
                        onClick = {
                            onExecuteAction(
                                StructuredAction(
                                    actionId = AllowlistedActionId.OPEN_CAMERA,
                                    category = ActionCategory.APP_CONTROL,
                                    summary = "Open Camera"
                                )
                            )
                        }
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Camera")
                    }
                }
            }
        }

        // 4. System Settings Panels (Where Android restricts direct background toggling)
        item {
            HudPanelCard(borderColor = HudAmber) {
                Text(
                    text = "ANDROID SETTINGS PANELS (OS-PROTECTED)",
                    style = MaterialTheme.typography.labelMedium,
                    color = HudAmber
                )
                Text(
                    text = "Android restricts third-party apps from silently toggling radios or power policies. Jarvis opens the exact native panel for each.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                )

                val panels = listOf(
                    Triple("Wi-Fi (${telemetry.wifiStatusLabel})", Icons.Default.Wifi, AllowlistedActionId.OPEN_WIFI_SETTINGS),
                    Triple("Bluetooth (${telemetry.bluetoothStatusLabel})", Icons.Default.Bluetooth, AllowlistedActionId.OPEN_BLUETOOTH_SETTINGS),
                    Triple("Mobile Data (${telemetry.networkType})", Icons.Default.NetworkCell, AllowlistedActionId.OPEN_MOBILE_DATA_SETTINGS),
                    Triple("Airplane (${if (telemetry.airplaneModeOn) "On" else "Off"})", Icons.Default.AirplanemodeActive, AllowlistedActionId.OPEN_AIRPLANE_SETTINGS),
                    Triple("Display Settings", Icons.Default.DisplaySettings, AllowlistedActionId.OPEN_DISPLAY_SETTINGS),
                    Triple("Battery Saver (${if (telemetry.powerSaveMode) "On" else "Off"})", Icons.Default.BatterySaver, AllowlistedActionId.OPEN_BATTERY_SAVER_SETTINGS),
                    Triple("Location (${if (telemetry.locationEnabled) "On" else "Off"})", Icons.Default.LocationOn, AllowlistedActionId.OPEN_LOCATION_SETTINGS),
                    Triple("Hotspot & Tethering", Icons.Default.WifiTethering, AllowlistedActionId.OPEN_HOTSPOT_SETTINGS),
                    Triple("Sound & Vibration", Icons.Default.VolumeUp, AllowlistedActionId.OPEN_SOUND_SETTINGS)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    panels.forEach { (label, icon, actionId) ->
                        OutlinedButton(
                            onClick = {
                                onExecuteAction(
                                    StructuredAction(
                                        actionId = actionId,
                                        category = ActionCategory.SETTINGS,
                                        summary = "Open $label"
                                    )
                                )
                            },
                            border = BorderStroke(1.dp, HudOutlineBright)
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = HudCyan)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleControlRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = title, tint = HudCyan)
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun VolumeSliderRow(
    label: String,
    value: Float,
    max: Float,
    onValueChange: (Float) -> Unit,
    onCommit: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${value.roundToInt()} / ${max.roundToInt()}",
                style = MaterialTheme.typography.labelMedium,
                color = HudCyan
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onCommit,
            valueRange = 0f..max.coerceAtLeast(1f),
            colors = SliderDefaults.colors(thumbColor = HudCobalt, activeTrackColor = HudCobalt)
        )
    }
}
