package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.avatar.CartoonAvatar2D
import com.example.model.AssistantPersonality
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarEyeColor
import com.example.model.AvatarHairStyleTint
import com.example.model.AvatarOutfitStyle
import com.example.model.AvatarQualityMode
import com.example.model.AvatarState
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LocalJarvisTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvatarStudioScreen(
    avatarState: AvatarState,
    lipSyncLevel: Float,
    config: AvatarAppearanceConfig,
    personality: AssistantPersonality,
    onUpdateConfig: (AvatarAppearanceConfig) -> Unit,
    onSelectPersonality: (AssistantPersonality) -> Unit,
    onPreviewAvatarState: (AvatarState) -> Unit,
    onTestGreetingSpeak: () -> Unit
) {
    val theme = LocalJarvisTheme.current
    var isFullscreen by remember { mutableStateOf(false) }

    if (isFullscreen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(theme.bgTop)
        ) {
            CartoonAvatar2D(
                avatarState = avatarState,
                lipSyncLevel = lipSyncLevel,
                appearance = config,
                isFullscreen = true,
                onToggleFullscreen = { isFullscreen = false },
                onAvatarTapped = onTestGreetingSpeak,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeonGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Face, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("2D Cartoon Female AI Avatar Studio", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Animated Vector Character • Eye Blink & Gaze • Lip-Sync • Drag Parallax • Tap to Greet",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.primaryNeon
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(theme.bgTop.copy(alpha = 0.6f))
            ) {
                CartoonAvatar2D(
                    avatarState = avatarState,
                    lipSyncLevel = lipSyncLevel,
                    appearance = config,
                    isFullscreen = false,
                    onToggleFullscreen = { isFullscreen = true },
                    onAvatarTapped = onTestGreetingSpeak,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        NeonGlassCard {
            Text("Avatar Expression Preview", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AvatarState.entries.forEach { st ->
                    FilterChip(
                        selected = avatarState == st,
                        onClick = { onPreviewAvatarState(st) },
                        label = { Text(st.label) }
                    )
                }
            }
        }

        NeonGlassCard {
            Text("Cartoon Appearance & Animation Detail", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))

            Text("Animation Detail", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AvatarQualityMode.entries.forEach { q ->
                    FilterChip(
                        selected = config.qualityMode == q,
                        onClick = { onUpdateConfig(config.copy(qualityMode = q)) },
                        label = { Text(q.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Futuristic Outfit Style", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AvatarOutfitStyle.entries.forEach { outfit ->
                    FilterChip(
                        selected = config.outfitStyle == outfit,
                        onClick = { onUpdateConfig(config.copy(outfitStyle = outfit)) },
                        label = { Text(outfit.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Eye Glow Color", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AvatarEyeColor.entries.forEach { eye ->
                    FilterChip(
                        selected = config.eyeColor == eye,
                        onClick = { onUpdateConfig(config.copy(eyeColor = eye)) },
                        label = { Text(eye.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Hair Style Tint", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AvatarHairStyleTint.entries.forEach { hair ->
                    FilterChip(
                        selected = config.hairTint == hair,
                        onClick = { onUpdateConfig(config.copy(hairTint = hair)) },
                        label = { Text(hair.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Aura Glow Intensity: ${(config.hologramIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = config.hologramIntensity,
                onValueChange = { onUpdateConfig(config.copy(hologramIntensity = it)) },
                valueRange = 0.15f..1.2f
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Animated Neon Aura Halo", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = config.showBackdropAura,
                    onCheckedChange = { onUpdateConfig(config.copy(showBackdropAura = it)) }
                )
            }
        }

        NeonGlassCard {
            Text("Female AI Personality Profile", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistantPersonality.entries.forEach { p ->
                    FilterChip(
                        selected = personality == p,
                        onClick = { onSelectPersonality(p) },
                        label = { Text(p.label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(personality.description, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(72.dp))
    }
}
