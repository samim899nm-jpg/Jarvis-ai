package com.example.ui.screens

import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CapturedNotification
import com.example.model.InstalledAppInfo
import com.example.model.RecentLaunchedApp
import com.example.ui.components.V3SectionHeader
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.DeviceHubState

@Composable
fun DeviceAssistantScreen(
    deviceState: DeviceHubState,
    notifications: List<CapturedNotification>,
    isFloatingOverlayRunning: Boolean,
    onRefresh: () -> Unit,
    onToggleFlashlight: (Boolean) -> Unit,
    onSetBrightness: (Int) -> Unit,
    onSetAutoBrightness: (Boolean) -> Unit,
    onSetAutoRotate: (Boolean) -> Unit,
    onSetVolume: (Int, Int) -> Unit,
    onRequestDnd: (Boolean) -> Unit,
    onToggleFloatingOverlay: () -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    onOpenAppInfoRestricted: () -> Unit,
    onSearchApps: (String) -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onSearchContacts: (String) -> Unit,
    onCallContact: (String) -> Unit,
    onSmsContact: (String, String) -> Unit,
    onBack: () -> Unit,
    recentLaunchedApps: List<RecentLaunchedApp> = emptyList(),
    onLaunchRecentApp: (RecentLaunchedApp) -> Unit = {},
    availableBrowsers: List<InstalledAppInfo> = emptyList(),
    onOpenNotificationsScreen: () -> Unit = {},
    onOpenContactsScreen: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    val t = deviceState.telemetry
    var activeTab by remember { mutableIntStateOf(0) } // 0=Controls, 1=Apps & Contacts, 2=Accessibility Wizard
    var appFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Browsers, 2=System, 3=Disabled

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                    Column {
                        Text("Device Assistant", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                        Text("Controls, Apps, Accessibility & Telemetry", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Telemetry", tint = palette.accent)
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Controls", "Apps & Comms", "Accessibility").forEachIndexed { idx, label ->
                    val selected = activeTab == idx
                    if (selected) {
                        Button(
                            onClick = { activeTab = idx },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                        ) { Text(label, maxLines = 1) }
                    } else {
                        OutlinedButton(
                            onClick = { activeTab = idx },
                            modifier = Modifier.weight(1f)
                        ) { Text(label, maxLines = 1) }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                when (activeTab) {
                    0 -> {
                        item {
                            V3SurfaceCard(elevated = true) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    V3StatusPill(
                                        label = "${t.batteryPercent}% ${if (t.isCharging) "Charging" else "Battery"}",
                                        color = palette.accent,
                                        icon = Icons.Rounded.BatteryChargingFull
                                    )
                                    V3StatusPill(
                                        label = "${t.networkType} • ${t.wifiStatusLabel}",
                                        color = palette.accentCyan
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Text("Screen Brightness (${t.brightnessPercent}%)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                Slider(
                                    value = t.brightnessPercent.toFloat(),
                                    onValueChange = { onSetBrightness(it.toInt()) },
                                    valueRange = 5f..100f
                                )
                                Text("Media Volume (${t.mediaVolume}/${t.mediaMaxVolume})", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                Slider(
                                    value = t.mediaVolume.toFloat(),
                                    onValueChange = { onSetVolume(AudioManager.STREAM_MUSIC, it.toInt()) },
                                    valueRange = 0f..t.mediaMaxVolume.toFloat().coerceAtLeast(1f)
                                )
                            }
                        }

                        item {
                            V3SurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(Icons.Rounded.FlashlightOn, contentDescription = null, tint = palette.accent)
                                        Text("Flashlight", color = palette.textPrimary)
                                    }
                                    Switch(checked = t.flashlightOn, onCheckedChange = onToggleFlashlight)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Auto-Brightness", color = palette.textPrimary)
                                    Switch(checked = t.autoBrightness, onCheckedChange = onSetAutoBrightness)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Auto-Rotate", color = palette.textPrimary)
                                    Switch(checked = t.autoRotateOn, onCheckedChange = onSetAutoRotate)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Do Not Disturb", color = palette.textPrimary)
                                    Switch(checked = t.dndActive, onCheckedChange = onRequestDnd)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = palette.accentCyan)
                                        Text("Floating Assistant Orb", color = palette.textPrimary)
                                    }
                                    Switch(checked = isFloatingOverlayRunning, onCheckedChange = { onToggleFloatingOverlay() })
                                }
                            }
                        }

                        item {
                            V3SurfaceCard {
                                V3SectionHeader(title = "System Panels")
                                Spacer(Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onOpenSystemSettings(Settings.ACTION_WIFI_SETTINGS) }, modifier = Modifier.weight(1f)) {
                                        Text("Wi-Fi")
                                    }
                                    OutlinedButton(onClick = { onOpenSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS) }, modifier = Modifier.weight(1f)) {
                                        Text("Bluetooth")
                                    }
                                    OutlinedButton(onClick = { onOpenSystemSettings(Settings.ACTION_DISPLAY_SETTINGS) }, modifier = Modifier.weight(1f)) {
                                        Text("Display")
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (recentLaunchedApps.isNotEmpty()) {
                            item {
                                V3SectionHeader(title = "Recently Opened Apps")
                                Spacer(Modifier.height(6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(recentLaunchedApps.take(8), key = { it.packageName }) { recent ->
                                        V3SurfaceCard(
                                            onClick = { onLaunchRecentApp(recent) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = palette.accentCyan, modifier = Modifier.size(16.dp))
                                                Text(recent.appName, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            OutlinedTextField(
                                value = deviceState.appSearchQuery,
                                onValueChange = onSearchApps,
                                modifier = Modifier.fillMaxWidth().testTag("device_app_search"),
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                placeholder = { Text("Search all installed apps...") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    "All (${deviceState.installedApps.size})",
                                    "Browsers (${availableBrowsers.size})",
                                    "System",
                                    "Disabled"
                                ).forEachIndexed { idx, label ->
                                    item {
                                        FilterChip(
                                            selected = appFilter == idx,
                                            onClick = { appFilter = idx },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                            }
                        }
                        val browserPkgs = availableBrowsers.map { it.packageName }.toSet()
                        val filteredApps = deviceState.installedApps.filter { app ->
                            val matchesSearch = deviceState.appSearchQuery.isBlank() ||
                                app.appName.contains(deviceState.appSearchQuery, true) ||
                                app.packageName.contains(deviceState.appSearchQuery, true)
                            val matchesCat = when (appFilter) {
                                1 -> app.isBrowser || app.packageName in browserPkgs
                                2 -> app.isSystemApp
                                3 -> !app.isEnabled
                                else -> true
                            }
                            matchesSearch && matchesCat
                        }.take(40)

                        items(filteredApps, key = { it.packageName }) { app ->
                            V3SurfaceCard(
                                contentPadding = PaddingValues(12.dp),
                                onClick = { onLaunchApp(app) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (app.iconBitmap != null) {
                                            Image(
                                                bitmap = app.iconBitmap.asImageBitmap(),
                                                contentDescription = app.appName,
                                                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Apps, contentDescription = null, tint = palette.accentCyan, modifier = Modifier.size(26.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = app.appName,
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (!app.isEnabled) "${app.packageName} • Disabled" else app.packageName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (!app.isEnabled) palette.warning else palette.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = "Launch", tint = palette.accent)
                                }
                            }
                        }

                        item {
                            V3SectionHeader(
                                title = "Contacts Quick Reach",
                                trailing = {
                                    OutlinedButton(onClick = onOpenContactsScreen) {
                                        Text("Open Contacts")
                                    }
                                }
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = deviceState.contactSearchQuery,
                                onValueChange = onSearchContacts,
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Filter contacts...") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                        items(deviceState.contacts.take(10), key = { it.id }) { c ->
                            V3SurfaceCard(contentPadding = PaddingValues(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(c.name, color = palette.textPrimary, style = MaterialTheme.typography.bodyLarge)
                                        Text(c.phoneNumber, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Row {
                                        IconButton(onClick = { onCallContact(c.phoneNumber) }) {
                                            Icon(Icons.Rounded.Call, contentDescription = "Call", tint = palette.accent)
                                        }
                                        IconButton(onClick = { onSmsContact(c.phoneNumber, "") }) {
                                            Icon(Icons.Rounded.Sms, contentDescription = "SMS", tint = palette.accentCyan)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        item {
                            V3SurfaceCard(accentBorder = true) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = palette.accent)
                                        Text("Accessibility Setup Wizard", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    }
                                    V3StatusPill(
                                        label = if (t.accessibilityEnabled) "Connected" else "Off",
                                        color = if (t.accessibilityEnabled) palette.accent else palette.warning
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "On Android 13+, sideloaded apps require unlocking Restricted Settings before Accessibility can be enabled:\n" +
                                        "1. Tap Unlock Restricted Settings below to open Jarvis App Info.\n" +
                                        "2. Tap the top-right 3-dot menu and choose Allow restricted settings.\n" +
                                        "3. Return here and tap Open Accessibility Settings to turn on Jarvis Device Control Helper.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = onOpenAppInfoRestricted,
                                        modifier = Modifier.weight(1f).testTag("wizard_app_info_btn")
                                    ) {
                                        Text("1. App Info")
                                    }
                                    Button(
                                        onClick = { onOpenSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                                        modifier = Modifier.weight(1f).testTag("wizard_acc_settings_btn"),
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                                    ) {
                                        Text("2. Accessibility")
                                    }
                                }
                            }
                        }

                        item {
                            V3SurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = palette.accentCyan)
                                        Text("Notification Reader", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    }
                                    V3StatusPill(
                                        label = if (t.notificationListenerEnabled) "Active" else "Off",
                                        color = if (t.notificationListenerEnabled) palette.accent else palette.textMuted
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onOpenSystemSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Access Settings")
                                    }
                                    Button(
                                        onClick = onOpenNotificationsScreen,
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                                    ) {
                                        Text("Open Feed")
                                    }
                                }
                                if (notifications.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    notifications.take(4).forEach { n ->
                                        Text(
                                            text = "${n.appLabel}: ${n.title} — ${n.text}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
