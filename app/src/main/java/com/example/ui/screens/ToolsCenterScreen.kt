package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurCircular
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.JarvisToolId
import com.example.ui.components.V3QuickActionTile
import com.example.ui.components.V3SectionHeader
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun ToolsCenterScreen(
    onOpenToolChat: (JarvisToolId) -> Unit,
    onOpenCodeWorkspace: () -> Unit,
    onOpenVisionWorkspace: () -> Unit,
    onOpenWebWorkspace: () -> Unit,
    onOpenDeviceAssistant: () -> Unit,
    onToggleFloatingOrb: () -> Unit,
    isFloatingActive: Boolean,
    floatingStatus: String = "",
    onOpenAiCall: () -> Unit = {},
    onOpenAiOrb: () -> Unit = {},
    onOpenVoiceStudio: () -> Unit = {},
    onOpenFloatingAssistant: () -> Unit = {},
    onOpenFiles: () -> Unit = {},
    onOpenContacts: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    val palette = LocalJarvisPalette.current
    var search by remember { mutableStateOf("") }
    val filteredTools = remember(search) {
        JarvisToolId.entries.filter {
            search.isBlank() ||
                it.title.contains(search, ignoreCase = true) ||
                it.subtitle.contains(search, ignoreCase = true)
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "AI Tools & Workspaces",
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary
                )
                Text(
                    text = "Specialized assistants, coding workspace, vision, and Android control",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().testTag("tools_search_input"),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search tools & capabilities...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
            }

            item {
                V3SectionHeader(title = "Dedicated Workspaces")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V3QuickActionTile(
                        title = "Code Studio",
                        subtitle = "11 languages + HTML",
                        icon = Icons.Rounded.Code,
                        tint = palette.accent,
                        onClick = onOpenCodeWorkspace,
                        modifier = Modifier.weight(1f).testTag("workspace_code_tile")
                    )
                    V3QuickActionTile(
                        title = "Vision OCR",
                        subtitle = "Camera & photos",
                        icon = Icons.Rounded.ImageSearch,
                        tint = palette.accentCyan,
                        onClick = onOpenVisionWorkspace,
                        modifier = Modifier.weight(1f).testTag("workspace_vision_tile")
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V3QuickActionTile(
                        title = "Web AI",
                        subtitle = "Browse & summarize",
                        icon = Icons.Rounded.Public,
                        tint = palette.accentSoft,
                        onClick = onOpenWebWorkspace,
                        modifier = Modifier.weight(1f).testTag("workspace_web_tile")
                    )
                    V3QuickActionTile(
                        title = "Device Hub",
                        subtitle = "Controls & wizard",
                        icon = Icons.Rounded.PhoneAndroid,
                        tint = palette.accent,
                        onClick = onOpenDeviceAssistant,
                        modifier = Modifier.weight(1f).testTag("workspace_device_tile")
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V3QuickActionTile(
                        title = "AI Calling",
                        subtitle = "Duplex voice call",
                        icon = Icons.Rounded.Call,
                        tint = palette.accentCyan,
                        onClick = onOpenAiCall,
                        modifier = Modifier.weight(1f).testTag("workspace_call_tile")
                    )
                    V3QuickActionTile(
                        title = "Neural Orb",
                        subtitle = "3D Holo Core",
                        icon = Icons.Rounded.BlurCircular,
                        tint = palette.accent,
                        onClick = onOpenAiOrb,
                        modifier = Modifier.weight(1f).testTag("workspace_orb_tile")
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V3QuickActionTile(
                        title = "Voice Studio",
                        subtitle = "Male / Female",
                        icon = Icons.Rounded.RecordVoiceOver,
                        tint = palette.accentSoft,
                        onClick = onOpenVoiceStudio,
                        modifier = Modifier.weight(1f).testTag("workspace_voice_studio_tile")
                    )
                    V3QuickActionTile(
                        title = "Files & PDF",
                        subtitle = "SAF & PdfRenderer",
                        icon = Icons.Rounded.FolderOpen,
                        tint = palette.accentCyan,
                        onClick = onOpenFiles,
                        modifier = Modifier.weight(1f).testTag("workspace_files_tile")
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V3QuickActionTile(
                        title = "Contacts",
                        subtitle = "Call & SMS",
                        icon = Icons.Rounded.Contacts,
                        tint = palette.accent,
                        onClick = onOpenContacts,
                        modifier = Modifier.weight(1f).testTag("workspace_contacts_tile")
                    )
                    V3QuickActionTile(
                        title = "Notifications",
                        subtitle = "Feed & read aloud",
                        icon = Icons.Rounded.NotificationsActive,
                        tint = palette.accentCyan,
                        onClick = onOpenNotifications,
                        modifier = Modifier.weight(1f).testTag("workspace_notifications_tile")
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V3QuickActionTile(
                        title = "Notes",
                        subtitle = "Lists & memories",
                        icon = Icons.Rounded.NoteAlt,
                        tint = palette.accent,
                        onClick = onOpenNotes,
                        modifier = Modifier.weight(1f).testTag("workspace_notes_tile")
                    )
                    V3QuickActionTile(
                        title = "Floating Hub",
                        subtitle = "Overlay control",
                        icon = Icons.Rounded.Layers,
                        tint = palette.accentSoft,
                        onClick = onOpenFloatingAssistant,
                        modifier = Modifier.weight(1f).testTag("workspace_floating_hub_tile")
                    )
                }
                Spacer(Modifier.height(10.dp))
                V3QuickActionTile(
                    title = "About JARVIS 5.0",
                    subtitle = "Architecture, telemetry & Android boundaries",
                    icon = Icons.Rounded.Info,
                    tint = palette.textSecondary,
                    onClick = onOpenAbout,
                    modifier = Modifier.fillMaxWidth().testTag("workspace_about_tile")
                )
                Spacer(Modifier.height(10.dp))
                V3SurfaceCard(
                    accentBorder = isFloatingActive,
                    onClick = onToggleFloatingOrb,
                    modifier = Modifier.fillMaxWidth().testTag("workspace_floating_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Layers, contentDescription = null, tint = palette.accent)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isFloatingActive) "Glowing Orb Active Over Apps" else "Launch Floating Glowing Orb",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = floatingStatus.takeIf { it.isNotBlank() && it != "Overlay inactive" }
                                    ?: "Use voice, screen reading, and code fixes inside any app",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }

            item {
                V3SectionHeader(title = "AI Prompt Assistants", subtitle = "Opens a pre-tuned conversation")
            }

            items(filteredTools, key = { it.id }) { tool ->
                V3SurfaceCard(
                    onClick = {
                        when (tool) {
                            JarvisToolId.CODE_ASSISTANT -> onOpenCodeWorkspace()
                            JarvisToolId.IMAGE_UNDERSTANDING -> onOpenVisionWorkspace()
                            JarvisToolId.WEB_BROWSER -> onOpenWebWorkspace()
                            JarvisToolId.NOTES_MANAGER -> onOpenNotes()
                            else -> onOpenToolChat(tool)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("tool_card_${tool.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(toolIconFor(tool), contentDescription = tool.title, tint = palette.accent, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tool.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = palette.textPrimary
                            )
                            Text(
                                text = tool.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
