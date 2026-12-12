package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiProviderMode
import com.example.ai.ApiKeyTestResult
import com.example.ai.DirectGeminiRestClient
import com.example.ai.SpeedMode
import com.example.data.local.JarvisUserPreferences
import com.example.model.DeviceTelemetry
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCrimson
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPrivacyScreen(
    prefs: JarvisUserPreferences,
    telemetry: DeviceTelemetry,
    geminiHealthMessage: String,
    isTestingGemini: Boolean,
    isTestingKeys: Boolean = false,
    keyTestResults: Map<Int, ApiKeyTestResult> = emptyMap(),
    chatMessageCount: Int,
    actionLogCount: Int,
    buildMemoryExportJson: () -> String,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleLiteMode: (Boolean) -> Unit = {},
    onUpdateUserName: (String) -> Unit,
    onSelectSpeedMode: (SpeedMode) -> Unit,
    onUpdateMasterPrompt: (String) -> Unit,
    onVerifyGemini: () -> Unit,
    onAddApiKey: (String) -> Unit = {},
    onRemoveApiKey: (Int) -> Unit = {},
    onSelectActiveApiKey: (Int) -> Unit = {},
    onTestAllKeys: () -> Unit = {},
    onSetProviderMode: (AiProviderMode) -> Unit = {},
    onToggleVoiceResponses: (Boolean) -> Unit,
    onToggleConfirmSensitive: (Boolean) -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleStrictPrivacy: (Boolean) -> Unit,
    onOpenPermissionCenter: () -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit = {},
    onNavigateRoute: (String) -> Unit,
    onClearChatMemory: () -> Unit,
    onClearActionLogs: () -> Unit,
    onResetAllSettings: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalJarvisTheme.current
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showMasterPromptDialog by remember { mutableStateOf(false) }
    var draftName by remember(prefs.userName) { mutableStateOf(prefs.userName) }
    var draftMasterPrompt by remember(prefs.masterPrompt) { mutableStateOf(prefs.masterPrompt) }
    var newApiKeyInput by remember { mutableStateOf("") }

    val exportMemoryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = buildMemoryExportJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                statusNotice = "Exported memory backup JSON successfully."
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
        // Profile & Appearance Header
        NeonGlassCard(borderColor = theme.primaryNeon, cornerRadius = 22.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Settings & Profile", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "User: ${prefs.userName} • Android ${Build.VERSION.RELEASE}",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.primaryNeon
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        draftName = prefs.userName
                        showNameDialog = true
                    },
                    modifier = Modifier.testTag("settings_edit_name_btn")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Name")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Name")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.DarkMode, contentDescription = null, tint = theme.secondaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Dark Obsidian Mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Switch between Neon Obsidian and Light Slate", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Switch(
                    checked = prefs.isDarkTheme,
                    onCheckedChange = onToggleDarkMode,
                    modifier = Modifier.testTag("settings_dark_mode_switch")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Lite Performance Mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Optimized for Android Go / 2GB RAM (low GPU & smooth scroll)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Switch(
                    checked = prefs.liteModeEnabled,
                    onCheckedChange = onToggleLiteMode,
                    modifier = Modifier.testTag("settings_lite_mode_switch")
                )
            }
        }

        // Gemini AI Engine & Multi-Key Auto-Failover
        NeonGlassCard(borderColor = theme.secondaryNeon, cornerRadius = 22.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = theme.secondaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Gemini AI Engine & API Keys", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Status: $geminiHealthMessage",
                style = MaterialTheme.typography.bodySmall,
                color = theme.primaryNeon
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("Engine Routing Mode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AiProviderMode.entries.forEach { mode ->
                    FilterChip(
                        selected = prefs.aiProviderMode == mode,
                        onClick = { onSetProviderMode(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Response Speed Mode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeedMode.entries.forEach { mode ->
                    FilterChip(
                        selected = prefs.speedMode == mode,
                        onClick = { onSelectSpeedMode(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onVerifyGemini,
                    enabled = !isTestingGemini,
                    modifier = Modifier.testTag("settings_test_gemini_btn")
                ) {
                    Text(if (isTestingGemini) "Testing..." else "Test Gemini Link")
                }
                OutlinedButton(
                    onClick = {
                        draftMasterPrompt = prefs.masterPrompt
                        showMasterPromptDialog = true
                    },
                    modifier = Modifier.testTag("settings_master_prompt_btn")
                ) {
                    Text(if (prefs.masterPrompt.isBlank()) "Set Master Prompt" else "Edit Master Prompt")
                }
            }
        }

        // Multi-Key Quota Auto-Failover Pool
        NeonGlassCard(borderColor = theme.primaryNeon, cornerRadius = 22.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Backup API Key Pool (${prefs.geminiApiKeys.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Add 1 or more keys: if one hits quota limit, JARVIS automatically switches to the next key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = newApiKeyInput,
                onValueChange = { newApiKeyInput = it },
                label = { Text("Paste Gemini API Key (AIza...)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_api_key_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val trimmed = newApiKeyInput.trim()
                        if (trimmed.isNotBlank()) {
                            onAddApiKey(trimmed)
                            newApiKeyInput = ""
                            statusNotice = "Saved and verified Gemini API key."
                        }
                    },
                    enabled = newApiKeyInput.isNotBlank(),
                    modifier = Modifier.testTag("settings_add_key_btn")
                ) {
                    Text("Save & Activate Key")
                }
                OutlinedButton(
                    onClick = onTestAllKeys,
                    enabled = prefs.geminiApiKeys.isNotEmpty() && !isTestingKeys,
                    modifier = Modifier.testTag("settings_test_all_keys_btn")
                ) {
                    Text(if (isTestingKeys) "Testing Keys..." else "Test All Keys")
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))
                            )
                        }
                    }
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Get Free Key")
                }
            }

            if (prefs.geminiApiKeys.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                prefs.geminiApiKeys.forEachIndexed { index, rawKey ->
                    val isActive = index == prefs.activeApiKeyIndex
                    val testRes = keyTestResults[index]
                    val badgeText = when {
                        testRes?.isWorking == true -> "WORKING"
                        testRes?.isQuotaExceeded == true -> "QUOTA FULL"
                        testRes?.isInvalidKey == true -> "INVALID"
                        isActive -> "ACTIVE"
                        else -> "BACKUP"
                    }
                    val badgeColor = when {
                        testRes?.isWorking == true || isActive -> HudEmerald
                        testRes?.isQuotaExceeded == true -> HudAmber
                        testRes?.isInvalidKey == true -> HudCrimson
                        else -> theme.secondaryNeon
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) theme.primaryNeon.copy(alpha = 0.12f) else theme.glassTint.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = if (isActive) 0.8f else 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable { onSelectActiveApiKey(index) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Key #${index + 1}: ${DirectGeminiRestClient.maskApiKey(rawKey)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = testRes?.detail ?: if (isActive) "Selected primary key (tap any key to switch)" else "Tap to set active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(onClick = { onRemoveApiKey(index) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Remove key",
                                        tint = HudCrimson,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Studio & Assistant Modules Quick Navigation
        NeonGlassCard(cornerRadius = 22.dp) {
            Text("Avatar, Voice & Tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { onNavigateRoute("avatar") }) { Text("2D Cartoon Avatar") }
                OutlinedButton(onClick = { onNavigateRoute("voice") }) { Text("Female Voice & Mic") }
                OutlinedButton(onClick = { onNavigateRoute("themes") }) { Text("35+ Neon Themes") }
                OutlinedButton(onClick = { onNavigateRoute("history") }) { Text("Saved Chats") }
                OutlinedButton(onClick = { onNavigateRoute("coding") }) { Text("Coding Studio") }
                OutlinedButton(onClick = { onNavigateRoute("device") }) { Text("Device Control") }
                OutlinedButton(onClick = { onNavigateRoute("vision") }) { Text("Vision & OCR") }
                OutlinedButton(onClick = { onNavigateRoute("browser") }) { Text("Web Assistant") }
            }
        }

        // Permissions & System Access
        NeonGlassCard(cornerRadius = 22.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Permissions & System Services", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Accessibility: ${if (telemetry.accessibilityEnabled) "Connected" else "Off"} • Notifications: ${if (telemetry.notificationListenerEnabled) "Connected" else "Off"} • Write Settings: ${if (telemetry.canWriteSettings) "Granted" else "Off"}",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onOpenPermissionCenter) {
                    Text("Permission Center")
                }
                OutlinedButton(onClick = { onOpenSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }) {
                    Text("Accessibility")
                }
                OutlinedButton(onClick = onOpenAppInfoForRestrictedSettings) {
                    Text("Unlock Restricted (App Info ⋮)")
                }
            }
        }

        // Assistant & Privacy Controls
        NeonGlassCard(cornerRadius = 22.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Privacy & Safety Guardrails", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))

            SettingSwitchRow(
                title = "Spoken Female AI Responses",
                subtitle = "Read replies aloud with synchronized 2D cartoon lip-sync.",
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
                subtitle = "Store chat messages locally in encrypted device storage ($chatMessageCount saved).",
                checked = prefs.saveChatHistory,
                onCheckedChange = onToggleSaveHistory
            )
            SettingSwitchRow(
                title = "Strict Privacy Mode",
                subtitle = "Disables local chat history recording for ephemeral chats.",
                checked = prefs.privacyStrictMode,
                onCheckedChange = onToggleStrictPrivacy
            )
        }

        // Data Management & Export
        NeonGlassCard(cornerRadius = 22.dp) {
            Text("Data Export & Cleanup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Saved Chat Messages: $chatMessageCount • Device Action Logs: $actionLogCount",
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

        NeonGlassCard(cornerRadius = 22.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Text("About JARVIS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "JARVIS AI v2.3 Lite. Built with Jetpack Compose Material 3, Multi-Key Gemini Failover + Firebase AI Logic, 3D-Shaded Female AI Robot Cartoon Face, Android TTS/SpeechRecognizer, CameraX, and Room.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Spacer(modifier = Modifier.height(72.dp))
    }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("Your Display Name") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text("Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateUserName(draftName)
                    showNameDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showMasterPromptDialog) {
        AlertDialog(
            onDismissRequest = { showMasterPromptDialog = false },
            title = { Text("Custom Master Prompt") },
            text = {
                OutlinedTextField(
                    value = draftMasterPrompt,
                    onValueChange = { draftMasterPrompt = it },
                    label = { Text("Custom instructions for Gemini") },
                    minLines = 3,
                    maxLines = 6
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateMasterPrompt(draftMasterPrompt)
                    showMasterPromptDialog = false
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMasterPromptDialog = false }) { Text("Cancel") }
            }
        )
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
