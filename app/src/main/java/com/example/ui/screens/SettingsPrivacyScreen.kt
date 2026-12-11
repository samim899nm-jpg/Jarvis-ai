package com.example.ui.screens

import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.local.JarvisUserPreferences
import com.example.model.DeviceTelemetry
import com.example.security.StoredApiKeySummary
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.HudCrimson
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPrivacyScreen(
    prefs: JarvisUserPreferences,
    telemetry: DeviceTelemetry,
    keySummary: StoredApiKeySummary,
    chatMessageCount: Int,
    actionLogCount: Int,
    buildMemoryExportJson: () -> String,
    onToggleVoiceResponses: (Boolean) -> Unit,
    onToggleConfirmSensitive: (Boolean) -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleStrictPrivacy: (Boolean) -> Unit,
    onOpenPermissionCenter: () -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    onNavigateRoute: (String) -> Unit,
    onClearChatMemory: () -> Unit,
    onClearActionLogs: () -> Unit,
    onWipeApiKeys: () -> Unit,
    onResetAllSettings: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalJarvisTheme.current
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val exportMemoryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = buildMemoryExportJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                statusNotice = "Exported memory backup (API keys excluded for security)."
            }.onFailure {
                statusNotice = "Export failed: ${it.message}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeonGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Settings & Privacy Center", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "JARVIS AI v2.0 Ultimate • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.primaryNeon
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { onNavigateRoute("voice") }) { Text("Voice & Personality") }
                OutlinedButton(onClick = { onNavigateRoute("avatar") }) { Text("3D Avatar Studio") }
                OutlinedButton(onClick = { onNavigateRoute("models") }) { Text("AI Models & Keys") }
                OutlinedButton(onClick = { onNavigateRoute("themes") }) { Text("Themes & Particles") }
            }
        }

        // Permissions & System Access
        NeonGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Permissions & System Services", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Accessibility: ${if (telemetry.accessibilityEnabled) "Connected" else "Off"} • Notification Listener: ${if (telemetry.notificationListenerEnabled) "Connected" else "Off"} • Write Settings: ${if (telemetry.canWriteSettings) "Granted" else "Off"}",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenPermissionCenter) {
                    Text("Open Permission Center")
                }
                OutlinedButton(onClick = { onOpenSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }) {
                    Text("Accessibility")
                }
            }
        }

        // Assistant & Privacy Controls
        NeonGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Privacy & Safety Guardrails", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(8.dp))

            SettingSwitchRow(
                title = "Spoken Female AI Responses",
                subtitle = "Read replies aloud with synchronized 3D lip-sync.",
                checked = prefs.voiceResponsesEnabled,
                onCheckedChange = onToggleVoiceResponses
            )
            SettingSwitchRow(
                title = "Confirm Sensitive Device Actions",
                subtitle = "Prompt before calling contacts, sending SMS, or toggling DND.",
                checked = prefs.confirmSensitiveActions,
                onCheckedChange = onToggleConfirmSensitive
            )
            SettingSwitchRow(
                title = "Persist Local Conversation Memory",
                subtitle = "Store chat messages locally in encrypted device app storage ($chatMessageCount saved).",
                checked = prefs.saveChatHistory,
                onCheckedChange = onToggleSaveHistory
            )
            SettingSwitchRow(
                title = "Strict Privacy Mode",
                subtitle = "Disables optional cloud chat logging and masks diagnostics.",
                checked = prefs.privacyStrictMode,
                onCheckedChange = onToggleStrictPrivacy
            )
        }

        // Data Management & Export
        NeonGlassCard {
            Text("Data Export & Cleanup", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Saved Chat Messages: $chatMessageCount • Device Action Logs: $actionLogCount • Gemini Key: ${if (keySummary.hasGeminiKey) "Set" else "None"} • OpenRouter Key: ${if (keySummary.hasOpenRouterKey) "Set" else "None"}",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { exportMemoryLauncher.launch("jarvis_memory_backup.json") }) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export Memory")
                }
                OutlinedButton(onClick = {
                    onClearChatMemory()
                    statusNotice = "Cleared conversation memory."
                }) {
                    Text("Clear Chat Memory")
                }
                OutlinedButton(onClick = {
                    onClearActionLogs()
                    statusNotice = "Cleared action log history."
                }) {
                    Text("Clear Logs")
                }
                OutlinedButton(onClick = {
                    onWipeApiKeys()
                    statusNotice = "Wiped stored API keys from Keystore vault."
                }) {
                    Text("Wipe API Keys", color = HudCrimson)
                }
                OutlinedButton(onClick = {
                    onResetAllSettings()
                    statusNotice = "Reset all theme, voice, and AI preferences to defaults."
                }) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = HudCrimson)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Settings", color = HudCrimson)
                }
            }
            statusNotice?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = HudEmerald)
            }
        }

        NeonGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Diagnostics & About JARVIS", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "JARVIS AI — Ultimate Iron Man Edition (v2.0 Ultimate). Built with Jetpack Compose Material 3, OpenGL ES 3.0 glTF 2.0 3D Avatar, Android TextToSpeech/SpeechRecognizer, CameraX, MediaProjection, Room, and Android Keystore AES-GCM.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
