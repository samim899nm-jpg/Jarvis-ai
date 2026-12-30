package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiOrbState
import com.example.model.AnimationQuality
import com.example.ui.components.ApiKeyPortalLinksSection
import com.example.ui.components.V3SurfaceCard
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.KeyConnectionStatus
import com.example.viewmodel.ModelManagerUiState

@Composable
fun ApiKeyOnboardingScreen(
    modelState: ModelManagerUiState,
    onSaveGeminiKey: (String) -> Unit,
    onRetryConnection: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    var apiKeyInput by remember { mutableStateOf("") }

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            JarvisAiOrb(
                state = when (modelState.connectionStatus) {
                    KeyConnectionStatus.CONNECTING -> AiOrbState.CONNECTING
                    KeyConnectionStatus.ERROR -> AiOrbState.ERROR
                    else -> AiOrbState.IDLE
                },
                audioLevel = 0f,
                quality = AnimationQuality.BALANCED,
                size = 132.dp
            )

            Text(
                text = stringResource(R.string.onboarding_api_title),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Paste any AI API key (Gemini, OpenAI, Groq, OpenRouter, Claude, DeepSeek, etc.). Jarvis auto-detects it, picks the fastest top 3 models, and switches automatically if a model thinks too long.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center
            )

            V3SurfaceCard(elevated = true, accentBorder = true) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = palette.accent)
                    Text(
                        text = "AI Provider API Key",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("Paste any AI API key") },
                    placeholder = { Text("AIza... / sk-... / gsk_... / sk-or-... / sk-ant-...") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_onboarding_key_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Encrypted on-device with Android Keystore and excluded from cloud backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }

                if (modelState.statusMessage.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = modelState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (modelState.connectionStatus) {
                            KeyConnectionStatus.CONNECTED -> palette.accent
                            KeyConnectionStatus.ERROR -> palette.danger
                            else -> palette.textSecondary
                        },
                        modifier = Modifier.testTag("api_onboarding_status_text")
                    )
                }

                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        val trimmed = apiKeyInput.trim()
                        if (trimmed.isNotBlank()) {
                            onSaveGeminiKey(trimmed)
                        }
                    },
                    enabled = apiKeyInput.trim().isNotBlank() && !modelState.isValidating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("api_onboarding_save_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (modelState.isValidating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.onAccent
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Connecting...")
                    } else {
                        Text("Save & Connect")
                    }
                }

                if (modelState.connectionStatus == KeyConnectionStatus.ERROR &&
                    !modelState.isValidating &&
                    (modelState.hasKey || apiKeyInput.trim().isNotBlank())
                ) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onRetryConnection,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_onboarding_retry_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry Connection")
                    }
                }
            }

            V3SurfaceCard {
                ApiKeyPortalLinksSection()
            }
        }
    }
}
