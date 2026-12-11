package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AssistantLanguage
import com.example.services.VoiceForegroundServiceState
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.VoiceReactorButton
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme
import com.example.voice.FemaleVoiceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAssistantScreen(
    voiceState: FemaleVoiceUiState,
    fgServiceState: VoiceForegroundServiceState,
    overlayRunning: Boolean,
    onToggleListening: () -> Unit,
    onContinuousModeChanged: (Boolean) -> Unit,
    onUpdateVoiceSettings: (
        language: AssistantLanguage,
        voiceName: String,
        pitch: Float,
        speed: Float,
        volume: Float,
        externalUrl: String
    ) -> Unit,
    onPreviewVoice: () -> Unit,
    onPauseOrStopSpeech: () -> Unit,
    onReplaySpeech: () -> Unit,
    onRefreshVoices: () -> Unit,
    onStartForegroundService: () -> Unit,
    onStopForegroundService: () -> Unit,
    onToggleFloatingOverlay: () -> Unit,
    onSubmitTranscript: (String) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalJarvisTheme.current
    var externalUrl by remember(voiceState.externalTtsProviderUrl) {
        mutableStateOf(voiceState.externalTtsProviderUrl)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Universal Multilingual Speech Recognizer
        NeonGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Universal Voice Assistant", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (voiceState.isListening) "Listening live..." else "Tap microphone to speak",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (voiceState.isListening) HudEmerald else theme.primaryNeon
                        )
                    }
                }
                VoiceReactorButton(
                    isListening = voiceState.isListening,
                    rmsLevel = voiceState.rmsLevel,
                    onClick = onToggleListening
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { if (voiceState.isListening) voiceState.rmsLevel.coerceIn(0.05f, 1f) else voiceState.liveLipSyncLevel },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Continuous Conversation Mode", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Automatically listens again after JARVIS finishes speaking (supports voice interruption).",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = voiceState.continuousMode,
                    onCheckedChange = onContinuousModeChanged
                )
            }
            if (voiceState.partialTranscript.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Transcript: \"${voiceState.partialTranscript}\"", style = MaterialTheme.typography.bodySmall, color = HudEmerald)
            }
            voiceState.errorMessage?.let {
                Spacer(modifier = Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = HudAmber)
            }
        }

        // Female AI Voice Manager
        NeonGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Female AI Voice Manager", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = onRefreshVoices) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reload voices")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Conversation & TTS Language", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistantLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = voiceState.selectedLanguage == lang,
                        onClick = {
                            onUpdateVoiceSettings(
                                lang,
                                voiceState.selectedVoiceName,
                                voiceState.pitch,
                                voiceState.speed,
                                voiceState.volume,
                                externalUrl
                            )
                        },
                        label = { Text(lang.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPreviewVoice,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_preview_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview Female Voice")
                }
                OutlinedButton(
                    onClick = { if (voiceState.isSpeaking) onPauseOrStopSpeech() else onReplaySpeech() }
                ) {
                    Icon(
                        imageVector = if (voiceState.isSpeaking) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (voiceState.isSpeaking) "Stop" else "Replay")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Pitch: ${"%.2f".format(voiceState.pitch)}x", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = voiceState.pitch,
                onValueChange = {
                    onUpdateVoiceSettings(voiceState.selectedLanguage, voiceState.selectedVoiceName, it, voiceState.speed, voiceState.volume, externalUrl)
                },
                valueRange = 0.7f..1.45f
            )

            Text("Speaking Speed: ${"%.2f".format(voiceState.speed)}x", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = voiceState.speed,
                onValueChange = {
                    onUpdateVoiceSettings(voiceState.selectedLanguage, voiceState.selectedVoiceName, voiceState.pitch, it, voiceState.volume, externalUrl)
                },
                valueRange = 0.7f..1.45f
            )

            Text("Voice Volume: ${(voiceState.volume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = voiceState.volume,
                onValueChange = {
                    onUpdateVoiceSettings(voiceState.selectedLanguage, voiceState.selectedVoiceName, voiceState.pitch, voiceState.speed, it, externalUrl)
                },
                valueRange = 0.1f..1.0f
            )

            if (voiceState.availableVoices.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Installed Female & Regional TTS Voices (${voiceState.availableVoices.size}):",
                    style = MaterialTheme.typography.labelMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    voiceState.availableVoices.take(12).forEach { v ->
                        FilterChip(
                            selected = v.name == voiceState.selectedVoiceName,
                            onClick = {
                                onUpdateVoiceSettings(
                                    voiceState.selectedLanguage,
                                    v.name,
                                    voiceState.pitch,
                                    voiceState.speed,
                                    voiceState.volume,
                                    externalUrl
                                )
                            },
                            label = { Text(v.displayLabel) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = externalUrl,
                onValueChange = {
                    externalUrl = it
                    onUpdateVoiceSettings(
                        voiceState.selectedLanguage,
                        voiceState.selectedVoiceName,
                        voiceState.pitch,
                        voiceState.speed,
                        voiceState.volume,
                        it
                    )
                },
                label = { Text("Optional External TTS Endpoint URL (Android TTS fallback active)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Background Voice Foreground Service
        NeonGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Background Voice Service", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Status: ${fgServiceState.statusText}",
                style = MaterialTheme.typography.bodySmall,
                color = if (fgServiceState.isRunning) HudEmerald else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Android 11+/14+ Policy Notice: True silent hotword listening while the screen is locked is restricted by Android OS. JARVIS runs a compliant Foreground Microphone Service with a persistent notification for one-tap Listen Now, Pause, and Stop.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = if (fgServiceState.isRunning) onStopForegroundService else onStartForegroundService,
                    modifier = Modifier.testTag("voice_fg_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (fgServiceState.isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (fgServiceState.isRunning) "Stop Service" else "Start Foreground Service")
                }
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                    }
                ) {
                    Icon(Icons.Default.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Battery")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onToggleFloatingOverlay,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_floating_hud_btn")
            ) {
                Text(if (overlayRunning) "Stop Floating Vision HUD" else "Launch Floating Vision HUD Over Apps")
            }
        }

        if (voiceState.speechHistory.isNotEmpty()) {
            NeonGlassCard {
                Text("Recent Speech History", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                voiceState.speechHistory.take(8).forEach { phrase ->
                    OutlinedButton(
                        onClick = { onSubmitTranscript(phrase) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(phrase, maxLines = 1)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}
