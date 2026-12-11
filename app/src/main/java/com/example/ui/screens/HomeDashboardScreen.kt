package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.avatar.AvatarViewport
import com.example.data.local.ConversationMessageEntity
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarState
import com.example.model.DeviceTelemetry
import com.example.ui.components.JarvisAiCoreCanvas
import com.example.ui.components.JarvisCoreState
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.TelemetryTile
import com.example.ui.components.VoiceReactorButton
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.JarvisThemeCatalog
import com.example.ui.theme.LocalJarvisTheme
import com.example.voice.FemaleVoiceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardScreen(
    commandInput: String,
    telemetry: DeviceTelemetry,
    voiceState: FemaleVoiceUiState,
    avatarState: AvatarState,
    coreState: JarvisCoreState,
    avatarConfig: AvatarAppearanceConfig,
    activeThemeId: String,
    activeAiLabel: String,
    recentMessages: List<ConversationMessageEntity>,
    onCommandChanged: (String) -> Unit,
    onSubmitCommand: (String) -> Unit,
    onToggleVoice: () -> Unit,
    onSelectThemeQuick: (String) -> Unit,
    onNavigateRoute: (String) -> Unit,
    onAvatarTapped: () -> Unit
) {
    val theme = LocalJarvisTheme.current
    val quickThemes = JarvisThemeCatalog.allThemes.take(6)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Centerpiece: Real 3D Female Avatar + JARVIS AI Core
        NeonGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "JARVIS AI // v2.0 ULTIMATE",
                        style = MaterialTheme.typography.labelMedium,
                        color = theme.primaryNeon,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Female Holographic Assistant",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Brain: $activeAiLabel • Voice: ${voiceState.selectedLanguage.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                JarvisAiCoreCanvas(
                    state = coreState,
                    size = 76.dp,
                    audioEnvelope = maxOf(voiceState.liveLipSyncLevel, voiceState.rmsLevel),
                    showLabel = false
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(275.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(theme.bgTop.copy(alpha = 0.55f))
            ) {
                AvatarViewport(
                    avatarState = avatarState,
                    lipSyncLevel = voiceState.liveLipSyncLevel,
                    appearance = avatarConfig,
                    onToggleFullscreen = { onNavigateRoute("avatar") },
                    onAvatarTapped = onAvatarTapped,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VoiceReactorButton(
                    isListening = voiceState.isListening,
                    rmsLevel = voiceState.rmsLevel,
                    onClick = onToggleVoice
                )
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = onCommandChanged,
                    label = { Text("Ask JARVIS or give a device command") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = { onSubmitCommand(commandInput) },
                            modifier = Modifier.testTag("home_send_command_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send command", tint = theme.primaryNeon)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_command_input")
                )
            }
            if (voiceState.partialTranscript.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Heard: \"${voiceState.partialTranscript}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = HudEmerald
                )
            }
        }

        // Quick Module Shortcuts
        NeonGlassCard {
            Text("Command & Module Shortcuts", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = { onNavigateRoute("vision") },
                    label = { Text("Vision & Screen") },
                    leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { onNavigateRoute("coding") },
                    label = { Text("Coding Studio") },
                    leadingIcon = { Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { onNavigateRoute("device") },
                    label = { Text("Device Control") },
                    leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { onNavigateRoute("browser") },
                    label = { Text("Web Assistant") },
                    leadingIcon = { Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { onNavigateRoute("avatar") },
                    label = { Text("3D Avatar Studio") },
                    leadingIcon = { Icon(Icons.Default.Face, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { onNavigateRoute("models") },
                    label = { Text("AI Models") },
                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
        }

        // Live Device Telemetry Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryTile(
                title = "Power",
                value = "${telemetry.batteryPercent}%",
                subtitle = if (telemetry.isCharging) "Charging" else "Nominal",
                icon = Icons.Default.BatteryChargingFull,
                accentColor = if (telemetry.batteryPercent < 20) HudAmber else HudEmerald,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onNavigateRoute("device") }
            )
            TelemetryTile(
                title = "Network",
                value = telemetry.networkType,
                subtitle = telemetry.wifiStatusLabel,
                icon = Icons.Default.Wifi,
                accentColor = theme.primaryNeon,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onNavigateRoute("device") }
            )
        }

        // Quick Theme Switcher
        NeonGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Quick Neon Themes (36+)", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Open Studio",
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.primaryNeon,
                    modifier = Modifier.clickable { onNavigateRoute("themes") }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickThemes.forEach { t ->
                    FilterChip(
                        selected = t.id == activeThemeId,
                        onClick = { onSelectThemeQuick(t.id) },
                        label = { Text(t.name) }
                    )
                }
            }
        }

        // Recent AI Activity Snippet
        if (recentMessages.isNotEmpty()) {
            NeonGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Assistant Briefing", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Open Chat",
                        style = MaterialTheme.typography.labelMedium,
                        color = theme.primaryNeon,
                        modifier = Modifier.clickable { onNavigateRoute("chat") }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                recentMessages.takeLast(3).forEach { msg ->
                    Text(
                        text = "${if (msg.role == "user") "You" else "JARVIS"}: ${msg.content}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (msg.role == "user") MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 3
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}
