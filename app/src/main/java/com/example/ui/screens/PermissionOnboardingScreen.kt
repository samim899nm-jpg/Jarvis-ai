package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.model.DeviceTelemetry
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme

private data class ManagedPermissionEntry(
    val id: String,
    val title: String,
    val purpose: String,
    val icon: ImageVector,
    val granted: Boolean,
    val isSpecialSettings: Boolean,
    val runtimePermission: String? = null,
    val settingsIntentAction: String? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionOnboardingScreen(
    telemetry: DeviceTelemetry,
    isFirstLaunchOnboarding: Boolean,
    onRefreshTelemetry: () -> Unit,
    onOpenSettingsAction: (String) -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit = {},
    onContinueToApp: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalJarvisTheme.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshTick++
        onRefreshTelemetry()
    }

    val runtimePermList = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    val multiRuntimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        refreshTick++
        onRefreshTelemetry()
        val grantedCount = results.values.count { it }
        statusBanner = "Updated runtime permissions ($grantedCount/${results.size} granted in this prompt)."
    }

    val singleRuntimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshTick++
        onRefreshTelemetry()
        statusBanner = if (granted) "Permission granted and feature enabled." else "Permission denied. You can retry or open App Info."
    }

    val entries = remember(refreshTick, telemetry) {
        fun isRuntimeGranted(perm: String): Boolean =
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        } else true

        val overlayGranted = Settings.canDrawOverlays(context)

        buildList {
            add(
                ManagedPermissionEntry(
                    id = "mic",
                    title = "Microphone (Voice Assistant)",
                    purpose = "Enables natural voice commands in Bengali, Hindi, and English plus foreground voice activation.",
                    icon = Icons.Default.Mic,
                    granted = isRuntimeGranted(Manifest.permission.RECORD_AUDIO),
                    isSpecialSettings = false,
                    runtimePermission = Manifest.permission.RECORD_AUDIO
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "camera",
                    title = "Camera (Live Vision & Flashlight)",
                    purpose = "Powers CameraX multimodal object/OCR scanning and torch control.",
                    icon = Icons.Default.CameraAlt,
                    granted = isRuntimeGranted(Manifest.permission.CAMERA),
                    isSpecialSettings = false,
                    runtimePermission = Manifest.permission.CAMERA
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(
                    ManagedPermissionEntry(
                        id = "notifications",
                        title = "Post Notifications (Android 13+)",
                        purpose = "Required to display active foreground voice and screen-understanding indicators.",
                        icon = Icons.Default.Notifications,
                        granted = isRuntimeGranted(Manifest.permission.POST_NOTIFICATIONS),
                        isSpecialSettings = false,
                        runtimePermission = Manifest.permission.POST_NOTIFICATIONS
                    )
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(
                    ManagedPermissionEntry(
                        id = "bluetooth",
                        title = "Bluetooth Connect (Android 12+)",
                        purpose = "Reads live Bluetooth state and manages paired audio status.",
                        icon = Icons.Default.Bluetooth,
                        granted = isRuntimeGranted(Manifest.permission.BLUETOOTH_CONNECT),
                        isSpecialSettings = false,
                        runtimePermission = Manifest.permission.BLUETOOTH_CONNECT
                    )
                )
            }
            add(
                ManagedPermissionEntry(
                    id = "contacts",
                    title = "Contacts Lookup",
                    purpose = "Resolves contact names when you ask JARVIS to dial or draft an SMS.",
                    icon = Icons.Default.Contacts,
                    granted = isRuntimeGranted(Manifest.permission.READ_CONTACTS),
                    isSpecialSettings = false,
                    runtimePermission = Manifest.permission.READ_CONTACTS
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "call",
                    title = "Phone Calls (With Confirmation)",
                    purpose = "Allows placing phone calls only after your explicit confirmation prompt.",
                    icon = Icons.Default.Call,
                    granted = isRuntimeGranted(Manifest.permission.CALL_PHONE),
                    isSpecialSettings = false,
                    runtimePermission = Manifest.permission.CALL_PHONE
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "sms",
                    title = "SMS Messaging (With Confirmation)",
                    purpose = "Allows sending confirmed SMS messages directly.",
                    icon = Icons.Default.Sms,
                    granted = isRuntimeGranted(Manifest.permission.SEND_SMS),
                    isSpecialSettings = false,
                    runtimePermission = Manifest.permission.SEND_SMS
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "location",
                    title = "Coarse Location (Optional Context)",
                    purpose = "Provides approximate region context when requested by user commands.",
                    icon = Icons.Default.LocationOn,
                    granted = isRuntimeGranted(Manifest.permission.ACCESS_COARSE_LOCATION),
                    isSpecialSettings = false,
                    runtimePermission = Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "write_settings",
                    title = "Modify System Settings",
                    purpose = "Controls screen brightness, timeout, and auto-rotation directly.",
                    icon = Icons.Default.Tune,
                    granted = telemetry.canWriteSettings,
                    isSpecialSettings = true,
                    settingsIntentAction = Settings.ACTION_MANAGE_WRITE_SETTINGS
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "dnd",
                    title = "Do Not Disturb Policy Access",
                    purpose = "Toggles device Do Not Disturb mode cleanly with confirmation.",
                    icon = Icons.Default.Security,
                    granted = telemetry.dndAccessGranted,
                    isSpecialSettings = true,
                    settingsIntentAction = Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "overlay",
                    title = "Display Over Other Apps (Optional HUD)",
                    purpose = "Optional permission in Android Settings for floating assistant controls.",
                    icon = Icons.Default.Layers,
                    granted = overlayGranted,
                    isSpecialSettings = true,
                    settingsIntentAction = Settings.ACTION_MANAGE_OVERLAY_PERMISSION
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "accessibility",
                    title = "Accessibility Helper (Manual Android Opt-In)",
                    purpose = "User-enabled service for explicit Home, Recents, Back, and Notification Shade actions.",
                    icon = Icons.Default.AccessibilityNew,
                    granted = telemetry.accessibilityEnabled,
                    isSpecialSettings = true,
                    settingsIntentAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "notif_listener",
                    title = "Notification Listener (Manual Opt-In)",
                    purpose = "Lets JARVIS read recent notifications aloud only when you ask.",
                    icon = Icons.Default.NotificationsActive,
                    granted = telemetry.notificationListenerEnabled,
                    isSpecialSettings = true,
                    settingsIntentAction = Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                )
            )
            add(
                ManagedPermissionEntry(
                    id = "battery_opt",
                    title = "Unrestricted Battery (Background Voice)",
                    purpose = "Prevents OEMs from killing the active microphone foreground service.",
                    icon = Icons.Default.BatteryChargingFull,
                    granted = batteryIgnored,
                    isSpecialSettings = true,
                    settingsIntentAction = Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                )
            )
        }
    }

    val missingRuntime = entries.filter { !it.isSpecialSettings && !it.granted && it.runtimePermission != null }
    val grantedTotal = entries.count { it.granted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NeonGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isFirstLaunchOnboarding) "JARVIS Permission Setup Center" else "Automatic Permission Manager",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • $grantedTotal/${entries.size} Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.primaryNeon
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "JARVIS uses official Android dialogs and Settings screens. Photo selection uses the zero-permission Android Photo Picker, and screen capture prompts explicitly via MediaProjection.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val toRequest = missingRuntime.mapNotNull { it.runtimePermission }
                        if (toRequest.isNotEmpty()) {
                            multiRuntimeLauncher.launch(toRequest.toTypedArray())
                        } else {
                            multiRuntimeLauncher.launch(runtimePermList.toTypedArray())
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("perm_auto_request_btn")
                ) {
                    Text(if (missingRuntime.isNotEmpty()) "Auto-Request Missing (${missingRuntime.size})" else "Retry Runtime Prompts")
                }
                OutlinedButton(
                    onClick = {
                        refreshTick++
                        onRefreshTelemetry()
                    },
                    modifier = Modifier.testTag("perm_refresh_btn")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh status", modifier = Modifier.size(18.dp))
                }
            }

            if (isFirstLaunchOnboarding) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onContinueToApp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("perm_continue_btn")
                ) {
                    Text("Continue to JARVIS AI")
                }
            }

            statusBanner?.let {
                Spacer(modifier = Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = HudEmerald)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (!telemetry.accessibilityEnabled || !telemetry.notificationListenerEnabled)
        ) {
            NeonGlassCard(borderColor = HudAmber) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = HudAmber)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Android 13+ \"Restricted Setting\" Fix",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = HudAmber
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "If Android greys out Accessibility or shows 'Restricted setting', unlock it in 10 seconds:\n" +
                        "1. Tap 'Open App Info' below.\n" +
                        "2. Tap the 3-dot menu (⋮) at top-right -> 'Allow restricted settings'.\n" +
                        "3. Return here and tap 'Open Accessibility' to switch JARVIS ON.\n" +
                        "(Note: Chat, Voice, Camera/Photo Vision, Coding, & Browser work even without Accessibility.)",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (onOpenAppInfoForRestrictedSettings != {}) {
                                onOpenAppInfoForRestrictedSettings()
                            } else {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                )
                            }
                        },
                        modifier = Modifier.testTag("perm_open_app_info_btn")
                    ) {
                        Text("1. Open App Info (⋮)")
                    }
                    OutlinedButton(
                        onClick = { onOpenSettingsAction(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                        modifier = Modifier.testTag("perm_open_accessibility_btn")
                    ) {
                        Text("2. Accessibility")
                    }
                    OutlinedButton(
                        onClick = { onOpenSettingsAction(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
                    ) {
                        Text("3. Notifications")
                    }
                }
            }
        }

        entries.forEach { item ->
            AnimatedVisibility(visible = true, enter = fadeIn()) {
                NeonGlassCard(
                    borderColor = if (item.granted) HudEmerald else HudAmber
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.title,
                                tint = if (item.granted) HudEmerald else HudAmber,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (item.granted) "STATUS: GRANTED" else if (item.isSpecialSettings) "STATUS: PENDING USER SETTINGS" else "STATUS: REQUIRED / DENIED",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.granted) HudEmerald else HudAmber
                                )
                            }
                        }
                        Icon(
                            imageVector = if (item.granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (item.granted) HudEmerald else HudAmber
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(item.purpose, style = MaterialTheme.typography.bodySmall)
                    if (!item.granted) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (item.runtimePermission != null) {
                                Button(
                                    onClick = { singleRuntimeLauncher.launch(item.runtimePermission) }
                                ) {
                                    Text("Request")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        )
                                        context.startActivity(intent)
                                    }
                                ) {
                                    Text("App Settings")
                                }
                            } else if (item.settingsIntentAction != null) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onOpenSettingsAction(item.settingsIntentAction) }
                                    ) {
                                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open Android Settings")
                                    }
                                    if (item.id == "accessibility" || item.id == "notif_listener") {
                                        OutlinedButton(
                                            onClick = {
                                                context.startActivity(
                                                    Intent(
                                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                        Uri.fromParts("package", context.packageName, null)
                                                    )
                                                )
                                            }
                                        ) {
                                            Text("Unlock (App Info ⋮)")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
