package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.JarvisMemoryEntity
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.ReminderEntity
import com.example.model.AccentPreset
import com.example.model.AnimationQuality
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.model.ThemeMode
import com.example.services.JarvisTaskNotifier
import com.example.services.VoiceForegroundServiceState
import com.example.ui.components.ApiKeyPortalLinksSection
import com.example.ui.components.V3SectionHeader
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.KeyConnectionStatus
import com.example.viewmodel.ModelManagerUiState
import com.example.voice.FemaleVoiceUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsCenterScreen(
    prefs: JarvisUserPreferences,
    voiceState: FemaleVoiceUiState,
    modelState: ModelManagerUiState,
    reminders: List<ReminderEntity> = emptyList(),
    isFloatingActive: Boolean,
    accessibilityEnabled: Boolean,
    onSaveGeminiKey: (String) -> Unit = {},
    onRetryGeminiConnection: () -> Unit = {},
    onRemoveKeyAndClearAll: () -> Unit = {},
    onScheduleReminder: (title: String, message: String, delayMinutes: Int) -> Unit = { _, _, _ -> },
    onDeleteReminder: (Long) -> Unit = {},
    onSetUserName: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentPreset: (AccentPreset) -> Unit,
    onSetAnimationQuality: (AnimationQuality) -> Unit,
    onSetCompactChat: (Boolean) -> Unit,
    onSetLiteMode: (Boolean) -> Unit = {},
    onSetPersonality: (AssistantPersonality) -> Unit,
    onSetVoiceResponses: (Boolean) -> Unit,
    onSetAiNaturalVoice: (Boolean, String) -> Unit = { _, _ -> },
    onUpdateVoice: (AssistantLanguage, String, Float, Float, Float, String) -> Unit,
    onPreviewVoice: () -> Unit,
    onRefreshVoices: () -> Unit,
    onInstallVoiceData: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onOpenDeviceAssistant: () -> Unit,
    onToggleFloatingOrb: () -> Unit,
    onSetConfirmActions: (Boolean) -> Unit,
    onSetSaveHistory: (Boolean) -> Unit,
    onSetStrictPrivacy: (Boolean) -> Unit,
    onExportMemory: () -> Unit,
    onClearChats: () -> Unit,
    onClearActionLogs: () -> Unit,
    onResetAll: () -> Unit,
    fgVoiceServiceState: VoiceForegroundServiceState = VoiceForegroundServiceState(),
    onSetAlwaysListen: (Boolean) -> Unit = {},
    onOpenBatteryOptimization: () -> Unit = {},
    onSetActionConfirmationRules: (
        messages: Boolean?,
        calls: Boolean?,
        purchases: Boolean?,
        deletions: Boolean?,
        permissions: Boolean?,
        personalShare: Boolean?
    ) -> Unit = { _, _, _, _, _, _ -> },
    onOpenPermissions: () -> Unit = {},
    onOpenCapabilities: () -> Unit = {},
    memories: List<JarvisMemoryEntity> = emptyList(),
    onAddMemory: (String) -> Unit = {},
    onDeleteMemory: (Long) -> Unit = {},
    onClearMemories: () -> Unit = {},
    onOpenVoiceStudio: () -> Unit = {},
    onSetVoiceGender: (com.example.model.VoiceGenderProfile) -> Unit = {},
    onSetSplashEnabled: (Boolean) -> Unit = {},
    onOpenFloatingAssistant: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var nameInput by remember(prefs.userName) { mutableStateOf(prefs.userName) }
    var extTtsInput by remember(prefs.externalTtsUrl) { mutableStateOf(prefs.externalTtsUrl) }
    var geminiKeyInput by remember { mutableStateOf("") }
    var memoryInput by remember { mutableStateOf("") }
    var reminderTitle by remember { mutableStateOf("") }
    var reminderDelayMin by remember { mutableIntStateOf(5) }
    var showDiagnostics by remember { mutableStateOf(false) }

    var hasNotifPerm by remember { mutableStateOf(JarvisTaskNotifier.hasNotificationPermission(context)) }
    var notifDeniedHint by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
        notifDeniedHint = !granted
    }

    fun matches(vararg keywords: String): Boolean =
        search.isBlank() || keywords.any { it.contains(search, ignoreCase = true) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("Settings", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                Text("Gemini API Key, Notifications, Reminders, Voice & Privacy", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().testTag("settings_search_input"),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search settings...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
            }

            // 1. Primary Gemini API Key Setup (ONLY setup step required)
            if (matches("api", "key", "gemini", "connect", "remove")) {
                item(key = "settings_gemini_key_card") {
                    val statusColor = when (modelState.connectionStatus) {
                        KeyConnectionStatus.CONNECTED -> palette.accent
                        KeyConnectionStatus.CONNECTING -> palette.accentCyan
                        KeyConnectionStatus.ERROR -> palette.danger
                        KeyConnectionStatus.NO_KEY -> palette.warning
                    }
                    val statusLabel = when (modelState.connectionStatus) {
                        KeyConnectionStatus.CONNECTED -> modelState.activeModelDisplayName.ifBlank { "Connected" }
                        KeyConnectionStatus.CONNECTING -> "Connecting..."
                        KeyConnectionStatus.ERROR -> "Error"
                        KeyConnectionStatus.NO_KEY -> "Not Connected"
                    }

                    V3SurfaceCard(elevated = true, accentBorder = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Key, contentDescription = null, tint = palette.accent)
                                V3SectionHeader(title = "Gemini API Key")
                            }
                            V3StatusPill(label = statusLabel, color = statusColor)
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Paste any AI API key (Gemini, OpenAI, Groq, OpenRouter, Claude, DeepSeek, etc.). Jarvis auto-detects the provider and switches past slow-thinking models using your top 3.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        if (modelState.hasKey && modelState.maskedKey.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "${modelState.activeProviderType.shortName} • ${modelState.maskedKey}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = geminiKeyInput,
                            onValueChange = { geminiKeyInput = it },
                            label = { Text(if (modelState.hasKey) "Update API Key (Any Provider)" else "Enter Any AI API Key") },
                            placeholder = { Text("AIza... / sk-... / gsk_... / sk-or-... / sk-ant-...") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().testTag("settings_gemini_key_input"),
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    val clean = geminiKeyInput.trim()
                                    if (clean.isNotBlank()) {
                                        onSaveGeminiKey(clean)
                                        geminiKeyInput = ""
                                    }
                                },
                                enabled = geminiKeyInput.trim().isNotBlank() && !modelState.isValidating,
                                modifier = Modifier.weight(1f).testTag("settings_gemini_key_save_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                if (modelState.isValidating) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.onAccent)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Connecting...")
                                } else {
                                    Text("Save & Connect")
                                }
                            }

                            if (modelState.hasKey) {
                                OutlinedButton(
                                    onClick = onRetryGeminiConnection,
                                    enabled = !modelState.isValidating,
                                    modifier = Modifier.testTag("settings_retry_connection_btn")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry")
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = modelState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (modelState.connectionStatus) {
                                KeyConnectionStatus.CONNECTED -> palette.accent
                                KeyConnectionStatus.ERROR -> palette.danger
                                else -> palette.textSecondary
                            }
                        )

                        if (modelState.hasKey) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onRemoveKeyAndClearAll,
                                modifier = Modifier.fillMaxWidth().testTag("settings_remove_key_btn")
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = palette.danger, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Remove Key", color = palette.danger)
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        ApiKeyPortalLinksSection()
                    }
                }
            }

            // 2. Real-Time Notifications & Reminders
            if (matches("notification", "notifications", "reminder", "reminders", "alert", "alarm")) {
                item(key = "settings_notifications_reminders_card") {
                    V3SurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = palette.accentCyan)
                                V3SectionHeader(title = "Notifications & Reminders")
                            }
                            V3StatusPill(
                                label = if (hasNotifPerm) "Enabled" else "Off",
                                color = if (hasNotifPerm) palette.accent else palette.warning
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Jarvis shows heads-up notifications only when a reply finishes in the background or a reminder triggers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    modifier = Modifier.testTag("settings_enable_notifications_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                                ) {
                                    Text("Enable Notifications")
                                }
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }
                                    }
                                ) {
                                    Text("App Settings")
                                }
                            }
                            if (notifDeniedHint) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Notifications are optional — the app still works. To turn them on later, open Android Settings -> Apps -> Jarvis -> Notifications.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.warning,
                                    modifier = Modifier.testTag("settings_notif_denied_hint")
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Quick Reminder", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = reminderTitle,
                            onValueChange = { reminderTitle = it },
                            label = { Text("What should Jarvis remind you about?") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_reminder_title_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(1, 5, 15, 30, 60).forEach { mins ->
                                FilterChip(
                                    selected = reminderDelayMin == mins,
                                    onClick = { reminderDelayMin = mins },
                                    label = { Text("${mins}m") }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = {
                                val title = reminderTitle.trim().ifBlank { "Jarvis Reminder" }
                                onScheduleReminder(title, title, reminderDelayMin)
                                reminderTitle = ""
                            },
                            modifier = Modifier.fillMaxWidth().testTag("settings_set_reminder_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentCyan, contentColor = palette.onAccent)
                        ) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Set Reminder (${reminderDelayMin}m)")
                        }

                        if (reminders.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            reminders.take(5).forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (item.isCompleted) palette.textMuted else palette.textPrimary
                                        )
                                        Text(
                                            text = if (item.isCompleted) "Delivered" else "Scheduled for ${formatReminderTime(item.triggerAtMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteReminder(item.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reminder", tint = palette.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Appearance & Performance
            if (matches("appearance", "theme", "dark", "light", "accent", "orb", "animation", "lite", "compact", "name")) {
                item {
                    V3SurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = palette.accent)
                            V3SectionHeader(title = "Appearance & Performance")
                        }
                        Spacer(Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = nameInput,
                                onValueChange = { nameInput = it },
                                label = { Text("Your Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { onSetUserName(nameInput) },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) { Text("Save") }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Theme Mode", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { m ->
                                FilterChip(
                                    selected = prefs.themeMode == m,
                                    onClick = { onSetThemeMode(m) },
                                    label = { Text(m.label) },
                                    modifier = Modifier.testTag("theme_mode_${m.id}")
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Accent Color", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AccentPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = prefs.accentPreset == preset,
                                    onClick = { onSetAccentPreset(preset) },
                                    label = { Text(preset.label) }
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Orb & Motion Quality", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AnimationQuality.entries.forEach { q ->
                                FilterChip(
                                    selected = prefs.animationQuality == q,
                                    onClick = { onSetAnimationQuality(q) },
                                    label = { Text(q.label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Lite Mode (Low-End Devices)", color = palette.textPrimary)
                                Text(
                                    text = "Lightweight orb & fast touch response",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Switch(
                                checked = prefs.liteModeEnabled,
                                onCheckedChange = onSetLiteMode,
                                modifier = Modifier.testTag("settings_lite_mode_switch")
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Compact Chat Density", color = palette.textPrimary)
                            Switch(checked = prefs.compactChatMode, onCheckedChange = onSetCompactChat)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Animated Startup Splash", color = palette.textPrimary)
                            Switch(checked = prefs.splashEnabled, onCheckedChange = onSetSplashEnabled)
                        }
                    }
                }
            }

            // 4. AI Natural Voice & Language
            if (matches("voice", "natural", "ai", "persona", "aoede", "kore", "female", "tts", "bengali", "hindi", "english", "language", "pitch", "speed", "volume", "personality")) {
                item {
                    V3SurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = palette.accent)
                                Text("AI Natural Voice & Speech", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            }
                            Switch(checked = prefs.voiceResponsesEnabled, onCheckedChange = onSetVoiceResponses)
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Gemini AI Natural Voice", color = palette.textPrimary)
                                Text(
                                    text = "Uses discovered neural voice when available, with Android Neural TTS fallback",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Switch(
                                checked = prefs.aiNaturalVoiceEnabled,
                                onCheckedChange = { onSetAiNaturalVoice(it, prefs.geminiVoicePersona) },
                                modifier = Modifier.testTag("settings_ai_natural_voice_switch")
                            )
                        }

                        if (prefs.aiNaturalVoiceEnabled) {
                            Spacer(Modifier.height(8.dp))
                            Text("Voice Gender Preference", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.example.model.VoiceGenderProfile.entries.forEach { gender ->
                                    FilterChip(
                                        selected = prefs.voiceGender == gender,
                                        onClick = { onSetVoiceGender(gender) },
                                        label = { Text(gender.label) },
                                        modifier = Modifier.testTag("settings_voice_gender_${gender.id}")
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("AI Natural Voice Persona", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                com.example.voice.GeminiVoicePersona.forGender(prefs.voiceGender).forEach { persona ->
                                    FilterChip(
                                        selected = prefs.geminiVoicePersona.equals(persona.voiceName, ignoreCase = true),
                                        onClick = { onSetAiNaturalVoice(true, persona.voiceName) },
                                        label = { Text(persona.label) },
                                        modifier = Modifier.testTag("voice_persona_${persona.voiceName}")
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = onOpenVoiceStudio,
                                modifier = Modifier.fillMaxWidth().testTag("settings_open_voice_studio_btn")
                            ) {
                                Text("Open Full Voice Studio")
                            }
                        }

                        if (!voiceState.voiceAvailabilityWarning.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = voiceState.voiceAvailabilityWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.warning
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onInstallVoiceData) { Text("Install Voice Data") }
                                OutlinedButton(onClick = onOpenTtsSettings) { Text("TTS Engine") }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Language", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistantLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = prefs.language == lang,
                                    onClick = {
                                        onUpdateVoice(lang, prefs.voiceName, prefs.voicePitch, prefs.voiceSpeed, prefs.voiceVolume, prefs.externalTtsUrl)
                                    },
                                    label = { Text(lang.label) }
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Assistant Personality", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistantPersonality.entries.forEach { p ->
                                FilterChip(
                                    selected = prefs.personality == p,
                                    onClick = { onSetPersonality(p) },
                                    label = { Text(p.label) }
                                )
                            }
                        }

                        if (voiceState.availableVoices.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("Installed Female Voices", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                voiceState.availableVoices.take(12).forEach { v ->
                                    FilterChip(
                                        selected = voiceState.selectedVoiceName == v.name,
                                        onClick = {
                                            onUpdateVoice(prefs.language, v.name, prefs.voicePitch, prefs.voiceSpeed, prefs.voiceVolume, prefs.externalTtsUrl)
                                        },
                                        label = { Text(v.displayLabel) }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Speed (${"%.2f".format(prefs.voiceSpeed)}x) • Pitch (${"%.2f".format(prefs.voicePitch)})", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Slider(
                            value = prefs.voiceSpeed,
                            onValueChange = { onUpdateVoice(prefs.language, prefs.voiceName, prefs.voicePitch, it, prefs.voiceVolume, prefs.externalTtsUrl) },
                            valueRange = 0.7f..1.5f
                        )
                        Slider(
                            value = prefs.voicePitch,
                            onValueChange = { onUpdateVoice(prefs.language, prefs.voiceName, it, prefs.voiceSpeed, prefs.voiceVolume, prefs.externalTtsUrl) },
                            valueRange = 0.8f..1.35f
                        )

                        OutlinedTextField(
                            value = extTtsInput,
                            onValueChange = { extTtsInput = it },
                            label = { Text("Optional External Female TTS Endpoint URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onUpdateVoice(prefs.language, prefs.voiceName, prefs.voicePitch, prefs.voiceSpeed, prefs.voiceVolume, extTtsInput)
                                    onPreviewVoice()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Preview Voice")
                            }
                            OutlinedButton(onClick = onRefreshVoices) { Text("Reload Voices") }
                        }
                    }
                }
            }

            // 5. Device Assistant, Permissions, Capabilities & Always Listen
            if (matches("device", "accessibility", "floating", "overlay", "permissions", "capabilities", "always", "listen", "battery", "confirm", "safety")) {
                item {
                    V3SurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = palette.accentCyan)
                            V3SectionHeader(title = "Permissions, Always Listen & Safety")
                        }
                        Spacer(Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onOpenPermissions,
                                modifier = Modifier.weight(1f).testTag("settings_open_permissions_btn")
                            ) {
                                Text("Permissions")
                            }
                            OutlinedButton(
                                onClick = onOpenCapabilities,
                                modifier = Modifier.weight(1f).testTag("settings_open_capabilities_btn")
                            ) {
                                Text("Capabilities")
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Always Listen (Background Voice)", color = palette.textPrimary)
                                Text(
                                    text = "${fgVoiceServiceState.statusText} • Uses persistent notification (with Stop Listening) and may increase battery use.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Switch(
                                checked = prefs.alwaysListenEnabled,
                                onCheckedChange = onSetAlwaysListen,
                                modifier = Modifier.testTag("settings_always_listen_switch")
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenBatteryOptimization,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("settings_battery_opt_btn")
                        ) {
                            Text("Battery Optimization Exemption (Optional)")
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Floating AI Orb over other apps", color = palette.textPrimary)
                            Switch(checked = isFloatingActive, onCheckedChange = { onToggleFloatingOrb() })
                        }
                        OutlinedButton(
                            onClick = onOpenFloatingAssistant,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            Text("Configure Floating Assistant")
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Per-Action Confirmation Rules", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Confirm all sensitive actions", color = palette.textPrimary)
                            Switch(checked = prefs.confirmSensitiveActions, onCheckedChange = onSetConfirmActions)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sending messages & emails", color = palette.textSecondary)
                            Switch(
                                checked = prefs.confirmMessagesActions,
                                onCheckedChange = { onSetActionConfirmationRules(it, null, null, null, null, null) },
                                modifier = Modifier.testTag("settings_confirm_messages_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Making phone calls", color = palette.textSecondary)
                            Switch(
                                checked = prefs.confirmCallActions,
                                onCheckedChange = { onSetActionConfirmationRules(null, it, null, null, null, null) },
                                modifier = Modifier.testTag("settings_confirm_calls_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Payments & purchases", color = palette.textSecondary)
                            Switch(
                                checked = prefs.confirmPurchaseActions,
                                onCheckedChange = { onSetActionConfirmationRules(null, null, it, null, null, null) },
                                modifier = Modifier.testTag("settings_confirm_purchases_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Deleting files or data", color = palette.textSecondary)
                            Switch(
                                checked = prefs.confirmDeleteActions,
                                onCheckedChange = { onSetActionConfirmationRules(null, null, null, it, null, null) },
                                modifier = Modifier.testTag("settings_confirm_deletions_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Changing permissions & settings", color = palette.textSecondary)
                            Switch(
                                checked = prefs.confirmPermissionActions,
                                onCheckedChange = { onSetActionConfirmationRules(null, null, null, null, it, null) },
                                modifier = Modifier.testTag("settings_confirm_permissions_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sharing personal info", color = palette.textSecondary)
                            Switch(
                                checked = prefs.confirmPersonalShareActions,
                                onCheckedChange = { onSetActionConfirmationRules(null, null, null, null, null, it) },
                                modifier = Modifier.testTag("settings_confirm_share_switch")
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onOpenDeviceAssistant, modifier = Modifier.fillMaxWidth()) {
                            Text(if (accessibilityEnabled) "Open Device Hub (Accessibility On)" else "Open Accessibility Setup Wizard")
                        }
                    }
                }
            }

            // 6. Privacy & Memory
            if (matches("privacy", "history", "memory", "export", "delete", "clear", "reset")) {
                item {
                    V3SurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = palette.accent)
                            V3SectionHeader(title = "Privacy & Memory")
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Save conversation history", color = palette.textPrimary)
                            Switch(checked = prefs.saveChatHistory, onCheckedChange = onSetSaveHistory)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Ephemeral Privacy Mode", color = palette.textPrimary)
                            Switch(checked = prefs.privacyStrictMode, onCheckedChange = onSetStrictPrivacy)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onExportMemory, modifier = Modifier.weight(1f)) { Text("Export JSON") }
                            OutlinedButton(onClick = onClearChats, modifier = Modifier.weight(1f)) { Text("Clear Chats") }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onClearActionLogs, modifier = Modifier.weight(1f)) { Text("Clear Logs") }
                            OutlinedButton(onClick = onResetAll, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = palette.danger, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset App", color = palette.danger)
                            }
                        }
                    }
                }
            }

            // 6b. Permanent Long-Term Memory Vault
            if (matches("memory", "remember", "facts", "brain", "history", "profile")) {
                item(key = "settings_long_term_memory_card") {
                    V3SurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = palette.accentCyan)
                                V3SectionHeader(title = "Permanent Memory")
                            }
                            V3StatusPill(label = "${memories.size} saved", color = palette.accent)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Jarvis automatically remembers key facts from every chat page and never forgets them across sessions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = memoryInput,
                                onValueChange = { memoryInput = it },
                                label = { Text("Add a memory fact") },
                                placeholder = { Text("e.g., I prefer Bangla explanations") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_memory_input"),
                                shape = RoundedCornerShape(14.dp)
                            )
                            Button(
                                onClick = {
                                    val clean = memoryInput.trim()
                                    if (clean.isNotBlank()) {
                                        onAddMemory(clean)
                                        memoryInput = ""
                                    }
                                },
                                enabled = memoryInput.trim().length >= 3,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                                modifier = Modifier.testTag("settings_add_memory_btn")
                            ) {
                                Text("Save")
                            }
                        }
                        if (memories.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            memories.take(50).forEach { mem ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mem.content,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textPrimary
                                        )
                                        Text(
                                            text = mem.category.replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textMuted
                                        )
                                    }
                                    IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = palette.danger)
                                    }
                                }
                            }
                            if (memories.size > 1) {
                                Spacer(Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = onClearMemories,
                                    modifier = Modifier.fillMaxWidth().testTag("settings_clear_memories_btn")
                                ) {
                                    Text("Clear All Memories", color = palette.danger)
                                }
                            }
                        }
                    }
                }
            }

            // 7. General, About & Diagnostics
            if (matches("about", "general", "version", "diagnostics", "bug", "audit")) {
                item {
                    V3SurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = palette.accent)
                            V3SectionHeader(title = "About & Diagnostics")
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "JARVIS 5 (v${BuildConfig.VERSION_NAME}) • Total AI Requests: ${prefs.totalRequests}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showDiagnostics = !showDiagnostics },
                            modifier = Modifier.fillMaxWidth().testTag("settings_diagnostics_btn")
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (showDiagnostics) "Hide Diagnostics" else "Show Diagnostics")
                        }
                        OutlinedButton(
                            onClick = onOpenAbout,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("settings_open_about_btn")
                        ) {
                            Text("About JARVIS 5.0 & Capabilities")
                        }
                        if (showDiagnostics) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "• Key Vault: Android Keystore AES-256-GCM (${if (modelState.hasKey) "1 key stored" else "No key"})\n" +
                                    "• Provider / Auto Model: ${modelState.activeProviderType.shortName} • ${modelState.activeModelDisplayName.ifBlank { "Pending key verification" }}\n" +
                                    "• Permanent Memories: ${memories.size} saved\n" +
                                    "• Notifications: ${if (hasNotifPerm) "Granted (High Importance)" else "Denied (non-blocking)"}\n" +
                                    "• Voice Engine: ${voiceState.availableVoices.size} voices loaded\n" +
                                    "• Chat History: Multi-page sessions with fast-failover streaming",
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

private fun formatReminderTime(ts: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ts))
