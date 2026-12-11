package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.avatar.CartoonAvatar2D
import com.example.model.AssistantLanguage
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarState
import com.example.ui.theme.HudCrimson
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme
import com.example.voice.FemaleVoiceUiState
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun VoiceCallOverlay(
    avatarState: AvatarState,
    avatarConfig: AvatarAppearanceConfig,
    voiceState: FemaleVoiceUiState,
    language: AssistantLanguage,
    isThinking: Boolean,
    onSelectLanguage: (AssistantLanguage) -> Unit,
    onToggleMic: () -> Unit,
    onStopAiSpeech: () -> Unit,
    onEndCall: () -> Unit
) {
    val theme = LocalJarvisTheme.current
    var elapsedSec by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            elapsedSec++
        }
    }

    val infinite = rememberInfiniteTransition(label = "aura_call")
    val pulse by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_pulse"
    )

    val statusText = when {
        voiceState.isSpeaking -> "Speaking..."
        isThinking -> "Gemini Thinking..."
        voiceState.isListening -> "Listening..."
        else -> "Standby — Tap Mic"
    }

    Dialog(
        onDismissRequest = onEndCall,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF000000), Color(0xFF04140B), Color(0xFF000000))
                    )
                )
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "JARVIS LIVE VOICE",
                        style = MaterialTheme.typography.titleLarge,
                        color = theme.primaryNeon,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssistantLanguage.entries.forEach { lang ->
                            val selected = language == lang
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) theme.primaryNeon.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) theme.primaryNeon else Color.White.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.clickable { onSelectLanguage(lang) }
                            ) {
                                Text(
                                    text = lang.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) theme.primaryNeon else Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Pulsing Aura + 2D Cartoon Female Avatar Centerpiece
                Box(
                    modifier = Modifier.size(300.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = center
                        val baseR = size.minDimension * 0.42f * pulse * (1f + voiceState.rmsLevel * 0.25f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(
                                    theme.primaryNeon.copy(alpha = 0.34f),
                                    theme.secondaryNeon.copy(alpha = 0.14f),
                                    Color.Transparent
                                ),
                                center = c,
                                radius = baseR
                            ),
                            radius = baseR,
                            center = c
                        )
                    }
                    CartoonAvatar2D(
                        avatarState = avatarState,
                        lipSyncLevel = voiceState.liveLipSyncLevel,
                        appearance = avatarConfig,
                        showControls = false,
                        modifier = Modifier.size(240.dp)
                    )
                }

                // Transcript & Status
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = HudEmerald,
                        fontWeight = FontWeight.Bold
                    )
                    if (voiceState.partialTranscript.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "\"${voiceState.partialTranscript}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleMic,
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(
                                    if (voiceState.isListening) theme.primaryNeon.copy(alpha = 0.24f)
                                    else Color.White.copy(alpha = 0.14f)
                                )
                                .testTag("voice_call_mic_btn")
                        ) {
                            Icon(
                                imageVector = if (voiceState.isListening) Icons.Default.Mic else Icons.Default.MicOff,
                                contentDescription = "Toggle Mic",
                                tint = if (voiceState.isListening) theme.primaryNeon else Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        IconButton(
                            onClick = onStopAiSpeech,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .testTag("voice_call_stop_ai_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop AI Speaking",
                                tint = theme.secondaryNeon,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        IconButton(
                            onClick = onEndCall,
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(HudCrimson)
                                .testTag("voice_call_end_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallEnd,
                                contentDescription = "Hang Up",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}
