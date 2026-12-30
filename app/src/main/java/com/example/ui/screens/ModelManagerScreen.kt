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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.SpeedMode
import com.example.data.local.JarvisUserPreferences
import com.example.ui.components.ApiKeyPortalLinksSection
import com.example.ui.components.V3SectionHeader
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.KeyConnectionStatus
import com.example.viewmodel.ModelManagerUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelManagerScreen(
    prefs: JarvisUserPreferences,
    modelState: ModelManagerUiState,
    onQuickSaveGeminiKey: (String) -> Unit,
    onRetryConnection: () -> Unit,
    onRemoveKeyAndClearAll: () -> Unit,
    onSetSpeedMode: (SpeedMode) -> Unit,
    onSetTemperatureAndTokens: (Float, Int) -> Unit,
    onSetMasterPrompt: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    var apiKeyInput by remember { mutableStateOf("") }
    var masterPromptInput by remember(prefs.masterPrompt) { mutableStateOf(prefs.masterPrompt) }

    val statusColor = when (modelState.connectionStatus) {
        KeyConnectionStatus.CONNECTED -> palette.accent
        KeyConnectionStatus.CONNECTING -> palette.accentCyan
        KeyConnectionStatus.ERROR -> palette.danger
        KeyConnectionStatus.NO_KEY -> palette.warning
    }
    val statusLabel = when (modelState.connectionStatus) {
        KeyConnectionStatus.CONNECTED -> modelState.activeModelDisplayName.ifBlank { "Connected" }
        KeyConnectionStatus.CONNECTING -> "Connecting..."
        KeyConnectionStatus.ERROR -> "Attention Needed"
        KeyConnectionStatus.NO_KEY -> "Key Needed"
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                    Column {
                        Text("API Keys & Fast Models", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                        Text("Supports Gemini, OpenAI, Groq, OpenRouter, Claude & more — auto top-3 fast failover", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
            }

            item(key = "gemini_key_setup_card") {
                V3SurfaceCard(elevated = true, accentBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = palette.accent)
                            Text("${modelState.activeProviderType.shortName} Connection", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        }
                        V3StatusPill(label = statusLabel, color = statusColor)
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Paste any supported API key. Jarvis encrypts it with Android Keystore AES-256-GCM, grabs the top 3 fast models, and automatically switches if a model thinks too long.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )

                    if (modelState.hasKey && modelState.maskedKey.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = "${modelState.activeProviderType.shortName} • ${modelState.maskedKey}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary
                            )
                        }
                    }

                    if (modelState.topThreeModels.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Active Top-3 Fast Pool:", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            modelState.topThreeModels.forEachIndexed { idx, m ->
                                V3StatusPill(
                                    label = "${idx + 1}. ${m.displayName}",
                                    color = if (m.displayName == modelState.activeModelDisplayName) palette.accent else palette.accentCyan
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text(if (modelState.hasKey) "Replace API Key (Any Provider)" else "Paste AI API Key") },
                        placeholder = { Text("AIza... / sk-... / gsk_... / sk-or-... / sk-ant-...") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("quick_gemini_key_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val clean = apiKeyInput.trim()
                                if (clean.isNotBlank()) {
                                    onQuickSaveGeminiKey(clean)
                                    apiKeyInput = ""
                                }
                            },
                            enabled = apiKeyInput.trim().isNotBlank() && !modelState.isValidating,
                            modifier = Modifier.weight(1f).testTag("quick_gemini_key_save_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                        ) {
                            if (modelState.isValidating) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.onAccent)
                                Spacer(Modifier.width(8.dp))
                                Text("Connecting...")
                            } else {
                                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save & Connect")
                            }
                        }

                        if (modelState.hasKey) {
                            OutlinedButton(
                                onClick = onRetryConnection,
                                enabled = !modelState.isValidating,
                                modifier = Modifier.testTag("retry_connection_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = modelState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (modelState.connectionStatus) {
                            KeyConnectionStatus.CONNECTED -> palette.accent
                            KeyConnectionStatus.ERROR -> palette.danger
                            else -> palette.textSecondary
                        }
                    )

                    if (modelState.hasKey) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRemoveKeyAndClearAll,
                            modifier = Modifier.fillMaxWidth().testTag("remove_gemini_key_btn")
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = palette.danger, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Remove Key", color = palette.danger)
                        }
                    }
                }
            }

            item(key = "api_portal_links_card") {
                V3SurfaceCard {
                    ApiKeyPortalLinksSection()
                }
            }

            item(key = "generation_profile_card") {
                V3SurfaceCard {
                    V3SectionHeader(
                        title = "Response Style & Prompt",
                        subtitle = "Newest free Gemini model is selected & rotated automatically"
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Speed Profile", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpeedMode.entries.forEach { sm ->
                            FilterChip(
                                selected = prefs.speedMode == sm,
                                onClick = { onSetSpeedMode(sm) },
                                label = { Text(sm.label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Temperature: ${"%.2f".format(prefs.aiTemperature)}", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    Slider(
                        value = prefs.aiTemperature,
                        onValueChange = { onSetTemperatureAndTokens(it, prefs.aiMaxTokens) },
                        valueRange = 0.05f..1.3f
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = masterPromptInput,
                        onValueChange = { masterPromptInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Custom System Instructions") },
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { onSetMasterPrompt(masterPromptInput) }) {
                        Text("Save Instructions")
                    }
                }
            }
        }
    }
}
