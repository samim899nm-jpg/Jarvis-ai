package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ConversationMessageEntity
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.VoiceReactorButton
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme
import com.example.voice.FemaleVoiceUiState

@Composable
fun AiChatScreen(
    messages: List<ConversationMessageEntity>,
    streamingText: String,
    isStreaming: Boolean,
    personality: AssistantPersonality,
    language: AssistantLanguage,
    activeModelLabel: String,
    voiceState: FemaleVoiceUiState,
    onSelectPersonality: (AssistantPersonality) -> Unit,
    onSelectLanguage: (AssistantLanguage) -> Unit,
    onSendMessage: (String) -> Unit,
    onToggleVoice: () -> Unit,
    onClearConversation: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalJarvisTheme.current
    var inputText by remember { mutableStateOf("") }
    var exportStatus by remember { mutableStateOf<String?>(null) }

    val exportChatLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val transcript = buildString {
                    messages.forEach { m ->
                        append("[${m.role.uppercase()}] (${m.providerName}/${m.modelName})\n${m.content}\n\n")
                    }
                }
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(transcript.toByteArray(Charsets.UTF_8))
                }
                exportStatus = "Exported ${messages.size} messages."
            }.onFailure {
                exportStatus = "Export failed: ${it.message}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        NeonGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Psychology, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("JARVIS Neural Chat", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "$activeModelLabel • ${personality.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.primaryNeon
                        )
                    }
                }
                Row {
                    IconButton(onClick = { exportChatLauncher.launch("jarvis_chat_history.txt") }) {
                        Icon(Icons.Default.Download, contentDescription = "Export chat", tint = theme.primaryNeon)
                    }
                    IconButton(onClick = onClearConversation) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear conversation")
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistantLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = language == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang.label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistantPersonality.entries.forEach { p ->
                    FilterChip(
                        selected = personality == p,
                        onClick = { onSelectPersonality(p) },
                        label = { Text(p.label) }
                    )
                }
            }
            exportStatus?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = HudEmerald)
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty() && !isStreaming) {
                item {
                    NeonGlassCard {
                        Text(
                            text = "Good day. Ask me to explain concepts, write code, converse in Bengali, Hindi, or English, or control Android device settings.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                NeonGlassCard(
                    borderColor = if (isUser) theme.secondaryNeon else theme.primaryNeon
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isUser) "YOU" else "JARVIS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isUser) theme.secondaryNeon else theme.primaryNeon
                        )
                        if (!isUser && msg.providerName.isNotBlank()) {
                            Text(
                                text = msg.providerName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (isStreaming) {
                item {
                    NeonGlassCard(borderColor = HudEmerald) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("JARVIS is responding...", style = MaterialTheme.typography.labelSmall, color = HudEmerald)
                        }
                        if (streamingText.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(streamingText, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VoiceReactorButton(
                isListening = voiceState.isListening,
                rmsLevel = voiceState.rmsLevel,
                onClick = onToggleVoice
            )
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("Message JARVIS (${language.label})") },
                singleLine = false,
                maxLines = 3,
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                val text = inputText
                                inputText = ""
                                onSendMessage(text)
                            }
                        },
                        modifier = Modifier.testTag("chat_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = theme.primaryNeon)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input")
            )
        }
    }
}
