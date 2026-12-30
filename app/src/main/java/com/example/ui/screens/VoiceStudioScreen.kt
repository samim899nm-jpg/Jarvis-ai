package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.unit.dp
import com.example.data.local.JarvisUserPreferences
import com.example.model.AssistantLanguage
import com.example.model.VoiceGenderProfile
import com.example.ui.components.HoloTopBar
import com.example.ui.components.V3AudioWaveform
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import com.example.voice.FemaleVoiceUiState
import com.example.voice.GeminiVoicePersona
import com.example.voice.VoiceCatalogAdvisor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceStudioScreen(
    prefs: JarvisUserPreferences,
    voiceState: FemaleVoiceUiState,
    onSetVoiceGender: (VoiceGenderProfile) -> Unit,
    onSetAiNaturalVoice: (Boolean, String) -> Unit,
    onUpdateVoice: (AssistantLanguage, String, Float, Float, Float, String) -> Unit,
    onPreviewVoice: () -> Unit,
    onStopSpeech: () -> Unit,
    onRefreshVoices: () -> Unit,
    onInstallVoiceData: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onOpenAiCall: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    var extUrlInput by remember(prefs.externalTtsUrl) { mutableStateOf(prefs.externalTtsUrl) }

    val matchingPersonas = remember(prefs.voiceGender) {
        GeminiVoicePersona.forGender(prefs.voiceGender)
    }
    val matchingDeviceVoices = remember(voiceState.availableVoices, prefs.voiceGender) {
        voiceState.availableVoices.filter { v ->
            when (prefs.voiceGender) {
                VoiceGenderProfile.FEMALE -> v.isFemaleHeuristic || !VoiceCatalogAdvisor.isExplicitlyMaleDescriptor(v.name)
                VoiceGenderProfile.MALE -> v.isMaleHeuristic || VoiceCatalogAdvisor.isExplicitlyMaleDescriptor(v.name)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 740.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HoloTopBar(
                title = "Voice Studio",
                subtitle = "${prefs.voiceGender.label} • ${voiceState.lastVoiceEngineLabel}",
                onBack = onBack,
                trailing = {
                    V3StatusPill(
                        label = prefs.language.label,
                        color = palette.accentCyan
                    )
                }
            )

            // Gender Profile Card (strictly separated Female & Male selection)
            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                elevated = true,
                accentBorder = true,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text("Voice Gender Profile", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VoiceGenderProfile.entries.forEach { gender ->
                        val selected = prefs.voiceGender == gender
                        if (selected) {
                            Button(
                                onClick = { onSetVoiceGender(gender) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("voice_gender_${gender.id}"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) { Text(gender.label) }
                        } else {
                            OutlinedButton(
                                onClick = { onSetVoiceGender(gender) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("voice_gender_${gender.id}")
                            ) { Text(gender.label) }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                V3AudioWaveform(
                    level = voiceState.liveAudioAmplitude,
                    isActive = voiceState.isSpeaking,
                    barCount = 26,
                    maxBarHeight = 32.dp,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onUpdateVoice(
                                prefs.language,
                                prefs.voiceName,
                                prefs.voicePitch,
                                prefs.voiceSpeed,
                                prefs.voiceVolume,
                                extUrlInput
                            )
                            onPreviewVoice()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_studio_preview_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentCyan, contentColor = palette.onAccent)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Preview ${prefs.voiceGender.label}")
                    }
                    if (voiceState.isSpeaking) {
                        OutlinedButton(
                            onClick = onStopSpeech,
                            modifier = Modifier.testTag("voice_studio_stop_btn")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, tint = palette.danger)
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenAiCall,
                        modifier = Modifier.testTag("voice_studio_call_btn")
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Call")
                    }
                }
            }

            // Gemini Neural Voice Personas filtered by Gender
            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent)
                        Column {
                            Text("Gemini Neural AI Voice", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text("Lifelike ${prefs.voiceGender.label.lowercase()} speech synthesis", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                    }
                    Switch(
                        checked = prefs.aiNaturalVoiceEnabled,
                        onCheckedChange = { enabled ->
                            val defaultPersona = GeminiVoicePersona.defaultForGender(prefs.voiceGender).voiceName
                            onSetAiNaturalVoice(enabled, defaultPersona)
                        },
                        modifier = Modifier.testTag("voice_studio_ai_switch")
                    )
                }

                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    matchingPersonas.forEach { persona ->
                        FilterChip(
                            selected = prefs.geminiVoicePersona.equals(persona.voiceName, ignoreCase = true),
                            onClick = { onSetAiNaturalVoice(true, persona.voiceName) },
                            label = { Text(persona.label) },
                            modifier = Modifier.testTag("voice_studio_persona_${persona.voiceName}")
                        )
                    }
                }
            }

            // Warning when device TTS pack lacks requested gender
            if (!voiceState.voiceAvailabilityWarning.isNullOrBlank()) {
                V3SurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    accentBorder = true,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = palette.warning)
                        Text(
                            text = voiceState.voiceAvailabilityWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onInstallVoiceData, modifier = Modifier.weight(1f)) {
                            Text("Install Voice Data")
                        }
                        OutlinedButton(onClick = onOpenTtsSettings, modifier = Modifier.weight(1f)) {
                            Text("TTS Settings")
                        }
                    }
                }
            }

            // Language, Tuning & Installed Device Voices
            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Text("Spoken Language", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistantLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = prefs.language == lang,
                            onClick = {
                                onUpdateVoice(
                                    lang,
                                    prefs.voiceName,
                                    prefs.voicePitch,
                                    prefs.voiceSpeed,
                                    prefs.voiceVolume,
                                    extUrlInput
                                )
                            },
                            label = { Text(lang.label) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Speed (${"%.2f".format(prefs.voiceSpeed)}x)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                Slider(
                    value = prefs.voiceSpeed,
                    onValueChange = {
                        onUpdateVoice(prefs.language, prefs.voiceName, prefs.voicePitch, it, prefs.voiceVolume, extUrlInput)
                    },
                    valueRange = 0.7f..1.5f
                )

                Text("Pitch (${"%.2f".format(prefs.voicePitch)})", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                Slider(
                    value = prefs.voicePitch,
                    onValueChange = {
                        onUpdateVoice(prefs.language, prefs.voiceName, it, prefs.voiceSpeed, prefs.voiceVolume, extUrlInput)
                    },
                    valueRange = 0.75f..1.35f
                )

                Text("Volume (${(prefs.voiceVolume * 100).toInt()}%)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                Slider(
                    value = prefs.voiceVolume,
                    onValueChange = {
                        onUpdateVoice(prefs.language, prefs.voiceName, prefs.voicePitch, prefs.voiceSpeed, it, extUrlInput)
                    },
                    valueRange = 0.1f..1f
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Device ${prefs.voiceGender.label} Voices (${matchingDeviceVoices.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary
                    )
                    OutlinedButton(onClick = onRefreshVoices) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reload")
                    }
                }
                if (matchingDeviceVoices.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        matchingDeviceVoices.take(15).forEach { voice ->
                            FilterChip(
                                selected = voiceState.selectedVoiceName == voice.name,
                                onClick = {
                                    onUpdateVoice(
                                        prefs.language,
                                        voice.name,
                                        prefs.voicePitch,
                                        prefs.voiceSpeed,
                                        prefs.voiceVolume,
                                        extUrlInput
                                    )
                                },
                                leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                label = { Text(voice.displayLabel) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = extUrlInput,
                    onValueChange = { extUrlInput = it },
                    label = { Text("Optional Custom External TTS Webhook URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    }
}
