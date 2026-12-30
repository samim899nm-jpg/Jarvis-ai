package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.JarvisUserPreferences
import com.example.model.AiOrbState
import com.example.model.CallState
import com.example.model.VoiceGenderProfile
import com.example.ui.components.HoloTopBar
import com.example.ui.components.V3AudioWaveform
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette
import com.example.voice.AiCallUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiCallingScreen(
    prefs: JarvisUserPreferences,
    callState: AiCallUiState,
    orbState: AiOrbState,
    audioLevel: Float,
    speakerphoneOn: Boolean,
    onStartCall: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeakerphone: () -> Unit,
    onTriggerListen: () -> Unit,
    onSubmitManualTurn: (String) -> Unit,
    onOpenVoiceStudio: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var showTextTurnSheet by remember { mutableStateOf(false) }
    var textTurnDraft by remember { mutableStateOf("") }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartCall()
    }

    fun startCallWithPermissionCheck() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            onStartCall()
        }
    }

    val isCallActive = callState.callState != CallState.IDLE
    val activePersonaName = if (prefs.voiceGender == VoiceGenderProfile.MALE) "JARVIS Orion" else "JARVIS Aria"
    val mins = callState.elapsedSeconds / 60L
    val secs = callState.elapsedSeconds % 60L
    val timerText = "%02d:%02d".format(mins, secs)

    LaunchedEffect(callState.transcriptTurns.size, callState.activeAssistantCaption) {
        if (callState.transcriptTurns.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(callState.transcriptTurns.lastIndex) }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HoloTopBar(
                title = activePersonaName,
                subtitle = if (isCallActive) "${callState.callState.label} • $timerText" else "Live Neural Voice Call",
                onBack = onBack,
                trailing = {
                    IconButton(
                        onClick = onOpenVoiceStudio,
                        modifier = Modifier.testTag("ai_call_voice_studio_btn")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Voice Studio", tint = palette.silver)
                    }
                }
            )

            // Status pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                V3StatusPill(
                    label = callState.statusDetail,
                    color = when (callState.callState) {
                        CallState.IDLE -> palette.textMuted
                        CallState.LISTENING -> palette.accentCyan
                        CallState.THINKING -> palette.accentSoft
                        CallState.SPEAKING -> palette.accent
                        CallState.CONNECTING -> palette.accentCyan
                        CallState.ENDING -> palette.warning
                    },
                    icon = Icons.Rounded.GraphicEq,
                    modifier = Modifier.testTag("ai_call_status_pill")
                )
                V3StatusPill(
                    label = prefs.voiceGender.label,
                    color = palette.silver,
                    onClick = onOpenVoiceStudio
                )
            }

            Spacer(Modifier.height(12.dp))

            JarvisAiOrb(
                state = if (isCallActive && orbState == AiOrbState.IDLE) AiOrbState.CALLING else orbState,
                audioLevel = audioLevel,
                quality = prefs.animationQuality,
                size = 186.dp,
                onClick = {
                    if (!isCallActive) {
                        startCallWithPermissionCheck()
                    } else if (!callState.isMuted) {
                        onTriggerListen()
                    }
                },
                modifier = Modifier.testTag("ai_call_orb")
            )

            Spacer(Modifier.height(8.dp))
            V3AudioWaveform(
                level = audioLevel,
                isActive = callState.callState == CallState.LISTENING || callState.callState == CallState.SPEAKING,
                barCount = 26,
                maxBarHeight = 32.dp,
                accentColor = if (callState.callState == CallState.LISTENING) palette.accentCyan else palette.accent
            )

            Spacer(Modifier.height(12.dp))

            // Dynamic scrollable live call transcript (fills remaining height cleanly)
            V3SurfaceCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("ai_call_transcript_card"),
                elevated = true,
                accentBorder = isCallActive,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live Call Transcript",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accentCyan
                    )
                    if (isCallActive) {
                        Text(
                            text = timerText,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.silver,
                            modifier = Modifier.testTag("ai_call_timer")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (callState.transcriptTurns.isEmpty() &&
                    callState.partialUserTranscript.isBlank() &&
                    callState.activeAssistantCaption.isBlank()
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Start a live two-way voice call with ${prefs.voiceGender.label} persona $activePersonaName. You can speak naturally or type a turn anytime.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(callState.transcriptTurns, key = { it.id }) { turn ->
                            val isUser = turn.speaker == "user"
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isUser) palette.userBubble.copy(alpha = 0.85f)
                                        else palette.surfaceElevated.copy(alpha = 0.78f)
                                    )
                                    .padding(10.dp)
                            ) {
                                Column {
                                    Text(
                                        text = if (isUser) prefs.userName else activePersonaName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isUser) palette.accentCyan else palette.accent
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = turn.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textPrimary
                                    )
                                }
                            }
                        }

                        if (callState.partialUserTranscript.isNotBlank()) {
                            item(key = "live_partial_user") {
                                Text(
                                    text = "${prefs.userName}: ${callState.partialUserTranscript}...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.accentCyan
                                )
                            }
                        }
                        if (callState.callState == CallState.THINKING && callState.activeAssistantCaption.isNotBlank()) {
                            item(key = "live_stream_assistant") {
                                Text(
                                    text = "$activePersonaName: ${callState.activeAssistantCaption}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Call controls bar (>= 48dp touch targets)
            if (!isCallActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { startCallWithPermissionCheck() },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("ai_call_start_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.success,
                            contentColor = palette.onAccent
                        )
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Start AI Call", style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledIconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("ai_call_mute_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (callState.isMuted) palette.warning else palette.surfaceElevated,
                            contentColor = palette.textPrimary
                        )
                    ) {
                        Icon(
                            imageVector = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = if (callState.isMuted) "Unmute microphone" else "Mute microphone"
                        )
                    }

                    FilledIconButton(
                        onClick = onToggleSpeakerphone,
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("ai_call_speaker_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (speakerphoneOn) palette.accent.copy(alpha = 0.24f) else palette.surfaceElevated,
                            contentColor = if (speakerphoneOn) palette.accentCyan else palette.textSecondary
                        )
                    ) {
                        Icon(
                            imageVector = if (speakerphoneOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeDown,
                            contentDescription = "Toggle Speakerphone"
                        )
                    }

                    FilledIconButton(
                        onClick = { showTextTurnSheet = true },
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("ai_call_text_turn_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.silver
                        )
                    ) {
                        Icon(Icons.Rounded.Keyboard, contentDescription = "Send text turn during call")
                    }

                    FilledIconButton(
                        onClick = onEndCall,
                        modifier = Modifier
                            .size(64.dp)
                            .testTag("ai_call_end_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = palette.danger,
                            contentColor = palette.onAccent
                        )
                    ) {
                        Icon(
                            Icons.Rounded.CallEnd,
                            contentDescription = "End AI Call",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }

    if (showTextTurnSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTextTurnSheet = false },
            containerColor = palette.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Type Into Live Call", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                OutlinedTextField(
                    value = textTurnDraft,
                    onValueChange = { textTurnDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Ask JARVIS anything in this call...") },
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = {
                        val clean = textTurnDraft.trim()
                        if (clean.isNotBlank()) {
                            onSubmitManualTurn(clean)
                            textTurnDraft = ""
                            showTextTurnSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Send & Speak")
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
