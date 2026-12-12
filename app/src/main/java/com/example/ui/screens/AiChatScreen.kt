package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.ai.SpeedMode
import com.example.avatar.CartoonAvatar2D
import com.example.avatar.CartoonAvatarBadge
import com.example.data.local.ConversationMessageEntity
import com.example.model.AssistantLanguage
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarState
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.VoiceReactorButton
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalJarvisTheme
import com.example.voice.FemaleVoiceUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ChatSegment(
    val text: String,
    val isCode: Boolean = false,
    val codeLanguage: String = ""
)

@Composable
fun AiChatScreen(
    messages: List<ConversationMessageEntity>,
    activeSessionId: Long,
    activeSubject: String,
    streamingText: String,
    isStreaming: Boolean,
    lastChatError: String? = null,
    isAppCheckOrAuthError: Boolean = false,
    speedMode: SpeedMode,
    voiceResponsesEnabled: Boolean,
    language: AssistantLanguage,
    avatarState: AvatarState,
    avatarConfig: AvatarAppearanceConfig,
    voiceState: FemaleVoiceUiState,
    isImeVisible: Boolean = false,
    onBackHome: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenApiKeysSettings: () -> Unit = {},
    onStartVoiceCall: () -> Unit,
    onCycleSpeedMode: () -> Unit,
    onToggleVoiceResponses: () -> Unit,
    onSelectLanguage: (AssistantLanguage) -> Unit,
    onSendMessage: (String, Bitmap?) -> Unit,
    onSpeakMessage: (String) -> Unit,
    onRegenerateLast: () -> Unit,
    onToggleVoiceMic: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalJarvisTheme.current
    val isDark = LocalIsDarkTheme.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var htmlPreviewCode by remember { mutableStateOf<String?>(null) }

    val sessionMessages = remember(messages, activeSessionId) {
        val filtered = messages.filter { it.sessionId == activeSessionId }
        filtered.ifEmpty {
            messages.filter { it.sessionId == 0L }.takeLast(30)
        }
    }

    LaunchedEffect(sessionMessages.size, streamingText.length) {
        if (sessionMessages.isNotEmpty() || isStreaming) {
            val targetIdx = (sessionMessages.size + if (isStreaming) 1 else 0).coerceAtLeast(1) - 1
            listState.animateScrollToItem(targetIdx)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    attachedBitmap = BitmapFactory.decodeStream(stream)
                }
            }.onFailure {
                Toast.makeText(context, "Could not load selected image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            attachedBitmap = bmp
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPreviewLauncher.launch(null)
        } else {
            Toast.makeText(context, "Camera permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    val starters = remember(activeSubject) {
        when (activeSubject.lowercase()) {
            "bengali" -> listOf(
                "বাংলায় একটি সুন্দর কবিতা লিখে দাও",
                "Explain Newton's laws in simple Bengali",
                "Write a polite formal email in Bengali"
            )
            "mathematics" -> listOf(
                "Solve x² - 5x + 6 = 0 step by step",
                "Explain derivatives with a real-life example",
                "Create a 3-question algebra quiz"
            )
            "physics" -> listOf(
                "Explain quantum entanglement simply",
                "Derive kinetic energy formula KE = ½mv²",
                "Why does the sky appear blue?"
            )
            else -> listOf(
                "Create a glowing neon HTML calculator",
                "বাংলায় বলো আজকে তুমি কী কী করতে পারো",
                "Explain Jetpack Compose StateFlow simply"
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(bottom = if (isImeVisible) 4.dp else 72.dp)
    ) {
        // Modern Chat Header
        Surface(
            color = if (isDark) theme.glassTint.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.94f),
            tonalElevation = 4.dp,
            border = BorderStroke(0.8.dp, theme.primaryNeon.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackHome,
                    modifier = Modifier.size(42.dp).testTag("chat_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = theme.primaryNeon)
                }

                CartoonAvatarBadge(
                    avatarState = avatarState,
                    appearance = avatarConfig,
                    size = 34.dp
                )

                Spacer(modifier = Modifier.width(6.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jarvis AI",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$activeSubject • Gemini",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.primaryNeon,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = theme.primaryNeon.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, theme.primaryNeon.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .clickable { onCycleSpeedMode() }
                        .testTag("chat_speed_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Speed mode",
                            tint = theme.primaryNeon,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = speedMode.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.primaryNeon,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.size(40.dp).testTag("chat_history_btn")
                ) {
                    Icon(Icons.Default.History, contentDescription = "Saved Chats", tint = theme.secondaryNeon, modifier = Modifier.size(20.dp))
                }

                IconButton(
                    onClick = onStartVoiceCall,
                    modifier = Modifier.size(40.dp).testTag("chat_voice_call_btn")
                ) {
                    Icon(Icons.Default.Call, contentDescription = "Voice Call", tint = theme.primaryNeon, modifier = Modifier.size(20.dp))
                }

                IconButton(
                    onClick = onToggleVoiceResponses,
                    modifier = Modifier.size(40.dp).testTag("chat_tts_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (voiceResponsesEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Toggle Spoken Replies",
                        tint = if (voiceResponsesEnabled) theme.primaryNeon else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Quick Language Ribbon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssistantLanguage.entries.forEach { lang ->
                val selected = language == lang
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) theme.primaryNeon.copy(alpha = 0.18f) else Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (selected) theme.primaryNeon else theme.primaryNeon.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.clickable { onSelectLanguage(lang) }
                ) {
                    Text(
                        text = lang.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) theme.primaryNeon else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Conversation Stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (sessionMessages.isEmpty() && !isStreaming) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    NeonGlassCard(borderColor = theme.primaryNeon, cornerRadius = 24.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(theme.bgTop.copy(alpha = 0.7f))
                            ) {
                                CartoonAvatar2D(
                                    avatarState = avatarState,
                                    lipSyncLevel = 0f,
                                    appearance = avatarConfig,
                                    showControls = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ask Gemini ($activeSubject)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Type, speak in Bengali/Hindi/English, or attach a photo for instant analysis.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        starters.forEach { chipPrompt ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = theme.primaryNeon.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, theme.primaryNeon.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable { onSendMessage(chipPrompt, null) }
                            ) {
                                Text(
                                    text = chipPrompt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = theme.primaryNeon,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            itemsIndexed(sessionMessages, key = { idx, item -> "${item.id}_$idx" }) { index, msg ->
                val isUser = msg.role == "user"
                val isLastAssistant = !isUser && index == sessionMessages.lastIndex
                ChatBubbleItem(
                    message = msg,
                    isUser = isUser,
                    canRegenerate = isLastAssistant && !isStreaming,
                    onCopy = { text ->
                        copyTextToClipboard(context, text)
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    },
                    onSpeak = { text -> onSpeakMessage(text) },
                    onRegenerate = onRegenerateLast,
                    onRunHtmlPreview = { htmlCode -> htmlPreviewCode = htmlCode }
                )
            }

            if (isStreaming) {
                item {
                    Surface(
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp),
                        color = if (isDark) Color(0xFF0A1610) else Color(0xFFF0FDF4),
                        border = BorderStroke(1.dp, HudEmerald.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = HudEmerald
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Gemini is thinking & streaming...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HudEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (streamingText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = streamingText,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(6.dp)) }
        }

        if (!lastChatError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = HudAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, HudAmber.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clickable { onOpenApiKeysSettings() }
                    .testTag("chat_error_key_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAppCheckOrAuthError) {
                            "App Check / Key issue? Tap to Add or Switch Gemini API Key."
                        } else {
                            lastChatError
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = HudAmber,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "API KEYS",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.primaryNeon,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Attached Image Preview Chip
        attachedBitmap?.let { bmp ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Attached image preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Image attached for Gemini Vision",
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.primaryNeon,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { attachedBitmap = null }) {
                    Icon(Icons.Default.Close, contentDescription = "Remove image", tint = theme.primaryNeon)
                }
            }
        }

        // Modern Composer Bar
        Surface(
            color = if (isDark) theme.glassTint.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.95f),
            border = BorderStroke(0.8.dp, theme.primaryNeon.copy(alpha = 0.28f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("chat_pick_image_btn")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Pick image", tint = theme.secondaryNeon)
                }

                IconButton(
                    onClick = {
                        val hasCam = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCam) cameraPreviewLauncher.launch(null)
                        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier.testTag("chat_camera_btn")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Take photo", tint = theme.secondaryNeon)
                }

                VoiceReactorButton(
                    isListening = voiceState.isListening,
                    rmsLevel = voiceState.rmsLevel,
                    onClick = onToggleVoiceMic
                )

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask Jarvis...", maxLines = 1) },
                    singleLine = false,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (!isStreaming && (inputText.isNotBlank() || attachedBitmap != null)) {
                                val textToSend = inputText
                                val bmpToSend = attachedBitmap
                                inputText = ""
                                attachedBitmap = null
                                onSendMessage(textToSend, bmpToSend)
                            }
                        }
                    ),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(theme.primaryNeon, theme.secondaryNeon)
                            )
                        )
                        .clickable(enabled = !isStreaming) {
                            if (inputText.isNotBlank() || attachedBitmap != null) {
                                val textToSend = inputText
                                val bmpToSend = attachedBitmap
                                inputText = ""
                                attachedBitmap = null
                                onSendMessage(textToSend, bmpToSend)
                            }
                        }
                        .testTag("chat_send_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    htmlPreviewCode?.let { rawHtml ->
        HtmlLivePreviewDialog(
            htmlCode = rawHtml,
            onDismiss = { htmlPreviewCode = null }
        )
    }
}

@Composable
private fun ChatBubbleItem(
    message: ConversationMessageEntity,
    isUser: Boolean,
    canRegenerate: Boolean,
    onCopy: (String) -> Unit,
    onSpeak: (String) -> Unit,
    onRegenerate: () -> Unit,
    onRunHtmlPreview: (String) -> Unit
) {
    val theme = LocalJarvisTheme.current
    val isDark = LocalIsDarkTheme.current
    val timeLabel = remember(message.timestamp) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestamp))
    }
    val segments = remember(message.content) { parseChatSegments(message.content) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = if (isUser) {
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
            } else {
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp)
            },
            color = when {
                isUser && isDark -> Color(0xFF0A2A1A)
                isUser && !isDark -> Color(0xFFD1FAE5)
                !isUser && isDark -> theme.glassTint.copy(alpha = 0.85f)
                else -> Color.White
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (isUser) theme.primaryNeon.copy(alpha = 0.55f) else theme.secondaryNeon.copy(alpha = 0.35f)
            ),
            modifier = Modifier.widthIn(max = 330.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUser) "You" else "Jarvis • ${message.modelName.ifBlank { "Gemini" }}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isUser) theme.primaryNeon else theme.secondaryNeon
                    )
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                segments.forEach { seg ->
                    if (!seg.isCode) {
                        Text(
                            text = seg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    } else {
                        val isWebCode = seg.codeLanguage.lowercase() in setOf("html", "htm", "svg") ||
                            seg.text.contains("<html", ignoreCase = true) ||
                            seg.text.contains("<!doctype", ignoreCase = true)

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF070C10),
                            border = BorderStroke(1.dp, theme.secondaryNeon.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = seg.codeLanguage.ifBlank { "CODE" }.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = theme.secondaryNeon,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (isWebCode) {
                                            TextButton(onClick = { onRunHtmlPreview(seg.text) }) {
                                                Icon(
                                                    Icons.Default.PlayArrow,
                                                    contentDescription = "Run HTML",
                                                    tint = theme.primaryNeon,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text("Run", color = theme.primaryNeon)
                                            }
                                        }
                                        TextButton(onClick = { onCopy(seg.text) }) {
                                            Icon(
                                                Icons.Default.ContentCopy,
                                                contentDescription = "Copy Code",
                                                tint = theme.secondaryNeon,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Copy", color = theme.secondaryNeon)
                                        }
                                    }
                                }
                                Text(
                                    text = seg.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFFE2E8F0)
                                )
                            }
                        }
                    }
                }

                if (!isUser) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onCopy(message.content) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "Copy response",
                                tint = theme.secondaryNeon,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onSpeak(message.content) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Speak response",
                                tint = theme.primaryNeon,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (canRegenerate) {
                            IconButton(
                                onClick = onRegenerate,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Regenerate response",
                                    tint = theme.tertiaryNeon,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HtmlLivePreviewDialog(
    htmlCode: String,
    onDismiss: () -> Unit
) {
    val theme = LocalJarvisTheme.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            shape = RoundedCornerShape(22.dp),
            color = theme.bgTop,
            border = BorderStroke(1.dp, theme.primaryNeon)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live HTML / JS Preview",
                        style = MaterialTheme.typography.titleMedium,
                        color = theme.primaryNeon,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close preview", tint = theme.primaryNeon)
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            loadDataWithBaseURL(null, htmlCode, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}

private fun parseChatSegments(markdown: String): List<ChatSegment> {
    val segments = mutableListOf<ChatSegment>()
    val regex = Regex("```([a-zA-Z0-9_+-]*)\\n([\\s\\S]*?)```")
    var cursor = 0
    for (match in regex.findAll(markdown)) {
        if (match.range.first > cursor) {
            val plain = markdown.substring(cursor, match.range.first).trim()
            if (plain.isNotEmpty()) segments += ChatSegment(plain, isCode = false)
        }
        val lang = match.groupValues[1].trim()
        val code = match.groupValues[2].trimEnd()
        segments += ChatSegment(code, isCode = true, codeLanguage = lang)
        cursor = match.range.last + 1
    }
    if (cursor < markdown.length) {
        val tail = markdown.substring(cursor).trim()
        if (tail.isNotEmpty()) segments += ChatSegment(tail, isCode = false)
    }
    return if (segments.isEmpty()) listOf(ChatSegment(markdown, isCode = false)) else segments
}

private fun copyTextToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Jarvis", text))
}
