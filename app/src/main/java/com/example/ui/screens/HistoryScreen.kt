package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ConversationMessageEntity
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LocalJarvisTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class SavedSessionSummary(
    val sessionId: Long,
    val subject: String,
    val previewTitle: String,
    val messageCount: Int,
    val lastTimestamp: Long
)

@Composable
fun HistoryScreen(
    messages: List<ConversationMessageEntity>,
    onOpenSession: (sessionId: Long, subject: String) -> Unit,
    onClearAll: () -> Unit
) {
    val theme = LocalJarvisTheme.current
    val dateFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    val sessions = remember(messages) {
        messages
            .groupBy { it.sessionId }
            .map { (sid, list) ->
                val sorted = list.sortedBy { it.timestamp }
                val firstUser = sorted.firstOrNull { it.role == "user" } ?: sorted.first()
                SavedSessionSummary(
                    sessionId = sid,
                    subject = firstUser.subject.ifBlank { "General" },
                    previewTitle = firstUser.content.replace("\n[Image Attached]", "").trim(),
                    messageCount = sorted.size,
                    lastTimestamp = sorted.last().timestamp
                )
            }
            .sortedByDescending { it.lastTimestamp }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.History, contentDescription = null, tint = theme.primaryNeon)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Saved Chat History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${sessions.size} conversations • Tap to resume", style = MaterialTheme.typography.bodySmall, color = theme.primaryNeon)
                }
            }
            if (sessions.isNotEmpty()) {
                IconButton(
                    onClick = onClearAll,
                    modifier = Modifier.testTag("history_clear_btn")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear all chats", tint = theme.secondaryNeon)
                }
            }
        }

        if (sessions.isEmpty()) {
            NeonGlassCard(borderColor = theme.secondaryNeon) {
                Text(
                    text = "No saved conversations yet. Start chatting with Gemini on the Chat tab.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(sessions, key = { it.sessionId }) { summary ->
                    NeonGlassCard(
                        borderColor = theme.primaryNeon,
                        modifier = Modifier.clickable { onOpenSession(summary.sessionId, summary.subject) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = summary.subject.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.primaryNeon,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${summary.messageCount} msgs • ${dateFormat.format(Date(summary.lastTimestamp))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.AutoMirrored.Filled.Chat,
                                contentDescription = null,
                                tint = theme.secondaryNeon
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = summary.previewTitle.ifBlank { "Conversation" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }
}
