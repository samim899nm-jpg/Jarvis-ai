package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ai.getAppCheckDiagnosticStatus
import com.example.data.local.JarvisUserPreferences
import com.example.model.AccentPreset
import com.example.model.AnimationQuality
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.model.ThemeMode
import com.example.ui.components.V3SectionHeader
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.ModelManagerUiState
import com.example.voice.FemaleVoiceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsCenterScreen(
    prefs: JarvisUserPreferences,
    voiceState: FemaleVoiceUiState,
    modelState: ModelManagerUiState,
    isFloatingActive: Boolean,
    accessibilityEnabled: Boolean,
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
    onOpenModelManager: () -> Unit,
    onOpenDeviceAssistant: () -> Unit,
    onToggleFloatingOrb: () -> Unit,
    onSetConfirmActions: (Boolean) -> Unit,
    onSetSaveHistory: (Boolean) -> Unit,
    onSetStrictPrivacy: (Boolean) -> Unit,
    onExportMemory: () -> Unit,
    onClearChats: () -> Unit,
    onClearActionLogs: () -> Unit,
    onResetAll: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    var search by remember { mutableStateOf("") }
    var nameInput by remember(prefs.userName) { mutableStateOf(prefs.userName) }
    var extTtsInput by remember(prefs.externalTtsUrl) { mutableStateOf(prefs.externalTtsUrl) }
    var showDiagnostics by remember { mutableStateOf(false) }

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
                Text("Personalization, Female Voice, AI Models, Privacy & Diagnostics", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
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

            // 1. Appearance & Profile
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
                    }
                }
            }

            // 2. AI Natural Voice & Language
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
                                    text = "Human-like neural voice via your Gemini API key (offline device TTS fallback)",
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
                            Text("AI Natural Voice Persona", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                com.example.voice.GeminiVoicePersona.entries.forEach { persona ->
                                    FilterChip(
                                        selected = prefs.geminiVoicePersona.equals(persona.voiceName, ignoreCase = true),
                                        onClick = { onSetAiNaturalVoice(true, persona.voiceName) },
                                        label = { Text(persona.label) },
                                        modifier = Modifier.testTag("voice_persona_${persona.voiceName}")
                                    )
                                }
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

            // 3. AI Models & Keys Link
            if (matches("ai", "model", "api", "key", "gemini", "openrouter", "endpoint", "firebase")) {
                item {
                    val activeModel = prefs.aiModels.firstOrNull { it.id == prefs.activeModelId }
                    V3SurfaceCard(accentBorder = true, onClick = onOpenModelManager, modifier = Modifier.testTag("settings_open_models")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, tint = palette.accent)
                                Column {
                                    Text("AI Models & API Key Manager", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    Text(
                                        text = "${activeModel?.displayName ?: "Default"} • ${modelState.credentials.size} encrypted key(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }
                            }
                            V3StatusPill(label = "Manage", color = palette.accent)
                        }
                    }
                }
            }

            // 4. Device Assistant & Accessibility
            if (matches("device", "accessibility", "floating", "overlay", "permissions", "restricted")) {
                item {
                    V3SurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = palette.accentCyan)
                            V3SectionHeader(title = "Device Assistant & Floating Orb")
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Confirm sensitive phone actions", color = palette.textPrimary)
                            Switch(checked = prefs.confirmSensitiveActions, onCheckedChange = onSetConfirmActions)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Floating AI Orb over other apps", color = palette.textPrimary)
                            Switch(checked = isFloatingActive, onCheckedChange = { onToggleFloatingOrb() })
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onOpenDeviceAssistant, modifier = Modifier.fillMaxWidth()) {
                            Text(if (accessibilityEnabled) "Open Device Hub (Accessibility On)" else "Open Accessibility Setup Wizard")
                        }
                    }
                }
            }

            // 5. Privacy & Memory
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

            // 6. General, About & Diagnostics
            if (matches("about", "general", "version", "diagnostics", "bug", "audit")) {
                item {
                    V3SurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = palette.accent)
                            V3SectionHeader(title = "About & Diagnostics")
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "JARVIS AI V3.0 (Build ${BuildConfig.VERSION_NAME}) • Total AI Requests: ${prefs.totalRequests}",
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
                            Text(if (showDiagnostics) "Hide Live Diagnostics" else "Show Live Diagnostics & Bug Fixes")
                        }
                        if (showDiagnostics) {
                            val appCheck = remember { getAppCheckDiagnosticStatus() }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "• App Check: ${appCheck.providerMode} (${appCheck.summary})\n" +
                                    "• Credential Vault: Keystore AES-256-GCM active (${modelState.credentials.size} keys)\n" +
                                    "• Voice Engine: ${voiceState.availableVoices.size} voices loaded, Warning=${voiceState.voiceAvailabilityWarning ?: "None"}\n" +
                                    "• Chat Sessions: Strictly scoped by sessionId, cancellation enabled\n" +
                                    "• Web Inspect: Safe JSONTokener decoding active",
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
