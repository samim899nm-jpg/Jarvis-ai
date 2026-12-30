package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.JarvisUserPreferences
import com.example.model.AiOrbState
import com.example.ui.components.V3AudioWaveform
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette
import com.example.voice.FemaleVoiceUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAssistantScreen(
    prefs: JarvisUserPreferences,
    orbState: AiOrbState,
    audioLevel: Float,
    voiceState: FemaleVoiceUiState,
    streamingReply: String,
    lastReply: String,
    isAiGenerating: Boolean,
    networkConnected: Boolean,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onToggleMute: () -> Unit,
    onPauseSpeech: () -> Unit,
    onResumeSpeech: () -> Unit,
    onStopSpeech: () -> Unit,
    onReplaySpeech: () -> Unit,
    onToggleContinuous: (Boolean) -> Unit,
    onStopGeneration: () -> Unit,
    onSendTextCommand: (String) -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onInstallTtsData: () -> Unit,
    onEndSession: () -> Unit,
    hasConfiguredApiKey: Boolean = true,
    onOpenModelManager: () -> Unit = {},
    onToggleAutoSpeech: (Boolean) -> Unit = {},
    onTogglePhoneticMode: (Boolean) -> Unit = {},
    onOpenAiCall: () -> Unit = {},
    onOpenVoiceStudio: () -> Unit = {}
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) onStartListening()
    }

    var showTranscript by remember { mutableStateOf(true) }
    var showTextSheet by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }

    fun triggerMic() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        hasMicPermission = granted
        if (!granted) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (voiceState.isListening) onStopListening() else onStartListening()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: Status + Language + Voice Settings shortcut
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    V3StatusPill(
                        label = if (networkConnected) prefs.language.label else "Offline Mode",
                        color = if (networkConnected) palette.accent else palette.warning
                    )
                    if (hasConfiguredApiKey && prefs.aiNaturalVoiceEnabled && networkConnected) {
                        V3StatusPill(
                            label = "AI Voice • ${prefs.geminiVoicePersona}",
                            color = palette.accentCyan,
                            modifier = Modifier.testTag("voice_ai_natural_pill"),
                            onClick = onOpenVoiceSettings
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    V3StatusPill(
                        label = "AI Call",
                        color = palette.accent,
                        icon = Icons.Rounded.Call,
                        modifier = Modifier.testTag("voice_open_ai_call_pill"),
                        onClick = onOpenAiCall
                    )
                    V3StatusPill(
                        label = if (voiceState.continuousMode) "Hands-Free On" else "Hands-Free",
                        color = if (voiceState.continuousMode) palette.accentCyan else palette.textSecondary,
                        icon = Icons.Rounded.AutoMode,
                        modifier = Modifier.testTag("voice_continuous_pill"),
                        onClick = { onToggleContinuous(!voiceState.continuousMode) }
                    )
                    IconButton(
                        onClick = onOpenVoiceStudio,
                        modifier = Modifier.testTag("voice_settings_button")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Voice Studio", tint = palette.textPrimary)
                    }
                }
            }

            // Synced Auto Speech & Phonetic (BN) pills (shared with Chat screen)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = prefs.autoVoiceSpeechEnabled,
                    onClick = { onToggleAutoSpeech(!prefs.autoVoiceSpeechEnabled) },
                    leadingIcon = {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = { Text("Auto Speech") },
                    modifier = Modifier.testTag("voice_auto_speech_toggle")
                )
                FilterChip(
                    selected = prefs.phoneticBanglaModeEnabled,
                    onClick = { onTogglePhoneticMode(!prefs.phoneticBanglaModeEnabled) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = { Text("Phonetic (BN)") },
                    modifier = Modifier.testTag("voice_phonetic_toggle")
                )
            }

            if (!hasConfiguredApiKey) {
                V3SurfaceCard(
                    accentBorder = true,
                    onClick = onOpenModelManager,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("voice_add_key_banner"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Paste your Gemini API key for instant AI voice replies",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.warning,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Add Key", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                    }
                }
            }

            // Missing regional female voice warning banner (BUG-02 explicit safeguard)
            AnimatedVisibility(visible = !voiceState.voiceAvailabilityWarning.isNullOrBlank()) {
                V3SurfaceCard(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = palette.warning)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = voiceState.voiceAvailabilityWarning.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary
                            )
                        }
                        TextButton(onClick = onInstallTtsData) {
                            Text("Install Voice", color = palette.accent)
                        }
                    }
                }
            }

            // Centerpiece Hero AI Orb + Waveform + Status
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                JarvisAiOrb(
                    state = orbState,
                    audioLevel = audioLevel,
                    quality = prefs.animationQuality,
                    size = 236.dp,
                    onClick = { triggerMic() },
                    modifier = Modifier.testTag("voice_hero_orb")
                )

                Spacer(Modifier.height(14.dp))
                Text(
                    text = when {
                        voiceState.isListening -> "Listening"
                        voiceState.isSpeaking -> "Speaking"
                        voiceState.isPaused -> "Paused"
                        isAiGenerating -> "Thinking..."
                        voiceState.errorMessage != null -> voiceState.errorMessage
                        else -> "Tap the Orb or Mic to Speak"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = if (voiceState.errorMessage != null) palette.warning else palette.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))

                V3AudioWaveform(
                    level = audioLevel,
                    isActive = voiceState.isListening || voiceState.isSpeaking,
                    barCount = 24,
                    maxBarHeight = 36.dp
                )

                if (showTranscript) {
                    Spacer(Modifier.height(14.dp))
                    val transcriptText = when {
                        voiceState.partialTranscript.isNotBlank() -> voiceState.partialTranscript
                        streamingReply.isNotBlank() -> streamingReply
                        lastReply.isNotBlank() -> lastReply
                        else -> "I am ready. Ask a question, translate, write code, or control your phone."
                    }
                    V3SurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Transcript",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent
                            )
                            TextButton(onClick = { showTranscript = false }) {
                                Text("Hide", color = palette.textMuted)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = transcriptText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                        }
                    }
                } else {
                    TextButton(onClick = { showTranscript = true }) {
                        Text("Show Transcript", color = palette.accent)
                    }
                }
            }

            // Playback + Mic Control Bar
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!hasMicPermission) {
                    OutlinedButton(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.fillMaxWidth().testTag("grant_mic_button")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Grant Microphone Permission")
                    }
                }

                // Secondary playback controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier.size(48.dp).testTag("voice_mute_button")
                    ) {
                        Icon(
                            imageVector = if (voiceState.isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = "Mute voice",
                            tint = if (voiceState.isMuted) palette.danger else palette.textSecondary
                        )
                    }
                    if (voiceState.isSpeaking) {
                        IconButton(
                            onClick = onPauseSpeech,
                            modifier = Modifier.size(48.dp).testTag("voice_pause_button")
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = palette.textPrimary)
                        }
                    } else if (voiceState.isPaused) {
                        IconButton(
                            onClick = onResumeSpeech,
                            modifier = Modifier.size(48.dp).testTag("voice_resume_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = palette.accent)
                        }
                    }
                    if (voiceState.isSpeaking || voiceState.isPaused || isAiGenerating) {
                        IconButton(
                            onClick = {
                                onStopSpeech()
                                if (isAiGenerating) onStopGeneration()
                            },
                            modifier = Modifier.size(48.dp).testTag("voice_stop_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = palette.danger)
                        }
                    }
                    IconButton(
                        onClick = onReplaySpeech,
                        enabled = voiceState.lastSpokenText.isNotBlank(),
                        modifier = Modifier.size(48.dp).testTag("voice_replay_button")
                    ) {
                        Icon(
                            Icons.Rounded.Replay,
                            contentDescription = "Repeat",
                            tint = if (voiceState.lastSpokenText.isNotBlank()) palette.textPrimary else palette.textMuted
                        )
                    }
                    IconButton(
                        onClick = { showTextSheet = true },
                        modifier = Modifier.size(48.dp).testTag("voice_keyboard_button")
                    ) {
                        Icon(Icons.Rounded.Keyboard, contentDescription = "Switch to text input", tint = palette.textSecondary)
                    }
                }

                // Primary circular Mic & End controls
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledIconButton(
                        onClick = { triggerMic() },
                        modifier = Modifier.size(72.dp).testTag("voice_primary_mic_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (voiceState.isListening) palette.danger else palette.accent,
                            contentColor = palette.onAccent
                        )
                    ) {
                        Icon(
                            imageVector = if (voiceState.isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = if (voiceState.isListening) "Stop listening" else "Start listening",
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    FilledIconButton(
                        onClick = {
                            onStopListening()
                            onStopSpeech()
                            onEndSession()
                        },
                        modifier = Modifier.size(56.dp).testTag("voice_end_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.textPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "End voice session", modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }

    if (showTextSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTextSheet = false },
            containerColor = palette.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Send Command by Text",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary
                )
                OutlinedTextField(
                    value = manualText,
                    onValueChange = { manualText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Ask JARVIS or enter command...") },
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = {
                        val clean = manualText.trim()
                        if (clean.isNotBlank()) {
                            onSendTextCommand(clean)
                            manualText = ""
                            showTextSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Send & Speak Reply")
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
