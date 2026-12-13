package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiModelProfile
import com.example.ai.AiProviderMode
import com.example.ai.AiProviderType
import com.example.ai.SpeedMode
import com.example.ai.StoredApiCredential
import com.example.ai.getAppCheckDiagnosticStatus
import com.example.data.local.JarvisUserPreferences
import com.example.security.SecureCredentialStore
import com.example.ui.components.V3SectionHeader
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.ModelManagerUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelManagerScreen(
    prefs: JarvisUserPreferences,
    modelState: ModelManagerUiState,
    onRunHealthCheck: () -> Unit,
    onTestAllCredentials: () -> Unit,
    onTestCredential: (StoredApiCredential) -> Unit,
    onSaveCredential: (label: String, provider: AiProviderType, key: String, baseUrl: String, editId: String?) -> Unit,
    onToggleCredentialEnabled: (String) -> Unit,
    onDeleteCredential: (String) -> Unit,
    onSelectCredential: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onToggleModelEnabled: (String) -> Unit,
    onToggleFallbackModel: (String) -> Unit,
    onSaveCustomModel: (name: String, slug: String, provider: AiProviderType, vision: Boolean, ctx: Int, baseUrl: String, editId: String?) -> Unit,
    onDeleteModel: (String) -> Unit,
    onSetProviderMode: (AiProviderMode) -> Unit,
    onSetSpeedMode: (SpeedMode) -> Unit,
    onSetTimeoutAndRetries: (Int, Int) -> Unit,
    onSetTemperatureAndTokens: (Float, Int) -> Unit,
    onSetMasterPrompt: (String) -> Unit,
    onQuickSaveGeminiKey: (String) -> Unit = { key ->
        onSaveCredential("Gemini API Key", AiProviderType.GEMINI_DIRECT, key, "", null)
    },
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    val appCheck = remember { getAppCheckDiagnosticStatus() }
    var quickGeminiKey by remember { mutableStateOf("") }
    var showAdvancedModels by remember { mutableStateOf(false) }

    var showKeyDialog by remember { mutableStateOf(false) }
    var editCred by remember { mutableStateOf<StoredApiCredential?>(null) }
    var keyLabel by remember { mutableStateOf("") }
    var keyProvider by remember { mutableStateOf(AiProviderType.GEMINI_DIRECT) }
    var keySecret by remember { mutableStateOf("") }
    var keyBaseUrl by remember { mutableStateOf("") }

    var showModelDialog by remember { mutableStateOf(false) }
    var editModel by remember { mutableStateOf<AiModelProfile?>(null) }
    var modelName by remember { mutableStateOf("") }
    var modelSlug by remember { mutableStateOf("") }
    var modelProvider by remember { mutableStateOf(AiProviderType.OPENROUTER) }
    var modelVision by remember { mutableStateOf(true) }
    var modelBaseUrl by remember { mutableStateOf("") }

    var masterPromptInput by remember(prefs.masterPrompt) { mutableStateOf(prefs.masterPrompt) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                        }
                        Column {
                            Text("Gemini API Key Setup", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                            Text("Paste only your Gemini API key — latest models run automatically", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                    }
                }
            }

            // 1-Tap Gemini API Key Card (No model setup needed)
            item(key = "quick_gemini_card") {
                V3SurfaceCard(elevated = true, accentBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "1-Tap Gemini API Key",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        V3StatusPill(
                            label = if (modelState.healthOk == true) "Active" else "Auto Gemini 2.5",
                            color = if (modelState.healthOk == true) palette.accent else palette.accentCyan
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Just paste your Gemini API key (AIza...). Latest Gemini 2.5 Flash, Pro & Flash-Lite work automatically across all tools — nothing else to add.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = quickGeminiKey,
                        onValueChange = { quickGeminiKey = it },
                        label = { Text("Paste Gemini API Key (AIza...)") },
                        singleLine = true,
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
                                val clean = quickGeminiKey.trim()
                                if (clean.isNotBlank()) {
                                    onQuickSaveGeminiKey(clean)
                                    quickGeminiKey = ""
                                }
                            },
                            enabled = quickGeminiKey.trim().isNotBlank(),
                            modifier = Modifier.weight(1f).testTag("quick_gemini_key_save_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Activate Gemini")
                        }
                        OutlinedButton(
                            onClick = onRunHealthCheck,
                            enabled = !modelState.isTestingHealth,
                            modifier = Modifier.testTag("model_health_check_btn")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (modelState.isTestingHealth) "Testing..." else "Test")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(modelState.healthSummary, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                }
            }

            // Encrypted API Keys & Endpoints Section
            item {
                V3SectionHeader(
                    title = "Encrypted API Keys (${modelState.credentials.size})",
                    subtitle = "Protected with Android Keystore AES-GCM",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (modelState.credentials.isNotEmpty()) {
                                TextButton(onClick = onTestAllCredentials, enabled = !modelState.isTestingAllCredentials) {
                                    Text(if (modelState.isTestingAllCredentials) "Testing..." else "Test All", color = palette.accentCyan)
                                }
                            }
                            Button(
                                onClick = {
                                    editCred = null
                                    keyLabel = ""
                                    keyProvider = AiProviderType.GEMINI_DIRECT
                                    keySecret = ""
                                    keyBaseUrl = ""
                                    showKeyDialog = true
                                },
                                modifier = Modifier.testTag("add_api_key_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Key")
                            }
                        }
                    }
                )
            }

            if (showKeyDialog) {
                item(key = "inline_key_editor") {
                    V3SurfaceCard(elevated = true, accentBorder = true) {
                        Text(
                            text = if (editCred == null) "Add Encrypted API Key" else "Edit API Key",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(AiProviderType.GEMINI_DIRECT, AiProviderType.OPENROUTER, AiProviderType.CUSTOM_OPENAI).forEach { p ->
                                FilterChip(selected = keyProvider == p, onClick = { keyProvider = p }, label = { Text(p.label) })
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = keyLabel,
                            onValueChange = { keyLabel = it },
                            label = { Text("Label (optional, e.g. Personal Gemini)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("cred_label_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = keySecret,
                            onValueChange = { raw ->
                                keySecret = raw
                                if (editCred == null && keyBaseUrl.isBlank()) {
                                    AiProviderType.detectFromApiKey(raw)?.let { detected ->
                                        keyProvider = detected
                                    }
                                }
                            },
                            label = { Text("API Key / Token") },
                            placeholder = { Text("AIza... or sk-or-...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("cred_secret_input")
                        )
                        if (keyProvider == AiProviderType.CUSTOM_OPENAI) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = keyBaseUrl,
                                onValueChange = { keyBaseUrl = it },
                                label = { Text("Base URL (e.g. https://api.openai.com/v1)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showKeyDialog = false }) { Text("Cancel") }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    onSaveCredential(keyLabel, keyProvider, keySecret, keyBaseUrl, editCred?.id)
                                    showKeyDialog = false
                                },
                                modifier = Modifier.testTag("cred_save_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) { Text("Save & Verify") }
                        }
                    }
                }
            }

            if (modelState.credentials.isEmpty()) {
                item {
                    V3SurfaceCard {
                        Text(
                            text = "No personal API keys stored yet. Add a Google Gemini API key, OpenRouter key, or custom OpenAI-compatible key to chat reliably even on sideloaded APKs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            } else {
                items(modelState.credentials, key = { it.id }) { cred ->
                    val isSelected = cred.id == prefs.activeCredentialId
                    V3SurfaceCard(accentBorder = isSelected) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, tint = if (cred.enabled) palette.accent else palette.textMuted)
                                Column {
                                    Text(cred.label, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    Text(
                                        text = "${cred.providerType.label} • ${SecureCredentialStore.maskSecret(cred.apiKey)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                    Text(
                                        text = cred.lastTestSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when (cred.lastTestHealthy) {
                                            true -> palette.accent
                                            false -> palette.danger
                                            null -> palette.textMuted
                                        }
                                    )
                                }
                            }
                            Switch(checked = cred.enabled, onCheckedChange = { onToggleCredentialEnabled(cred.id) })
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onSelectCredential(cred.id) }) {
                                Text(if (isSelected) "Primary" else "Use Primary")
                            }
                            OutlinedButton(onClick = { onTestCredential(cred) }) {
                                Text("Test")
                            }
                            IconButton(onClick = {
                                editCred = cred
                                keyLabel = cred.label
                                keyProvider = cred.providerType
                                keySecret = cred.apiKey
                                keyBaseUrl = cred.customBaseUrl
                                showKeyDialog = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit Key", tint = palette.textSecondary)
                            }
                            IconButton(onClick = { onDeleteCredential(cred.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Key", tint = palette.danger)
                            }
                        }
                    }
                }
            }

            // Collapsible Advanced Models & Routing (Optional — Gemini key works without opening this)
            item(key = "advanced_models_toggle") {
                val activeName = prefs.aiModels.firstOrNull { it.id == prefs.activeModelId }?.displayName ?: "Gemini 2.5 Flash"
                V3SurfaceCard(onClick = { showAdvancedModels = !showAdvancedModels }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Advanced: Models, Routing & Prompts", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text(
                                text = "Auto: $activeName • ${prefs.aiProviderMode.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        Text(
                            text = if (showAdvancedModels) "Hide" else "Customize",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent
                        )
                    }
                }
            }

            if (showAdvancedModels) {
                item(key = "routing_mode_card") {
                    V3SurfaceCard {
                        V3SectionHeader(title = "Provider Routing Mode")
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AiProviderMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = prefs.aiProviderMode == mode,
                                    onClick = { onSetProviderMode(mode) },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "App Check status: ${appCheck.providerMode} — ${appCheck.summary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                }

                item(key = "models_section_header") {
                    V3SectionHeader(
                        title = "AI Models & Fallbacks",
                        subtitle = "Optional: built-in Gemini 2.5 models work automatically",
                        trailing = {
                            OutlinedButton(
                                onClick = {
                                    editModel = null
                                    modelName = ""
                                    modelSlug = ""
                                    modelProvider = AiProviderType.OPENROUTER
                                    modelVision = true
                                    modelBaseUrl = ""
                                    showModelDialog = true
                                },
                                modifier = Modifier.testTag("add_custom_model_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Model")
                            }
                        }
                    )
                }

                if (showModelDialog) {
                    item(key = "inline_model_editor") {
                        V3SurfaceCard(elevated = true, accentBorder = true) {
                            Text(
                                text = if (editModel == null) "Add Custom Model" else "Edit Custom Model",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(AiProviderType.GEMINI_DIRECT, AiProviderType.OPENROUTER, AiProviderType.CUSTOM_OPENAI).forEach { p ->
                                    FilterChip(selected = modelProvider == p, onClick = { modelProvider = p }, label = { Text(p.label) })
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = modelName,
                                onValueChange = { modelName = it },
                                label = { Text("Display Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("custom_model_name_input")
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = modelSlug,
                                onValueChange = { modelSlug = it },
                                label = { Text("Model Slug / ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("custom_model_slug_input")
                            )
                            if (modelProvider == AiProviderType.CUSTOM_OPENAI) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = modelBaseUrl,
                                    onValueChange = { modelBaseUrl = it },
                                    label = { Text("Endpoint URL override (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = modelVision, onCheckedChange = { modelVision = it })
                                Text("Supports image vision", color = palette.textPrimary)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { showModelDialog = false }) { Text("Cancel") }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        onSaveCustomModel(modelName, modelSlug, modelProvider, modelVision, 128_000, modelBaseUrl, editModel?.id)
                                        showModelDialog = false
                                    },
                                    modifier = Modifier.testTag("custom_model_save_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                                ) { Text("Save Model") }
                            }
                        }
                    }
                }

                items(prefs.aiModels, key = { it.id }) { m ->
                    val isActive = m.id == prefs.activeModelId
                    val isFallback = m.id in prefs.fallbackModelIds
                    V3SurfaceCard(
                        accentBorder = isActive,
                        onClick = { onSelectModel(m.id) },
                        modifier = Modifier.testTag("model_card_${m.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (isActive) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Active", tint = palette.accent, modifier = Modifier.size(18.dp))
                                    }
                                    Text(m.displayName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = palette.textPrimary)
                                }
                                Text(
                                    text = "${m.providerType.label} • ${m.modelSlug}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Switch(checked = m.enabled, onCheckedChange = { onToggleModelEnabled(m.id) })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = isFallback, onCheckedChange = { onToggleFallbackModel(m.id) })
                                Text("Fallback", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                            if (!m.isBuiltIn) {
                                Row {
                                    IconButton(onClick = {
                                        editModel = m
                                        modelName = m.displayName
                                        modelSlug = m.modelSlug
                                        modelProvider = m.providerType
                                        modelVision = m.supportsVision
                                        modelBaseUrl = m.customBaseUrl
                                        showModelDialog = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Model", tint = palette.textSecondary)
                                    }
                                    IconButton(onClick = { onDeleteModel(m.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Model", tint = palette.danger)
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "generation_settings_card") {
                    V3SurfaceCard {
                        V3SectionHeader(title = "Generation & Reliability")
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
                        Text("Timeout: ${prefs.requestTimeoutSeconds}s • Max Retries: ${prefs.maxRetries}", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Slider(
                            value = prefs.requestTimeoutSeconds.toFloat(),
                            onValueChange = { onSetTimeoutAndRetries(it.toInt(), prefs.maxRetries) },
                            valueRange = 10f..90f
                        )
                        Slider(
                            value = prefs.maxRetries.toFloat(),
                            onValueChange = { onSetTimeoutAndRetries(prefs.requestTimeoutSeconds, it.toInt()) },
                            valueRange = 0f..4f,
                            steps = 3
                        )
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
}
