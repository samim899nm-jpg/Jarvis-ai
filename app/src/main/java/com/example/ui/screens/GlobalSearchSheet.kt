package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ConversationSessionEntity
import com.example.model.InstalledAppInfo
import com.example.model.JarvisToolId
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchSheet(
    sessions: List<ConversationSessionEntity>,
    installedApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onSelectSession: (ConversationSessionEntity) -> Unit,
    onSelectTool: (JarvisToolId) -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenModelManager: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    var query by remember { mutableStateOf("") }
    val q = query.trim()

    val matchedSessions = remember(q, sessions) {
        sessions.filter { q.isBlank() || it.title.contains(q, true) }.take(5)
    }
    val matchedTools = remember(q) {
        JarvisToolId.entries.filter { q.isBlank() || it.title.contains(q, true) || it.subtitle.contains(q, true) }.take(5)
    }
    val matchedApps = remember(q, installedApps) {
        if (q.isBlank()) emptyList()
        else installedApps.filter { it.appName.contains(q, true) }.take(5)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Search Everything", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = palette.textPrimary)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().testTag("global_search_input"),
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search chats, tools, settings, apps...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            LazyColumn(
                modifier = Modifier.height(360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (q.isBlank() || "model".contains(q, true) || "api".contains(q, true) || "key".contains(q, true)) {
                    item {
                        V3SurfaceCard(
                            contentPadding = PaddingValues(12.dp),
                            onClick = {
                                onDismiss()
                                onOpenModelManager()
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, tint = palette.accent)
                                Text("Gemini API Key Setup", color = palette.textPrimary)
                            }
                        }
                    }
                }
                if (q.isBlank() || "setting".contains(q, true) || "voice".contains(q, true) || "theme".contains(q, true)) {
                    item {
                        V3SurfaceCard(
                            contentPadding = PaddingValues(12.dp),
                            onClick = {
                                onDismiss()
                                onOpenSettings()
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, tint = palette.accentCyan)
                                Text("Settings Center", color = palette.textPrimary)
                            }
                        }
                    }
                }

                items(matchedTools.size) { idx ->
                    val tool = matchedTools[idx]
                    V3SurfaceCard(
                        contentPadding = PaddingValues(12.dp),
                        onClick = {
                            onDismiss()
                            onSelectTool(tool)
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(toolIconFor(tool), contentDescription = null, tint = palette.accent)
                            Column {
                                Text(tool.title, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(tool.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1)
                            }
                        }
                    }
                }

                items(matchedSessions.size) { idx ->
                    val s = matchedSessions[idx]
                    V3SurfaceCard(
                        contentPadding = PaddingValues(12.dp),
                        onClick = {
                            onDismiss()
                            onSelectSession(s)
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = palette.accentSoft)
                            Column {
                                Text(s.title, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Conversation", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                            }
                        }
                    }
                }

                items(matchedApps.size) { idx ->
                    val app = matchedApps[idx]
                    V3SurfaceCard(
                        contentPadding = PaddingValues(12.dp),
                        onClick = {
                            onDismiss()
                            onLaunchApp(app)
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Apps, contentDescription = null, tint = palette.accent)
                            Column {
                                Text(app.appName, color = palette.textPrimary)
                                Text("Installed App", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
