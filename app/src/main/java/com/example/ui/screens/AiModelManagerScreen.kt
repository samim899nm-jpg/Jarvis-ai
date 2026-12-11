package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.AiModelCatalog
import com.example.ai.AiProviderType
import com.example.ai.KeyValidationResult
import com.example.data.local.JarvisUserPreferences
import com.example.security.StoredApiKeySummary
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCrimson
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiModelManagerScreen(
    prefs: JarvisUserPreferences,
    keySummary: StoredApiKeySummary,
    geminiTestResult: KeyValidationResult?,
    openRouterTestResult: KeyValidationResult?,
    isTestingKey: Boolean,
    lastLatencyMs: Long,
    onSaveGeminiKey: (String) -> Unit,
    onSaveOpenRouterKey: (String) -> Unit,
    onTestGeminiKey: (String) -> Unit,
    onTestOpenRouterKey: (String) -> Unit,
    onUpdateAiConfig: (
        provider: AiProviderType,
        geminiModel: String,
        geminiVisionModel: String,
        openRouterModel: String,
        openRouterVisionModel: String,
        temperature: Float,
        maxTokens: Int
    ) -> Unit
) {
    val theme = LocalJarvisTheme.current
    var geminiInput by remember { mutableStateOf("") }
    var openRouterInput by remember { mutableStateOf("") }
    var showGeminiPlain by remember { mutableStateOf(false) }
    var showOrPlain by remember { mutableStateOf(false) }
    var customModelInput by remember(prefs.openRouterModelId, prefs.geminiModelId, prefs.aiProvider) {
        mutableStateOf(
            if (prefs.aiProvider == AiProviderType.GEMINI) prefs.geminiModelId else prefs.openRouterModelId
        )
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
                Icon(Icons.Default.Memory, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("AI Model & Provider Manager", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Android Keystore AES-256 Encrypted Vault • Never Logged or Exported",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.primaryNeon
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("Active AI Engine", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiProviderType.entries.forEach { p ->
                    FilterChip(
                        selected = prefs.aiProvider == p,
                        onClick = {
                            onUpdateAiConfig(
                                p,
                                prefs.geminiModelId,
                                prefs.geminiVisionModelId,
                                prefs.openRouterModelId,
                                prefs.openRouterVisionModelId,
                                prefs.aiTemperature,
                                prefs.aiMaxTokens
                            )
                        },
                        label = { Text(p.label) }
                    )
                }
            }
        }

        // Google Gemini API Key Card
        NeonGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Key, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Google Gemini API Key", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (keySummary.hasGeminiKey) "Stored encrypted: ${keySummary.geminiKeyMasked}"
                        else "Not configured (enter your own Gemini API key)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (keySummary.hasGeminiKey) HudEmerald else HudAmber
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = geminiInput,
                onValueChange = { geminiInput = it },
                label = { Text("Enter Gemini API Key (AIza...)") },
                singleLine = true,
                visualTransformation = if (showGeminiPlain) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGeminiPlain = !showGeminiPlain }) {
                        Icon(
                            imageVector = if (showGeminiPlain) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle key visibility"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemini_key_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (geminiInput.isNotBlank()) {
                            onSaveGeminiKey(geminiInput)
                            geminiInput = ""
                        }
                    },
                    modifier = Modifier.testTag("save_gemini_key_btn")
                ) { Text("Save") }
                OutlinedButton(
                    onClick = { onTestGeminiKey(geminiInput) },
                    enabled = !isTestingKey,
                    modifier = Modifier.testTag("test_gemini_key_btn")
                ) {
                    if (isTestingKey) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("Test Key")
                }
                if (keySummary.hasGeminiKey) {
                    OutlinedButton(onClick = { onSaveGeminiKey("") }) {
                        Text("Clear")
                    }
                }
            }
            geminiTestResult?.let { res ->
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (res.isValid) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = if (res.isValid) HudEmerald else HudCrimson,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(res.message, style = MaterialTheme.typography.bodySmall, color = if (res.isValid) HudEmerald else HudCrimson)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Gemini Chat & Vision Model", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiModelCatalog.geminiModels.forEach { m ->
                    FilterChip(
                        selected = prefs.geminiModelId == m.id,
                        onClick = {
                            onUpdateAiConfig(
                                prefs.aiProvider,
                                m.id,
                                m.id,
                                prefs.openRouterModelId,
                                prefs.openRouterVisionModelId,
                                prefs.aiTemperature,
                                prefs.aiMaxTokens
                            )
                        },
                        label = { Text(m.label) }
                    )
                }
            }
        }

        // OpenRouter API Key Card
        NeonGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Key, contentDescription = null, tint = theme.secondaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("OpenRouter API Key", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (keySummary.hasOpenRouterKey) "Stored encrypted: ${keySummary.openRouterKeyMasked}"
                        else "Not configured (enter sk-or-v1-... key)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (keySummary.hasOpenRouterKey) HudEmerald else HudAmber
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = openRouterInput,
                onValueChange = { openRouterInput = it },
                label = { Text("Enter OpenRouter API Key (sk-or-...)") },
                singleLine = true,
                visualTransformation = if (showOrPlain) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showOrPlain = !showOrPlain }) {
                        Icon(
                            imageVector = if (showOrPlain) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle key visibility"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("openrouter_key_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (openRouterInput.isNotBlank()) {
                            onSaveOpenRouterKey(openRouterInput)
                            openRouterInput = ""
                        }
                    },
                    modifier = Modifier.testTag("save_openrouter_key_btn")
                ) { Text("Save") }
                OutlinedButton(
                    onClick = { onTestOpenRouterKey(openRouterInput) },
                    enabled = !isTestingKey,
                    modifier = Modifier.testTag("test_openrouter_key_btn")
                ) {
                    Text("Test Key")
                }
                if (keySummary.hasOpenRouterKey) {
                    OutlinedButton(onClick = { onSaveOpenRouterKey("") }) {
                        Text("Clear")
                    }
                }
            }
            openRouterTestResult?.let { res ->
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (res.isValid) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = if (res.isValid) HudEmerald else HudCrimson,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(res.message, style = MaterialTheme.typography.bodySmall, color = if (res.isValid) HudEmerald else HudCrimson)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("OpenRouter Primary Model", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiModelCatalog.openRouterModels.forEach { m ->
                    FilterChip(
                        selected = prefs.openRouterModelId == m.id,
                        onClick = {
                            onUpdateAiConfig(
                                prefs.aiProvider,
                                prefs.geminiModelId,
                                prefs.geminiVisionModelId,
                                m.id,
                                if (m.supportsVision) m.id else prefs.openRouterVisionModelId,
                                prefs.aiTemperature,
                                prefs.aiMaxTokens
                            )
                        },
                        label = { Text(m.label) }
                    )
                }
            }
        }

        // Custom Model ID & Tuning
        NeonGlassCard {
            Text("Inference Parameters & Diagnostics", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customModelInput,
                    onValueChange = { customModelInput = it },
                    label = { Text("Custom Model ID") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val id = customModelInput.trim()
                        if (id.isNotEmpty()) {
                            if (prefs.aiProvider == AiProviderType.GEMINI) {
                                onUpdateAiConfig(prefs.aiProvider, id, id, prefs.openRouterModelId, prefs.openRouterVisionModelId, prefs.aiTemperature, prefs.aiMaxTokens)
                            } else {
                                onUpdateAiConfig(prefs.aiProvider, prefs.geminiModelId, prefs.geminiVisionModelId, id, id, prefs.aiTemperature, prefs.aiMaxTokens)
                            }
                        }
                    }
                ) { Text("Apply") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Temperature: ${"%.2f".format(prefs.aiTemperature)}", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = prefs.aiTemperature,
                onValueChange = {
                    onUpdateAiConfig(prefs.aiProvider, prefs.geminiModelId, prefs.geminiVisionModelId, prefs.openRouterModelId, prefs.openRouterVisionModelId, it, prefs.aiMaxTokens)
                },
                valueRange = 0.0f..1.2f
            )
            Text("Max Output Tokens: ${prefs.aiMaxTokens}", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = prefs.aiMaxTokens.toFloat(),
                onValueChange = {
                    onUpdateAiConfig(prefs.aiProvider, prefs.geminiModelId, prefs.geminiVisionModelId, prefs.openRouterModelId, prefs.openRouterVisionModelId, prefs.aiTemperature, it.toInt())
                },
                valueRange = 256f..4096f
            )
            if (lastLatencyMs > 0L) {
                Text("Last API round-trip latency: ${lastLatencyMs}ms", style = MaterialTheme.typography.bodySmall, color = HudEmerald)
            }
        }
    }
}
