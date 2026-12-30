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
    onSaveGeminiKey: (String) -> Unit = {}
) {
    val palette = LocalJarvisPalette.current
    var name by remember { mutableStateOf(initialName) }
    var apiKey by remember { mutableStateOf("") }
    var permNote by remember { mutableStateOf("") }

    val permsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            results[Manifest.permission.POST_NOTIFICATIONS] == true
        } else {
            true
        }
        permNote = when {
            micOk && notifOk -> "Microphone and notifications enabled."
            micOk -> "Microphone enabled. You can enable notifications in Settings anytime."
            notifOk -> "Notifications enabled. You can enable microphone from Voice Mode."
            else -> "Permissions skipped — the app still works, and you can grant them in Settings anytime."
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
                text = "Welcome to JARVIS 5",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Your personal holographic AI companion with permanent memory, multi-page chats, any AI provider API key, fast top-3 failover, natural voice, and device control.",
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
                    Text("Google Gemini API Key", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Only a Gemini API key is needed. Jarvis automatically discovers and connects to the newest free Gemini model for you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Paste Gemini API Key") },
                    placeholder = { Text("AQ.... or AIza...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_api_key_input"),
                    shape = RoundedCornerShape(14.dp)
                )
                if (apiKey.trim().isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    val validShape = AiProviderType.isLikelyGeminiApiKey(apiKey)
                    Text(
                        text = if (validShape) "Key ready — will connect automatically" else "Paste your complete Google Gemini API key",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (validShape) palette.accent else palette.warning
                    )
                }
            }

            Button(
                onClick = {
                    onSetName(name)
                    val cleanKey = apiKey.trim()
                    if (cleanKey.isNotBlank()) {
                        onSaveGeminiKey(cleanKey)
                    }
                    onComplete()
                },
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("onboarding_start_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(if (apiKey.trim().isNotBlank()) "Save Key & Get Started" else "Get Started")
            }
        }
    }
}
