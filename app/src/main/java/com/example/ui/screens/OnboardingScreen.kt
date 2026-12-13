package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ai.AiProviderType
import com.example.model.AiOrbState
import com.example.model.AnimationQuality
import com.example.ui.components.V3SurfaceCard
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun OnboardingScreen(
    initialName: String,
    onSetName: (String) -> Unit,
    onPreviewVoice: () -> Unit,
    onComplete: () -> Unit,
    onSaveApiKey: (AiProviderType, String) -> Unit = { _, _ -> }
) {
    val palette = LocalJarvisPalette.current
    var name by remember { mutableStateOf(initialName) }
    var apiKey by remember { mutableStateOf("") }
    var selectedProvider by remember { mutableStateOf(AiProviderType.GEMINI_DIRECT) }
    var permNote by remember { mutableStateOf("") }

    val permsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true
        permNote = if (micOk) {
            "Microphone enabled. You are ready for voice mode."
        } else {
            "You can grant microphone permission anytime from Voice Mode."
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            JarvisAiOrb(
                state = AiOrbState.IDLE,
                audioLevel = 0f,
                quality = AnimationQuality.BALANCED,
                size = 160.dp,
                onClick = onPreviewVoice
            )

            Text(
                text = "Welcome to JARVIS V3.0",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Your voice-first personal AI assistant with real audio reactivity, multi-provider Gemini & OpenRouter support, and Android device control.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center
            )

            V3SurfaceCard(elevated = true) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("How should JARVIS address you?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_name_input"),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onPreviewVoice,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Test Voice")
                    }
                    OutlinedButton(
                        onClick = {
                            val reqs = buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            permsLauncher.launch(reqs)
                        },
                        modifier = Modifier.weight(1f).testTag("onboarding_perms_btn")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Permissions")
                    }
                }
                if (permNote.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(permNote, style = MaterialTheme.typography.bodySmall, color = palette.accent)
                }
            }

            V3SurfaceCard(elevated = true, accentBorder = apiKey.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = palette.accent)
                    Text("Instant API Key Setup", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Paste a Gemini, OpenRouter, or OpenAI API key to run every AI feature right away — nothing else required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(AiProviderType.GEMINI_DIRECT, AiProviderType.OPENROUTER, AiProviderType.CUSTOM_OPENAI).forEach { p ->
                        FilterChip(
                            selected = selectedProvider == p,
                            onClick = { selectedProvider = p },
                            label = {
                                Text(
                                    when (p) {
                                        AiProviderType.GEMINI_DIRECT -> "Gemini"
                                        AiProviderType.OPENROUTER -> "OpenRouter"
                                        else -> "Custom"
                                    }
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { raw ->
                        apiKey = raw
                        AiProviderType.detectFromApiKey(raw)?.let { detected ->
                            selectedProvider = detected
                        }
                    },
                    label = { Text("API Key (optional now, editable anytime)") },
                    placeholder = { Text("AIza... or sk-or-...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_api_key_input"),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            Button(
                onClick = {
                    onSetName(name)
                    val cleanKey = apiKey.trim()
                    if (cleanKey.isNotBlank()) {
                        onSaveApiKey(selectedProvider, cleanKey)
                    }
                    onComplete()
                },
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("onboarding_start_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(if (apiKey.isNotBlank()) "Save Key & Get Started" else "Get Started")
            }
        }
    }
}
