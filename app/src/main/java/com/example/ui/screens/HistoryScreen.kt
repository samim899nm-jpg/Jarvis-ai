package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ConversationSessionEntity
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    sessions: List<ConversationSessionEntity>,
    activeSessionId: Long,
    onOpenSession: (ConversationSessionEntity) -> Unit,
    onNewChat: () -> Unit,
    onRenameSession: (Long, String) -> Unit,
    onTogglePinSession: (ConversationSessionEntity) -> Unit,
    onDeleteSession: (Long) -> Unit
) {
    val palette = LocalJarvisPalette.current
    var search by remember { mutableStateOf("") }
    var renamingSession by remember { mutableStateOf<ConversationSessionEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var pendingDeleteSession by remember { mutableStateOf<ConversationSessionEntity?>(null) }

    val sortedFiltered = remember(sessions, search) {
        sessions
            .sortedWith(compareByDescending<ConversationSessionEntity> { it.isPinned }.thenByDescending { it.updatedAt })
            .filter { search.isBlank() || it.title.contains(search, ignoreCase = true) }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Chat History",
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "${sessions.size} saved conversation${if (sessions.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                    Button(
                        onClick = onNewChat,
                        modifier = Modifier.testTag("history_new_chat_btn"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Chat")
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input"),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search saved chats...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
            }

            if (sortedFiltered.isEmpty()) {
                item {
                    V3SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (search.isBlank()) "No saved conversations yet." else "No matching conversations found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }

            items(sortedFiltered, key = { it.id }) { session ->
                V3SurfaceCard(
                    accentBorder = session.id == activeSessionId,
                    onClick = { onOpenSession(session) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_session_${session.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${formatSessionDateTime(session.updatedAt)} • ${session.modelId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { onTogglePinSession(session) },
                                modifier = Modifier.testTag("history_pin_${session.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = "Pin chat",
                                    tint = if (session.isPinned) palette.accent else palette.textMuted
                                )
                            }
                            IconButton(
                                onClick = {
                                    renamingSession = session
                                    renameText = session.title
                                },
                                modifier = Modifier.testTag("history_rename_${session.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename chat", tint = palette.textMuted)
                            }
                            IconButton(
                                onClick = { pendingDeleteSession = session },
                                modifier = Modifier.testTag("history_delete_${session.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete chat", tint = palette.danger)
                            }
                        }
                    }
                }
            }
        }
    }

    renamingSession?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingSession = null },
            containerColor = palette.surface,
            title = { Text("Rename Chat", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_rename_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameSession(target.id, renameText)
                        renamingSession = null
                    },
                    modifier = Modifier.testTag("history_rename_save_btn")
                ) { Text("Save", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { renamingSession = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

    pendingDeleteSession?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSession = null },
            containerColor = palette.surface,
            title = { Text("Delete Conversation?", color = palette.textPrimary) },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${target.title}\"? This removes all messages in this chat.",
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSession(target.id)
                        pendingDeleteSession = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.danger),
                    modifier = Modifier.testTag("history_delete_confirm_btn")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSession = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }
}

internal fun formatSessionDateTime(ts: Long): String =
    SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(ts))
