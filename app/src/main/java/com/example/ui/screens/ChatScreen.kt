package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.provider.MediaStore
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.createBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ai.AiErrorCategory
import com.example.ai.ProactiveGreeting
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisUserPreferences
import com.example.model.AiOrbState
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.ChatRuntimeState
import com.example.voice.ChatInputMicState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    prefs: JarvisUserPreferences,
    chatState: ChatRuntimeState,
    messages: List<ConversationMessageEntity>,
    sessions: List<ConversationSessionEntity>,
    orbState: AiOrbState,
    audioLevel: Float,
    draftText: String,
    chatMicState: ChatInputMicState = ChatInputMicState(),
    isKeyRejectedInChat: Boolean = false,
    automationRunning: Boolean = false,
    needsAccessibilitySetupBanner: Boolean = false,
    onDraftChanged: (String) -> Unit,
    onSend: (prompt: String, image: Bitmap?, attachLabel: String, attachText: String) -> Unit,
    onStopGeneration: () -> Unit,
    onRetry: () -> Unit,
    onDismissError: () -> Unit = {},
    onRegenerate: () -> Unit,
    onEditAndResend: (ConversationMessageEntity, String) -> Unit,
    onDeleteMessage: (ConversationMessageEntity) -> Unit,
    onSpeak: (String) -> Unit,
    onShare: (String) -> Unit,
    onToggleChatMic: () -> Unit = {},
    onClearChatMicError: () -> Unit = {},
    onToggleAutoSpeech: (Boolean) -> Unit = {},
    onTogglePhoneticMode: (Boolean) -> Unit = {},
    onStopAutomation: () -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    onDismissAccessibilityBanner: () -> Unit = {},
    onStartVoice: () -> Unit = {},
    onNewChat: () -> Unit,
    onSelectSession: (ConversationSessionEntity) -> Unit,
    onRenameSession: (Long, String) -> Unit,
    onTogglePinSession: (ConversationSessionEntity) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onOpenKeySetup: () -> Unit,
    hasConfiguredApiKey: Boolean = true,
    proactiveGreeting: ProactiveGreeting? = null,
    rememberedCount: Int = 0,
    onRefreshGreeting: () -> Unit = {},
    onOpenAiCall: () -> Unit = {},
    onOpenFiles: () -> Unit = {}
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var attachedDocLabel by remember { mutableStateOf("") }
    var attachedDocContent by remember { mutableStateOf("") }

    var showSessionsSheet by remember { mutableStateOf(false) }
    var sessionSearch by remember { mutableStateOf("") }
    var editingSession by remember { mutableStateOf<ConversationSessionEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var pendingDeleteSession by remember { mutableStateOf<ConversationSessionEntity?>(null) }
    var editingMessage by remember { mutableStateOf<ConversationMessageEntity?>(null) }
    var editMsgText by remember { mutableStateOf("") }
    var previewHtmlCode by remember { mutableStateOf<String?>(null) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleChatMic()
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                @Suppress("DEPRECATION")
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
                        decoder.isMutableRequired = true
                    }
                } else {
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                attachedBitmap = bmp
            }
        }
    }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val mime = context.contentResolver.getType(uri).orEmpty()
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "document"
                val isPdf = mime.contains("pdf", true) || name.endsWith(".pdf", true)
                if (isPdf) {
                    var pageCount = 0
                    var rendered: Bitmap? = null
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        PdfRenderer(pfd).use { pdf ->
                            pageCount = pdf.pageCount
                            if (pageCount > 0) {
                                pdf.openPage(0).use { page ->
                                    val bmp = createBitmap(
                                        (page.width * 2).coerceIn(320, 1400),
                                        (page.height * 2).coerceIn(320, 1800)
                                    )
                                    bmp.eraseColor(android.graphics.Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    rendered = bmp
                                }
                            }
                        }
                    }
                    attachedBitmap = rendered
                    attachedDocLabel = "$name ($pageCount p.)"
                    attachedDocContent = "Attached PDF document \"$name\" with $pageCount pages. First page rendered for visual inspection."
                } else {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                        it.readText().take(12_000)
                    }.orEmpty()
                    attachedDocLabel = name
                    attachedDocContent = text.ifBlank { "Attached file: $name ($mime)" }
                }
            }
        }
    }

    val hasStreamingBubble = chatState.isStreaming || chatState.isConnecting
    LaunchedEffect(chatState.activeSessionId, messages.size, hasStreamingBubble) {
        val totalItems = messages.size + (if (hasStreamingBubble) 1 else 0)
        if (totalItems > 0) {
            runCatching { listState.animateScrollToItem(totalItems) }
        }
    }
    LaunchedEffect(hasStreamingBubble, chatState.streamingText.length) {
        if (hasStreamingBubble && chatState.streamingText.isNotEmpty()) {
            val totalItems = messages.size + 1
            runCatching { listState.scrollToItem(totalItems) }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .imePadding()
        ) {
            val activeSession = sessions.firstOrNull { it.id == chatState.activeSessionId }
            val activePageTitle = activeSession?.title?.ifBlank { chatState.activeTool.title }
                ?: chatState.activeTool.title

            // Modern Top Header Bar
            Surface(
                color = palette.surface.copy(alpha = 0.92f),
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { showSessionsSheet = true },
                                modifier = Modifier.testTag("chat_sessions_button")
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = "All chat pages", tint = palette.textPrimary)
                            }
                            JarvisAiOrb(
                                state = orbState,
                                audioLevel = audioLevel,
                                quality = prefs.animationQuality,
                                size = 38.dp,
                                onClick = onStartVoice
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        if (activeSession != null) {
                                            editingSession = activeSession
                                            renameText = activeSession.title
                                        }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = activePageTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (activeSession != null) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Rename page",
                                            tint = palette.textMuted,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    V3StatusPill(
                                        label = chatState.activeModelLabel,
                                        color = if (hasConfiguredApiKey && !isKeyRejectedInChat) palette.accent else palette.warning,
                                        icon = Icons.Rounded.Key,
                                        onClick = onOpenKeySetup
                                    )
                                    if (rememberedCount > 0) {
                                        Text(
                                            text = "• $rememberedCount memories",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accentCyan,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onOpenAiCall,
                                modifier = Modifier.size(48.dp).testTag("chat_call_button")
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = "Start AI Call", tint = palette.accentCyan)
                            }
                            FilledIconButton(
                                onClick = onNewChat,
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = palette.accent.copy(alpha = 0.16f),
                                    contentColor = palette.accent
                                ),
                                modifier = Modifier.size(48.dp).testTag("chat_new_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Create new chat page")
                            }
                        }
                    }

                    // Quick Horizontal Multi-Page Tab Strip
                    if (sessions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            sessions.take(12).forEach { s ->
                                val isActive = s.id == chatState.activeSessionId
                                FilterChip(
                                    selected = isActive,
                                    onClick = { onSelectSession(s) },
                                    label = {
                                        Text(
                                            text = if (s.isPinned) "📌 ${s.title}" else s.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 132.dp)
                                        )
                                    },
                                    trailingIcon = if (isActive && sessions.size > 1) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Delete page",
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clickable { pendingDeleteSession = s }
                                            )
                                        }
                                    } else null,
                                    modifier = Modifier.testTag("chat_page_chip_${s.id}")
                                )
                            }
                        }
                    }
                }
            }

            // Rejected key banner (keeps key stored and stays on Chat with 1-tap Replace Key)
            if (isKeyRejectedInChat) {
                V3SurfaceCard(
                    accentBorder = true,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("chat_rejected_key_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "API Key Rejected",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.danger
                            )
                            Text(
                                text = "Your stored Gemini API key was rejected by Google. Chat stays open so you can replace it anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onOpenKeySetup,
                            modifier = Modifier.testTag("chat_replace_key_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            )
                        ) {
                            Text("Replace Key")
                        }
                    }
                }
            }

            // Accessibility setup CTA banner when an automation command needed Accessibility
            if (needsAccessibilitySetupBanner) {
                V3SurfaceCard(
                    accentBorder = true,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("chat_accessibility_banner")
                ) {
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
                            Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = palette.warning)
                            Text(
                                text = "Enable Accessibility Service for full multi-step on-screen control.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(
                            onClick = onOpenAccessibilitySettings,
                            modifier = Modifier.testTag("chat_enable_accessibility_btn")
                        ) {
                            Text("Enable")
                        }
                        IconButton(onClick = onDismissAccessibilityBanner, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Messages feed
            val lastAssistantId = messages.lastOrNull { it.role == "assistant" }?.id
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty() && !chatState.isStreaming) {
                    item(key = "proactive_greeting_card") {
                        val greeting = proactiveGreeting
                        V3SurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp)
                                .testTag("chat_proactive_greeting_card"),
                            elevated = true,
                            accentBorder = true
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                JarvisAiOrb(
                                    state = orbState,
                                    audioLevel = audioLevel,
                                    quality = prefs.animationQuality,
                                    size = 128.dp,
                                    onClick = onRefreshGreeting
                                )
                                Text(
                                    text = greeting?.title ?: "Hey there",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = greeting?.question ?: "How's your day going? What should we talk about or build together?",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.textPrimary.copy(alpha = 0.92f)
                                )
                                Text(
                                    text = greeting?.subtitle ?: "Everything we discuss stays remembered across all your chat pages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                                val chips = greeting?.suggestions.orEmpty().ifEmpty {
                                    listOf("Help me plan my day", "Brainstorm an idea", "Write or debug code")
                                }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    chips.forEachIndexed { idx, promptText ->
                                        OutlinedButton(
                                            onClick = { onSend(promptText, null, "", "") },
                                            shape = RoundedCornerShape(20.dp),
                                            modifier = Modifier.testTag("greeting_chip_$idx")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(promptText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                itemsIndexed(
                    messages,
                    key = { idx, m -> if (m.id != 0L) "msg_${m.id}" else "tmp_${m.timestamp}_$idx" }
                ) { _, m ->
                    ChatMessageCard(
                        msg = m,
                        compactMode = prefs.compactChatMode,
                        isLastAssistant = m.id == lastAssistantId && !chatState.isStreaming,
                        onSpeak = onSpeak,
                        onShare = onShare,
                        onEditUser = {
                            editingMessage = it
                            editMsgText = it.content
                        },
                        onDelete = onDeleteMessage,
                        onRegenerate = onRegenerate,
                        onRetry = onRetry,
                        onPreviewHtml = { previewHtmlCode = it }
                    )
                }

                if (chatState.isStreaming || chatState.isConnecting) {
                    item(key = "streaming_bubble") {
                        if (chatState.streamingText.isBlank()) {
                            V3SurfaceCard(
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                modifier = Modifier.testTag("chat_typing_indicator")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = palette.accent
                                    )
                                    Text(
                                        text = if (chatState.isConnecting) "Connecting to Gemini..." else "Jarvis is typing...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary
                                    )
                                }
                            }
                        } else {
                            ChatMessageCard(
                                msg = ConversationMessageEntity(
                                    id = -1L,
                                    role = "assistant",
                                    content = chatState.streamingText,
                                    modelName = chatState.activeModelLabel
                                ),
                                compactMode = prefs.compactChatMode,
                                isLastAssistant = false,
                                onSpeak = {},
                                onShare = {},
                                onEditUser = {},
                                onDelete = {},
                                onRegenerate = {},
                                onRetry = {},
                                onPreviewHtml = {}
                            )
                        }
                    }
                }

                if (messages.isNotEmpty() || chatState.isStreaming || chatState.isConnecting) {
                    item(key = "chat_bottom_spacer") {
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }

            // Attachment preview chips
            if (attachedBitmap != null || attachedDocLabel.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    attachedBitmap?.let { bmp ->
                        Box {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Attached photo",
                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))
                            )
                            IconButton(
                                onClick = { attachedBitmap = null },
                                modifier = Modifier.align(Alignment.TopEnd).size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove image", tint = palette.danger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    if (attachedDocLabel.isNotBlank()) {
                        V3StatusPill(
                            label = "Doc: $attachedDocLabel",
                            color = palette.accentCyan,
                            icon = Icons.Rounded.Close,
                            onClick = {
                                attachedDocLabel = ""
                                attachedDocContent = ""
                            }
                        )
                    }
                }
            }

            // Inline Chat Mic Listening Bar or Error Bar (strictly inside Chat)
            if (chatMicState.isListening) {
                V3SurfaceCard(
                    accentBorder = true,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("chat_mic_listening_bar")
                ) {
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
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = palette.danger, modifier = Modifier.size(18.dp))
                            Text(
                                text = chatMicState.partialTranscript.ifBlank { "Listening in chat..." },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = onToggleChatMic) {
                            Text("Stop", color = palette.danger)
                        }
                    }
                }
            } else if (!chatMicState.errorMessage.isNullOrBlank()) {
                V3SurfaceCard(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("chat_mic_error_bar")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = chatMicState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.warning,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearChatMicError, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss mic error", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Explicit Error Banner with Working Retry Button
            if (chatState.lastError != null && !chatState.isStreaming) {
                V3SurfaceCard(
                    accentBorder = false,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("chat_error_banner")
                ) {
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
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = palette.danger, modifier = Modifier.size(18.dp))
                            Column {
                                Text(
                                    text = chatState.lastErrorCategory?.userTitle ?: "Request issue",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.danger
                                )
                                Text(
                                    text = chatState.lastError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (chatState.lastErrorCategory == AiErrorCategory.INVALID_KEY) {
                                OutlinedButton(onClick = onOpenKeySetup) { Text("Replace Key") }
                            } else {
                                OutlinedButton(
                                    onClick = onRetry,
                                    modifier = Modifier.testTag("chat_retry_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry")
                                }
                            }
                            IconButton(onClick = onDismissError, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Missing API key prompt banner
            if (!hasConfiguredApiKey) {
                V3SurfaceCard(
                    accentBorder = true,
                    onClick = onOpenKeySetup,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).testTag("chat_add_key_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Add your Google Gemini API key to connect.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.warning,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Add Key", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                    }
                }
            }

            // Stop Automation Bar
            if (automationRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Button(
                        onClick = onStopAutomation,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.danger,
                            contentColor = palette.onAccent
                        ),
                        modifier = Modifier.testTag("chat_stop_automation_btn")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop Automation")
                    }
                }
            }

            // Cancel / Queue status bar while waiting
            if (chatState.isStreaming || chatState.isConnecting || chatState.queuedMessagesCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (chatState.queuedMessagesCount > 0) {
                        V3StatusPill(
                            label = "${chatState.queuedMessagesCount} queued",
                            color = palette.accentCyan
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Button(
                        onClick = onStopGeneration,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.danger
                        ),
                        modifier = Modifier.testTag("chat_stop_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cancel Request")
                    }
                }
            }

            // Synced Voice Options Bar (Auto Speech & Phonetic BN — mirrored in Voice screen)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = prefs.autoVoiceSpeechEnabled,
                    onClick = { onToggleAutoSpeech(!prefs.autoVoiceSpeechEnabled) },
                    leadingIcon = {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = { Text("Auto Speech") },
                    modifier = Modifier.testTag("chat_auto_speech_toggle")
                )
                FilterChip(
                    selected = prefs.phoneticBanglaModeEnabled,
                    onClick = { onTogglePhoneticMode(!prefs.phoneticBanglaModeEnabled) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = { Text("Phonetic (BN)") },
                    modifier = Modifier.testTag("chat_phonetic_toggle")
                )
            }

            // Bottom Composer (always enabled & ready; queues seamlessly if a request is in flight)
            Surface(
                color = palette.surface,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.size(48.dp).testTag("chat_attach_image")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = "Attach Image", tint = palette.textSecondary)
                    }
                    IconButton(
                        onClick = { docPicker.launch(arrayOf("application/pdf", "text/*", "application/json", "*/*")) },
                        modifier = Modifier.size(48.dp).testTag("chat_attach_doc")
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = "Attach Document", tint = palette.textSecondary)
                    }

                    OutlinedTextField(
                        value = draftText,
                        onValueChange = onDraftChanged,
                        modifier = Modifier.weight(1f).testTag("chat_input_field"),
                        placeholder = {
                            Text(
                                if (chatState.isStreaming) "Type next message (auto-queued)..." else stringResource(R.string.command_hint),
                                maxLines = 1
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp)
                    )

                    if (draftText.isBlank() && attachedBitmap == null && attachedDocContent.isBlank()) {
                        FilledIconButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    onToggleChatMic()
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("chat_mic_button"),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (chatMicState.isListening) palette.danger else palette.surfaceElevated,
                                contentColor = if (chatMicState.isListening) palette.onAccent else palette.accent
                            )
                        ) {
                            Icon(
                                imageVector = if (chatMicState.isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = if (chatMicState.isListening) "Stop Chat Mic" else "Chat Voice Input"
                            )
                        }
                    } else {
                        FilledIconButton(
                            onClick = {
                                val text = draftText.trim()
                                val bmp = attachedBitmap
                                val docLabel = attachedDocLabel
                                val docText = attachedDocContent
                                onDraftChanged("")
                                attachedBitmap = null
                                attachedDocLabel = ""
                                attachedDocContent = ""
                                onSend(text, bmp, docLabel, docText)
                            },
                            modifier = Modifier.size(48.dp).testTag("chat_send_button"),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            )
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = "Send")
                        }
                    }
                }
            }
        }
    }

    // Conversations drawer bottom sheet
    if (showSessionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSessionsSheet = false },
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
                    Text("Conversations", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    Button(
                        onClick = {
                            onNewChat()
                            showSessionsSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
                OutlinedTextField(
                    value = sessionSearch,
                    onValueChange = { sessionSearch = it },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search conversations...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                val filtered = sessions.filter {
                    sessionSearch.isBlank() || it.title.contains(sessionSearch, ignoreCase = true)
                }
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered.size, key = { idx -> filtered[idx].id }) { i ->
                        val s = filtered[i]
                        V3SurfaceCard(
                            accentBorder = s.id == chatState.activeSessionId,
                            contentPadding = PaddingValues(12.dp),
                            onClick = {
                                onSelectSession(s)
                                showSessionsSheet = false
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.title,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatSessionDateTime(s.updatedAt)} • ${s.modelId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textMuted
                                    )
                                }
                                Row {
                                    IconButton(onClick = { onTogglePinSession(s) }) {
                                        Icon(
                                            Icons.Rounded.PushPin,
                                            contentDescription = "Pin",
                                            tint = if (s.isPinned) palette.accent else palette.textMuted
                                        )
                                    }
                                    IconButton(onClick = {
                                        editingSession = s
                                        renameText = s.title
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = palette.textMuted)
                                    }
                                    IconButton(onClick = { pendingDeleteSession = s }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = palette.danger)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Confirm Delete Session Dialog
    pendingDeleteSession?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSession = null },
            containerColor = palette.surface,
            title = { Text("Delete Conversation?", color = palette.textPrimary) },
            text = {
                Text(
                    text = "Delete \"${target.title}\"? This removes all saved messages in this thread.",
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
                    modifier = Modifier.testTag("chat_session_delete_confirm_btn")
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSession = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

    // Rename Session Dialog
    editingSession?.let { target ->
        AlertDialog(
            onDismissRequest = { editingSession = null },
            title = { Text("Rename Conversation") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameSession(target.id, renameText)
                    editingSession = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingSession = null }) { Text("Cancel") }
            }
        )
    }

    // Edit Message Dialog
    editingMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text("Edit & Resend") },
            text = {
                OutlinedTextField(
                    value = editMsgText,
                    onValueChange = { editMsgText = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 5
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onEditAndResend(target, editMsgText)
                    editingMessage = null
                }) { Text("Resend") }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text("Cancel") }
            }
        )
    }

    // Inline Live HTML Preview Sheet
    previewHtmlCode?.let { html ->
        ModalBottomSheet(
            onDismissRequest = { previewHtmlCode = null },
            containerColor = palette.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Live HTML Preview", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    IconButton(onClick = { previewHtmlCode = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = palette.textPrimary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                        }
                    },
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                )
            }
        }
    }
}
