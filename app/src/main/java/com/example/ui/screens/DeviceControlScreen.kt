package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.ActionLogEntity
import com.example.model.CapturedNotification
import com.example.model.StructuredAction
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.HudAmber
import com.example.viewmodel.JarvisDashboardState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceControlScreen(
    state: JarvisDashboardState,
    notifications: List<CapturedNotification>,
    recentLogs: List<ActionLogEntity>,
    onExecuteAction: (StructuredAction) -> Unit,
    onSetBrightness: (Int) -> Unit,
    onSetAutoBrightness: (Boolean) -> Unit,
    onSetScreenTimeout: (Int) -> Unit,
    onSetAutoRotation: (Boolean) -> Unit,
    onSetVolume: (Int, Int) -> Unit,
    onToggleFlashlight: (Boolean) -> Unit,
    onToggleDnd: (Boolean) -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit = {},
    onAppQueryChanged: (String) -> Unit,
    onLaunchApp: (com.example.model.InstalledAppInfo) -> Unit,
    onOpenAppSettings: (com.example.model.InstalledAppInfo) -> Unit,
    onReloadApps: () -> Unit,
    onRequestPermission: (String) -> Unit,
    onContactQueryChanged: (String) -> Unit,
    onRequestCall: (String) -> Unit,
    onPrepareSms: (String, String) -> Unit,
    onRequestDirectSms: (String, String) -> Unit,
    onShareText: (String) -> Unit,
    onClearActionLogs: () -> Unit
) {
    var tabIndex by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                label = { Text("Hardware & Settings") }
            )
            FilterChip(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                label = { Text("Apps & Comms") }
            )
            FilterChip(
                selected = tabIndex == 2,
                onClick = { tabIndex = 2 },
                label = { Text("Action Log") }
            )
        }

        if (!state.telemetry.accessibilityEnabled && tabIndex == 0) {
            NeonGlassCard(
                borderColor = HudAmber,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Android 13+ Accessibility Restricted?",
                    style = MaterialTheme.typography.titleSmall,
                    color = HudAmber
                )
                Text(
                    text = "Open App Info -> ⋮ Menu -> 'Allow restricted settings', then enable Jarvis in Accessibility.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenAppInfoForRestrictedSettings) {
                        Text("1. App Info (⋮)")
                    }
                    OutlinedButton(onClick = { onOpenSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }) {
                        Text("2. Accessibility")
                    }
                }
            }
        }

        when (tabIndex) {
            0 -> ControlsScreen(
                telemetry = state.telemetry,
                onExecuteAction = onExecuteAction,
                onSetBrightness = onSetBrightness,
                onSetAutoBrightness = onSetAutoBrightness,
                onSetScreenTimeout = onSetScreenTimeout,
                onSetAutoRotation = onSetAutoRotation,
                onSetVolume = onSetVolume,
                onToggleFlashlight = onToggleFlashlight,
                onToggleDnd = onToggleDnd,
                onOpenSystemSettings = onOpenSystemSettings
            )
            1 -> AppsAndCommsScreen(
                state = state,
                notifications = notifications,
                onAppQueryChanged = onAppQueryChanged,
                onLaunchApp = onLaunchApp,
                onOpenAppSettings = onOpenAppSettings,
                onReloadApps = onReloadApps,
                onRequestPermission = onRequestPermission,
                onContactQueryChanged = onContactQueryChanged,
                onRequestCall = onRequestCall,
                onPrepareSms = onPrepareSms,
                onRequestDirectSms = onRequestDirectSms,
                onShareText = onShareText,
                onExecuteAction = onExecuteAction,
                onOpenSystemSettings = onOpenSystemSettings
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeonGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Verified Action Audit Log", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = onClearActionLogs) {
                            Text("Clear")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (recentLogs.isEmpty()) {
                        Text("No device actions recorded yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        recentLogs.forEach { log ->
                            Text(
                                text = "[${log.source}] ${log.commandText} -> ${log.status}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = log.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }
}
