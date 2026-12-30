package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.local.NoteEntity
import com.example.ui.components.HoloTopBar
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotesScreen(
    notes: List<NoteEntity>,
    onSaveNote: (title: String, content: String, id: Long, isPinned: Boolean) -> Unit,
    onTogglePin: (Long, Boolean) -> Unit,
    onToggleDone: (Long, Boolean) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onShareNote: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current

    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }
    var isCreating by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("") }
    var draftContent by remember { mutableStateOf("") }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingNote = null
                    draftTitle = ""
                    draftContent = ""
                    isCreating = true
                },
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                modifier = Modifier.testTag("notes_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create note")
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                HoloTopBar(
                    title = "Notes & Quick Tasks",
                    subtitle = "${notes.size} saved notes (Room persistent)",
                    onBack = onBack
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (notes.isEmpty()) {
                        item {
                            V3SurfaceCard(accentBorder = true) {
                                Text(
                                    text = "No notes yet. Tap + or tell JARVIS \"Take a note to buy coffee\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    } else {
                        items(notes, key = { it.id }) { note ->
                            V3SurfaceCard(
                                accentBorder = note.isPinned,
                                contentPadding = PaddingValues(14.dp),
                                onClick = {
                                    editingNote = note
                                    draftTitle = note.title
                                    draftContent = note.content
                                    isCreating = true
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        IconButton(onClick = { onToggleDone(note.id, !note.isChecklistDone) }) {
                                            Icon(
                                                imageVector = if (note.isChecklistDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                contentDescription = "Toggle done",
                                                tint = if (note.isChecklistDone) palette.success else palette.textMuted
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = note.title,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    textDecoration = if (note.isChecklistDone) TextDecoration.LineThrough else TextDecoration.None
                                                ),
                                                color = palette.textPrimary
                                            )
                                            Text(
                                                text = formatNoteTime(note.updatedAtMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.textMuted
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = { onTogglePin(note.id, !note.isPinned) }) {
                                            Icon(
                                                Icons.Rounded.PushPin,
                                                contentDescription = "Pin note",
                                                tint = if (note.isPinned) palette.accent else palette.textMuted
                                            )
                                        }
                                        IconButton(onClick = { onShareNote("${note.title}\n\n${note.content}") }) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Share note", tint = palette.accentCyan)
                                        }
                                        IconButton(onClick = { onDeleteNote(note.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = palette.danger)
                                        }
                                    }
                                }
                                if (note.content != note.title) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = note.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(64.dp)) }
                }
            }
        }
    }

    if (isCreating) {
        AlertDialog(
            onDismissRequest = { isCreating = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = if (editingNote == null) "New Note" else "Edit Note",
                    color = palette.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("notes_title_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = draftContent,
                        onValueChange = { draftContent = it },
                        label = { Text("Note Content") },
                        minLines = 3,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth().testTag("notes_content_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveNote(
                            draftTitle,
                            draftContent,
                            editingNote?.id ?: 0L,
                            editingNote?.isPinned ?: false
                        )
                        isCreating = false
                    },
                    modifier = Modifier.testTag("notes_save_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { isCreating = false }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }
}

private fun formatNoteTime(ts: Long): String =
    SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(ts))
