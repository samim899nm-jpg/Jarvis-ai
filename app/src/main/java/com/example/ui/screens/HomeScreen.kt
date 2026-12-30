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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurCircular
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ActionLogEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisUserPreferences
import com.example.model.AiOrbState
import com.example.model.DeviceTelemetry
import com.example.model.JarvisToolId
import com.example.model.RecentLaunchedApp
import com.example.ui.components.V3QuickActionTile
import com.example.ui.components.V3SectionHeader
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.ModelManagerUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    prefs: JarvisUserPreferences,
    orbState: AiOrbState,
    audioLevel: Float,
    telemetry: DeviceTelemetry,
    modelState: ModelManagerUiState,
    recentSessions: List<ConversationSessionEntity>,
    recentActions: List<ActionLogEntity>,
    isFloatingOrbActive: Boolean,
    onOrbClick: () -> Unit,
    onOpenVoice: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSession: (ConversationSessionEntity) -> Unit,
    onOpenTool: (JarvisToolId) -> Unit,
    onOpenDeviceAssistant: () -> Unit,
    onOpenModelManager: () -> Unit,
    onToggleFloatingOrb: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit = {},
    recentLaunchedApps: List<RecentLaunchedApp> = emptyList(),
    onLaunchRecentApp: (RecentLaunchedApp) -> Unit = {},
    onOpenAiCall: () -> Unit = {},
    onOpenAiOrb: () -> Unit = {},
    onOpenWebSearch: () -> Unit = {},
    onOpenFiles: () -> Unit = {},
    onOpenContacts: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenVoiceStudio: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenFloatingAssistant: () -> Unit = {}
) {
    val palette = LocalJarvisPalette.current
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Ready anytime"
        }
    }

    val hasAnyApiKey = modelState.hasKey
    val statusColor = when {
        !hasAnyApiKey -> palette.warning
        modelState.healthOk == true -> palette.accent
        modelState.healthOk == false -> palette.danger
        else -> if (telemetry.networkConnected) palette.accentCyan else palette.warning
    }
    val activeLabel = modelState.activeModelDisplayName.ifBlank { "${modelState.activeProviderType.shortName} Auto" }
    val statusLabel = when {
        !telemetry.networkConnected -> "Offline • Device Controls Ready"
        !hasAnyApiKey -> "Add AI API Key • Tap Here"
        modelState.healthOk == true -> "$activeLabel • Connected"
        modelState.healthOk == false -> "Connection issue • Tap to Retry"
        else -> activeLabel
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "$greeting, ${prefs.userName}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "JARVIS 5 • Holographic AI Companion",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenHistory,
                            modifier = Modifier.testTag("home_history_button")
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = "History", tint = palette.textPrimary)
                        }
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("home_search_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Global Search", tint = palette.textPrimary)
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = palette.textPrimary)
                        }
                    }
                }
            }

            // Hero Compact AI Orb Card
            item {
                V3SurfaceCard(
                    elevated = true,
                    accentBorder = true,
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            V3StatusPill(
                                label = statusLabel,
                                color = statusColor,
                                icon = Icons.Rounded.Tune,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .testTag("home_model_pill"),
                                onClick = onOpenModelManager
                            )
                            Spacer(Modifier.width(8.dp))
                            V3StatusPill(
                                label = if (isFloatingOrbActive) "Floating On" else "Floating Off",
                                color = if (isFloatingOrbActive) palette.accent else palette.textMuted,
                                icon = Icons.Rounded.Layers,
                                modifier = Modifier.testTag("home_floating_pill"),
                                onClick = onToggleFloatingOrb
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        JarvisAiOrb(
                            state = orbState,
                            audioLevel = audioLevel,
                            quality = prefs.animationQuality,
                            size = 152.dp,
                            onClick = onOrbClick,
                            modifier = Modifier.testTag("home_ai_orb")
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = when (orbState) {
                                AiOrbState.LISTENING -> "Listening to you..."
                                AiOrbState.SPEAKING -> "Speaking..."
                                AiOrbState.THINKING -> "Thinking..."
                                AiOrbState.CONNECTING -> "Connecting..."
                                AiOrbState.CALLING -> "Live AI Call active"
                                AiOrbState.MUTED -> "Microphone muted"
                                AiOrbState.ERROR -> "Check connection or API key"
                                AiOrbState.IDLE -> "Tap Orb to start voice or ask anything"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            }

            if (!hasAnyApiKey) {
                item {
                    V3SurfaceCard(
                        accentBorder = true,
                        onClick = onOpenModelManager,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("home_api_key_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Connect Gemini API Key (1 Step)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.accent
                                )
                                Text(
                                    text = "Enter only your Gemini API key — Jarvis connects automatically to the newest free model.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            V3StatusPill(
                                label = "Add Key",
                                color = palette.accent,
                                icon = Icons.Rounded.Tune,
                                onClick = onOpenModelManager
                            )
                        }
                    }
                }
            }

            // Primary Quick Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V3QuickActionTile(
                        title = "Voice Mode",
                        subtitle = "Natural speech",
                        icon = Icons.Rounded.Mic,
                        tint = palette.accent,
                        onClick = onOpenVoice,
                        modifier = Modifier.weight(1f).testTag("quick_voice_tile")
                    )
                    V3QuickActionTile(
                        title = "New Chat",
                        subtitle = "Text & vision",
                        icon = Icons.Rounded.ChatBubbleOutline,
                        tint = palette.accentCyan,
                        onClick = onNewChat,
                        modifier = Modifier.weight(1f).testTag("quick_chat_tile")
                    )
                    V3QuickActionTile(
                        title = "Device Hub",
                        subtitle = "${telemetry.batteryPercent}% • ${telemetry.networkType}",
                        icon = Icons.Rounded.PhoneAndroid,
                        tint = palette.accentSoft,
                        onClick = onOpenDeviceAssistant,
                        modifier = Modifier.weight(1f).testTag("quick_device_tile")
                    )
                }
            }

            // AI Tools Carousel
            item {
                V3SectionHeader(
                    title = "AI Tools",
                    subtitle = "Launch specialized workspaces"
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(JarvisToolId.entries.filter { it != JarvisToolId.GENERAL_ASSISTANT }, key = { it.id }) { tool ->
                        V3SurfaceCard(
                            modifier = Modifier.width(156.dp),
                            contentPadding = PaddingValues(13.dp),
                            onClick = { onOpenTool(tool) }
                        ) {
                            Icon(
                                imageVector = toolIconFor(tool),
                                contentDescription = tool.title,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = tool.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = tool.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Recent Conversations
            item {
                V3SectionHeader(
                    title = "Recent Conversations",
                    trailing = {
                        Row {
                            TextButton(
                                onClick = onOpenHistory,
                                modifier = Modifier.testTag("home_all_history_button")
                            ) {
                                Text("History", color = palette.textSecondary)
                            }
                            TextButton(onClick = onNewChat) {
                                Text("New", color = palette.accent)
                            }
                        }
                    }
                )
                Spacer(Modifier.height(6.dp))
                if (recentSessions.isEmpty()) {
                    V3SurfaceCard {
                        Text(
                            text = "No conversations yet. Start a voice or chat session anytime.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentSessions.take(4).forEach { session ->
                            key(session.id) {
                                V3SurfaceCard(
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    onClick = { onOpenSession(session) }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (session.isPinned) Icons.Rounded.PushPin else Icons.Rounded.GraphicEq,
                                                contentDescription = null,
                                                tint = if (session.isPinned) palette.accent else palette.textMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = session.title,
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                                    color = palette.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${session.modelId} • ${formatShortTime(session.updatedAt)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = palette.textMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Cosmic Workspace Shortcuts Carousel (Contacts, Files, Notifications, Voice Studio, Notes, Floating, About)
            item {
                V3SectionHeader(title = "Command Modules", subtitle = "Phone control, studio & files")
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        V3QuickActionTile(
                            title = "AI Call",
                            subtitle = "Live duplex voice",
                            icon = Icons.Rounded.Call,
                            tint = palette.accentCyan,
                            onClick = onOpenAiCall,
                            modifier = Modifier.width(128.dp).testTag("quick_call_tile")
                        )
                    }
                    item {
                        V3QuickActionTile(
                            title = "AI Orb",
                            subtitle = "3D Neural Core",
                            icon = Icons.Rounded.BlurCircular,
                            tint = palette.accent,
                            onClick = onOpenAiOrb,
                            modifier = Modifier.width(124.dp).testTag("quick_orb_tile")
                        )
                    }
                    item {
                        V3QuickActionTile(
                            title = "Web Search",
                            subtitle = "Live search & read",
                            icon = Icons.Rounded.Public,
                            tint = palette.accentSoft,
                            onClick = onOpenWebSearch,
                            modifier = Modifier.width(132.dp).testTag("quick_web_tile")
                        )
                    }
                    item {
                        V3QuickActionTile(
                            title = "Voice Studio",
                            subtitle = "Male / Female",
                            icon = Icons.Rounded.RecordVoiceOver,
                            tint = palette.accent,
                            onClick = onOpenVoiceStudio,
                            modifier = Modifier.width(136.dp).testTag("hub_voice_studio")
                        )
                    }
                    item {
                        V3QuickActionTile(
                            title = "Contacts",
                            subtitle = "Dial & SMS",
                            icon = Icons.Rounded.Contacts,
                            tint = palette.accentCyan,
                            onClick = onOpenContacts,
                            modifier = Modifier.width(126.dp).testTag("hub_contacts")
                        )
                    }
                    item {
                        V3QuickActionTile(
                            title = "Files & PDF",
                            subtitle = "Render & ask AI",
                            icon = Icons.Rounded.FolderOpen,
                            tint = palette.accentSoft,
                            onClick = onOpenFiles,
                            modifier = Modifier.width(128.dp).testTag("hub_files")
                        )
                    }
                    item {
                        V3QuickActionTile(
                            title = "Alerts",
                            subtitle = "Live feed",
                            icon = Icons.Rounded.NotificationsActive,
                            tint = palette.accent,
                            onClick = onOpenNotifications,
                            modifier = Modifier.width(120.dp).testTag("hub_notifications")
                        )
                    }
                    item {
                        V3QuickActionTile(
                            title = "Notes",
                            subtitle = "Checklists",
                            icon = Icons.Rounded.NoteAlt,
                            tint = palette.accentCyan,
                            onClick = onOpenNotes,
                            modifier = Modifier.width(116.dp).testTag("hub_notes")
                        )
                    }
                    item {
                        V3QuickActionTile(
                            title = "Floating AI",
                            subtitle = "Overlay orb",
                            icon = Icons.Rounded.Layers,
                            tint = palette.accentSoft,
                            onClick = onOpenFloatingAssistant,
                            modifier = Modifier.width(124.dp).testTag("hub_floating")
                        )
                    }
                    item {
                        V3QuickActionTile(
                            title = "About 5.0",
                            subtitle = "Capabilities",
                            icon = Icons.Rounded.Info,
                            tint = palette.textSecondary,
                            onClick = onOpenAbout,
                            modifier = Modifier.width(120.dp).testTag("hub_about")
                        )
                    }
                }
            }

            if (recentLaunchedApps.isNotEmpty()) {
                item {
                    V3SectionHeader(
                        title = "Recent Launched Apps",
                        trailing = {
                            TextButton(onClick = onOpenDeviceAssistant) {
                                Text("All Apps", color = palette.accent)
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recentLaunchedApps.take(8), key = { it.packageName }) { recent ->
                            V3SurfaceCard(
                                onClick = { onLaunchRecentApp(recent) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.width(142.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = recent.appName,
                                        tint = palette.accentCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = recent.appName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Device Actions
            if (recentActions.isNotEmpty()) {
                item {
                    V3SectionHeader(
                        title = "Recent Device Actions",
                        trailing = {
                            TextButton(onClick = onOpenDeviceAssistant) {
                                Text("Controls", color = palette.accent)
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentActions.take(3).forEach { log ->
                            key(log.id) {
                                V3SurfaceCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = log.commandText,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = log.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = log.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accent
                                    )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

fun toolIconFor(tool: JarvisToolId): ImageVector = when (tool) {
    JarvisToolId.GENERAL_ASSISTANT -> Icons.Rounded.AutoAwesome
    JarvisToolId.AI_WRITING -> Icons.Rounded.Description
    JarvisToolId.CODE_ASSISTANT -> Icons.Rounded.Code
    JarvisToolId.TRANSLATOR -> Icons.Rounded.Translate
    JarvisToolId.TEXT_SUMMARIZER -> Icons.Rounded.Summarize
    JarvisToolId.DOCUMENT_ANALYZER -> Icons.Rounded.Description
    JarvisToolId.IMAGE_UNDERSTANDING -> Icons.Rounded.ImageSearch
    JarvisToolId.STUDY_ASSISTANT -> Icons.Rounded.School
    JarvisToolId.QA_EXPERT -> Icons.Rounded.Quiz
    JarvisToolId.BRAINSTORMING -> Icons.Rounded.Lightbulb
    JarvisToolId.WEB_BROWSER -> Icons.Rounded.Public
    JarvisToolId.NOTES_MANAGER -> Icons.Rounded.NoteAlt
}

private fun formatShortTime(ts: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ts))
