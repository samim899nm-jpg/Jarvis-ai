package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.JarvisUserPreferences
import com.example.model.PermissionStatusItem
import com.example.ui.components.HudPanelCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCobalt
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.HudOnCyan
import com.example.viewmodel.JarvisDashboardState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemServicesScreen(
    state: JarvisDashboardState,
    userPrefs: JarvisUserPreferences,
    onRequestRuntimePermission: (String) -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    onPerformAccessibilityAction: (String) -> Unit,
    onToggleVoiceResponses: (Boolean) -> Unit,
    onToggleConfirmSensitive: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = state.telemetry

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("system_services_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "PERMISSIONS & SERVICES",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "All permissions are opt-in and verifiable. Android restricted settings cannot be bypassed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 1. Accessibility Integration Card
        item {
            HudPanelCard(
                borderColor = if (telemetry.accessibilityEnabled) HudEmerald else HudAmber
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AccessibilityNew,
                            contentDescription = "Accessibility Service",
                            tint = if (telemetry.accessibilityEnabled) HudEmerald else HudAmber
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ACCESSIBILITY HELPER",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (telemetry.accessibilityEnabled) HudEmerald else HudAmber
                        )
                    }
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = (if (telemetry.accessibilityEnabled) HudEmerald else HudAmber).copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (telemetry.accessibilityEnabled) "ACTIVE" else "DISABLED",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (telemetry.accessibilityEnabled) HudEmerald else HudAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Why it is requested: Android requires an AccessibilityService only if you want voice/manual commands for system navigation (Home, Recent Apps, Back, Notification Shade, Quick Settings).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Privacy pledge",
                        tint = HudCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Privacy guarantee: canRetrieveWindowContent is disabled. Jarvis never reads passwords, banking screens, or background events.",
                        style = MaterialTheme.typography.bodySmall,
                        color = HudCyan
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onOpenSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                    colors = ButtonDefaults.buttonColors(containerColor = HudCyan, contentColor = HudOnCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("accessibility_settings_button")
                ) {
                    Text(
                        if (telemetry.accessibilityEnabled) {
                            "Manage / Disable Accessibility Service"
                        } else {
                            "Enable Accessibility Service in Settings"
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "ACTIVE ACCESSIBILITY ACTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "HOME" to "Home",
                        "RECENTS" to "Recents",
                        "BACK" to "Back",
                        "NOTIFICATIONS" to "Notifications",
                        "QUICK_SETTINGS" to "Quick Settings"
                    ).forEach { (actionKey, label) ->
                        FilledTonalButton(
                            onClick = { onPerformAccessibilityAction(actionKey) },
                            enabled = telemetry.accessibilityEnabled
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        }

        // 2. Notification Listener & Voice Safety Preferences
        item {
            HudPanelCard(borderColor = HudCobalt) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = HudCobalt)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "NOTIFICATION & VOICE POLICY",
                            style = MaterialTheme.typography.labelMedium,
                            color = HudCobalt
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = HudCyan)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Spoken Voice Responses (TTS)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Jarvis speaks verification results aloud",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = userPrefs.voiceResponsesEnabled,
                        onCheckedChange = onToggleVoiceResponses,
                        modifier = Modifier.testTag("tts_toggle_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = HudEmerald)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Confirm Sensitive Changes", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Require confirmation before DND, calls, or SMS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = userPrefs.confirmSensitiveActions,
                        onCheckedChange = onToggleConfirmSensitive,
                        modifier = Modifier.testTag("confirm_sensitive_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onOpenSystemSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (telemetry.notificationListenerEnabled) {
                            "Notification Reader: Enabled (Tap to Manage)"
                        } else {
                            "Grant Notification Listener Access"
                        }
                    )
                }
            }
        }

        // 3. Full Android Permission Matrix
        item {
            Text(
                text = "PERMISSION AVAILABILITY MATRIX",
                style = MaterialTheme.typography.labelMedium,
                color = HudCyan
            )
        }

        items(state.permissions, key = { it.id }) { perm ->
            PermissionMatrixRow(
                item = perm,
                onAction = {
                    if (perm.runtimePermission != null) {
                        onRequestRuntimePermission(perm.runtimePermission)
                    } else {
                        val target = when (perm.id) {
                            "write_settings" -> Settings.ACTION_MANAGE_WRITE_SETTINGS
                            "dnd_policy" -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
                            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
                            "notification_listener" -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                            else -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                        }
                        onOpenSystemSettings(target)
                    }
                }
            )
        }
    }
}

@Composable
private fun PermissionMatrixRow(
    item: PermissionStatusItem,
    onAction: () -> Unit
) {
    HudPanelCard(
        borderColor = if (item.isGranted) HudEmerald else HudAmber
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (item.isGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = if (item.isGranted) "Granted" else "Not granted",
                    tint = if (item.isGranted) HudEmerald else HudAmber,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        item.purpose,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (!item.isGranted) {
                FilledTonalButton(onClick = onAction) {
                    Text(if (item.isSpecialSystemAccess) "Settings" else "Grant")
                }
            } else {
                Text(
                    text = "GRANTED",
                    style = MaterialTheme.typography.labelSmall,
                    color = HudEmerald
                )
            }
        }
    }
}
