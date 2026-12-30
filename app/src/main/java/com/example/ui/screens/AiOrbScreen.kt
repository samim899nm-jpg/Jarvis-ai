package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.JarvisUserPreferences
import com.example.model.AiOrbState
import com.example.model.AnimationQuality
import com.example.ui.components.HoloTopBar
import com.example.ui.components.V3AudioWaveform
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiOrbScreen(
    prefs: JarvisUserPreferences,
    liveOrbState: AiOrbState,
    liveAudioLevel: Float,
    onSetQuality: (AnimationQuality) -> Unit,
    onOpenVoice: () -> Unit,
    onOpenAiCall: () -> Unit,
    onOpenFloatingAssistant: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    var previewState by remember { mutableStateOf<AiOrbState?>(null) }
    var pulseBoost by remember { mutableFloatStateOf(0f) }

    val displayedState = previewState ?: liveOrbState
    val displayedAudio = if (previewState != null) {
        when (previewState) {
            AiOrbState.SPEAKING, AiOrbState.CALLING -> (0.72f + pulseBoost).coerceAtMost(1f)
            AiOrbState.LISTENING -> 0.58f
            AiOrbState.THINKING, AiOrbState.CONNECTING -> 0.35f
            else -> 0.1f
        }
    } else {
        (liveAudioLevel + pulseBoost).coerceIn(0f, 1f)
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HoloTopBar(
                title = "JARVIS Neural Orb",
                subtitle = "3D Wireframe Lattice & Resonance Studio",
                onBack = onBack,
                trailing = {
                    V3StatusPill(
                        label = displayedState.label,
                        color = palette.accentCyan
                    )
                }
            )

            Spacer(Modifier.height(10.dp))
            JarvisAiOrb(
                state = displayedState,
                audioLevel = displayedAudio,
                quality = prefs.animationQuality,
                size = 256.dp,
                onClick = {
                    pulseBoost = if (pulseBoost > 0.1f) 0f else 0.25f
                },
                modifier = Modifier.testTag("orb_showcase_orb")
            )

            Spacer(Modifier.height(8.dp))
            V3AudioWaveform(
                level = displayedAudio,
                isActive = displayedState != AiOrbState.IDLE && displayedState != AiOrbState.MUTED,
                barCount = 28,
                maxBarHeight = 36.dp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Tap the Orb to trigger harmonic resonance or preview neural states below.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )

            Spacer(Modifier.height(16.dp))

            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                accentBorder = true,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text("State Preview", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = previewState == null,
                        onClick = { previewState = null },
                        label = { Text("Live (${liveOrbState.label})") },
                        modifier = Modifier.testTag("orb_state_live")
                    )
                    AiOrbState.entries.forEach { stateItem ->
                        FilterChip(
                            selected = previewState == stateItem,
                            onClick = { previewState = stateItem },
                            label = { Text(stateItem.label) },
                            modifier = Modifier.testTag("orb_state_${stateItem.name.lowercase()}")
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Rendering Quality", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimationQuality.entries.forEach { q ->
                        FilterChip(
                            selected = prefs.animationQuality == q,
                            onClick = { onSetQuality(q) },
                            label = { Text(q.label) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenAiCall,
                    modifier = Modifier.weight(1f).testTag("orb_open_ai_call_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("AI Call")
                }
                OutlinedButton(
                    onClick = onOpenVoice,
                    modifier = Modifier.weight(1f).testTag("orb_open_voice_btn")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Voice Mode")
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenFloatingAssistant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("orb_open_floating_btn")
            ) {
                Icon(Icons.Rounded.Layers, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Configure Floating Mesh Orb")
            }
        }
    }
}
