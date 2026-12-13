package com.example.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.ai.AiStreamEvent
import com.example.ai.ChatTurn
import com.example.ai.GeminiAiRepository
import com.example.ai.SpeedMode
import com.example.coding.CodingStudioController
import com.example.coding.StudioLanguage
import com.example.data.local.ConversationDao
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.model.AssistantPersonality
import com.example.model.JarvisToolId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatRuntimeState(
    val activeSessionId: Long = System.currentTimeMillis(),
    val activeTool: JarvisToolId = JarvisToolId.GENERAL_ASSISTANT,
    val isConnecting: Boolean = false,
    val isStreaming: Boolean = false,
    val streamingText: String = "",
    val lastError: String? = null,
    val isAuthOrAppCheckError: Boolean = false,
    val activeModelLabel: String = "Gemini 2.5 Flash",
    val lastLatencyMs: Long = 0L,
    val visionAnswer: String = "",
    val isAnalyzingVision: Boolean = false,
    val browserSummary: String = "",
    val isAnalyzingBrowser: Boolean = false,
    val codingAiResponse: String = "",
    val isCodingBusy: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatSessionController(
    private val dao: ConversationDao,
    private val aiRepo: GeminiAiRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val modelManager: ModelManagerController,
    private val codingController: CodingStudioController,
    private val scope: CoroutineScope,
    private val currentPrefs: () -> JarvisUserPreferences,
    private val onSpeakReply: (String) -> Unit,
    private val onNotifyResult: (title: String, message: String, copyText: String?, isError: Boolean) -> Unit
) {
    private val _state = MutableStateFlow(ChatRuntimeState())
    val state: StateFlow<ChatRuntimeState> = _state.asStateFlow()

    val sessions: StateFlow<List<ConversationSessionEntity>> = dao.observeSessions()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeSessionIdFlow = MutableStateFlow(_state.value.activeSessionId)

    val activeMessages: StateFlow<List<ConversationMessageEntity>> = _activeSessionIdFlow
        .flatMapLatest { sid -> dao.observeMessagesForSession(sid) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMessages: StateFlow<List<ConversationMessageEntity>> = dao.observeAll()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var activeStreamJob: Job? = null
    private var activeAuxJob: Job? = null

    fun createNewSession(tool: JarvisToolId = JarvisToolId.GENERAL_ASSISTANT) {
        stopGeneration()
        val id = System.currentTimeMillis()
        _activeSessionIdFlow.value = id
        _state.value = _state.value.copy(
            activeSessionId = id,
            activeTool = tool,
            streamingText = "",
            lastError = null,
            isAuthOrAppCheckError = false
        )
        scope.launch(Dispatchers.IO) {
            dao.upsertSession(
                ConversationSessionEntity(
                    id = id,
                    title = if (tool == JarvisToolId.GENERAL_ASSISTANT) "New Chat" else tool.title,
                    toolId = tool.id,
                    modelId = currentPrefs().activeModelId
                )
            )
        }
    }

    fun selectSession(session: ConversationSessionEntity) {
        stopGeneration()
        _activeSessionIdFlow.value = session.id
        _state.value = _state.value.copy(
            activeSessionId = session.id,
            activeTool = JarvisToolId.fromId(session.toolId),
            streamingText = "",
            lastError = null
        )
    }

    fun renameSession(sessionId: Long, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isBlank()) return
        scope.launch(Dispatchers.IO) {
            dao.renameSession(sessionId, clean)
        }
    }

    fun togglePinSession(session: ConversationSessionEntity) {
        scope.launch(Dispatchers.IO) {
            dao.setSessionPinned(session.id, !session.isPinned)
        }
    }

    fun deleteSession(sessionId: Long) {
        scope.launch(Dispatchers.IO) {
            dao.deleteMessagesForSession(sessionId)
            dao.deleteSession(sessionId)
            if (_state.value.activeSessionId == sessionId) {
                val remaining = sessions.value.firstOrNull { it.id != sessionId }
                withContext(Dispatchers.Main) {
                    if (remaining != null) selectSession(remaining) else createNewSession()
                }
            }
        }
    }

    fun deleteMessage(messageId: Long) {
        scope.launch(Dispatchers.IO) {
            dao.deleteMessageById(messageId)
        }
    }

    fun editAndResendUserMessage(message: ConversationMessageEntity, editedContent: String) {
        val clean = editedContent.trim()
        if (clean.isBlank() || _state.value.isStreaming) return
        scope.launch {
            withContext(Dispatchers.IO) {
                dao.deleteMessagesAfter(message.sessionId, message.timestamp)
                dao.deleteMessageById(message.id)
            }
            sendMessage(clean)
        }
    }

    fun stopGeneration() {
        val job = activeStreamJob ?: return
        activeStreamJob = null
        job.cancel()
        val partial = _state.value.streamingText.trim()
        _state.value = _state.value.copy(
            isConnecting = false,
            isStreaming = false,
            streamingText = ""
        )
        if (partial.isNotBlank()) {
            val sid = _state.value.activeSessionId
            val tool = _state.value.activeTool
            scope.launch(Dispatchers.IO) {
                persistMessage(
                    sessionId = sid,
                    subject = tool.title,
                    role = "assistant",
                    content = "$partial\n\n[Generation stopped]",
                    modelName = _state.value.activeModelLabel
                )
            }
        }
    }

    fun sendMessage(
        prompt: String,
        imageBitmap: Bitmap? = null,
        attachmentLabel: String = "",
        attachmentTextContext: String = ""
    ) {
        val text = prompt.trim()
        if (text.isBlank() && imageBitmap == null && attachmentTextContext.isBlank()) return

        activeStreamJob?.cancel()
        activeStreamJob = scope.launch {
            val prefs = currentPrefs()
            val sid = _state.value.activeSessionId
            val tool = _state.value.activeTool
            val routing = modelManager.buildRoutingConfig(prefs)
            prefsRepo.incrementRequestCount()

            val fullPromptForAi = buildString {
                if (tool.promptTemplate.isNotBlank() && !text.startsWith(tool.promptTemplate)) {
                    append(tool.promptTemplate)
                }
                append(text.ifBlank { "Analyze the attached input thoroughly." })
                if (attachmentTextContext.isNotBlank()) {
                    append("\n\nAttached Document ($attachmentLabel):\n")
                    append(attachmentTextContext.take(6000))
                }
            }

            val displayText = buildString {
                append(text.ifBlank { if (imageBitmap != null) "Analyze attached image." else "Analyze attached document." })
                if (attachmentLabel.isNotBlank()) append("\n[Attachment: $attachmentLabel]")
            }

            if (prefs.saveChatHistory && !prefs.privacyStrictMode) {
                withContext(Dispatchers.IO) {
                    val existing = sessions.value.any { it.id == sid }
                    val autoTitle = displayText.lineSequence().firstOrNull().orEmpty().take(42).ifBlank { tool.title }
                    if (!existing) {
                        dao.upsertSession(
                            ConversationSessionEntity(
                                id = sid,
                                title = autoTitle,
                                toolId = tool.id,
                                modelId = routing.activeModel.displayName
                            )
                        )
                    } else {
                        dao.touchSession(sid, routing.activeModel.displayName)
                    }
                    persistMessage(
                        sessionId = sid,
                        subject = tool.title,
                        role = "user",
                        content = displayText,
                        providerName = "User",
                        modelName = "",
                        hasImage = imageBitmap != null,
                        attachmentLabel = attachmentLabel
                    )
                }
            }

            val history = withContext(Dispatchers.IO) {
                dao.getMessagesSnapshot(sid)
                    .filterNot { it.isError }
                    .dropLast(1)
                    .takeLast(12)
                    .map { ChatTurn(it.role, it.content) }
            }

            _state.value = _state.value.copy(
                isConnecting = true,
                isStreaming = true,
                streamingText = "",
                lastError = null,
                isAuthOrAppCheckError = false,
                activeModelLabel = routing.activeModel.displayName
            )

            val sysPrompt = aiRepo.buildSystemInstruction(
                personality = prefs.personality,
                language = prefs.language,
                subject = tool.title,
                speedMode = prefs.speedMode,
                masterPrompt = prefs.masterPrompt
            )

            val buffer = StringBuilder()
            var errorMsg: String? = null
            var authErr = false
            var usedModel = routing.activeModel.displayName
            var latency = 0L

            try {
                aiRepo.streamChat(
                    systemInstruction = sysPrompt,
                    history = history,
                    userPrompt = fullPromptForAi,
                    imageBitmap = imageBitmap,
                    temperature = prefs.aiTemperature,
                    maxTokens = prefs.speedMode.maxTokens,
                    routingConfig = routing
                ).collect { ev ->
                    when (ev) {
                        is AiStreamEvent.Delta -> {
                            buffer.append(ev.textChunk)
                            _state.value = _state.value.copy(
                                isConnecting = false,
                                streamingText = buffer.toString()
                            )
                        }
                        is AiStreamEvent.Completed -> {
                            latency = ev.latencyMs
                            usedModel = ev.modelUsed
                        }
                        is AiStreamEvent.Error -> {
                            errorMsg = ev.message
                            authErr = ev.isAuthOrAppCheckError
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }

            val finalText = errorMsg ?: buffer.toString().ifBlank { "No response received." }
            _state.value = _state.value.copy(
                isConnecting = false,
                isStreaming = false,
                streamingText = "",
                lastError = errorMsg,
                isAuthOrAppCheckError = authErr,
                activeModelLabel = usedModel,
                lastLatencyMs = if (latency > 0L) latency else _state.value.lastLatencyMs
            )

            if (prefs.saveChatHistory && !prefs.privacyStrictMode) {
                withContext(Dispatchers.IO) {
                    persistMessage(
                        sessionId = sid,
                        subject = tool.title,
                        role = "assistant",
                        content = finalText,
                        providerName = routing.activeModel.providerType.label,
                        modelName = usedModel,
                        isError = errorMsg != null
                    )
                }
            }

            if (errorMsg == null) {
                onSpeakReply(finalText.take(750))
            } else {
                onNotifyResult("AI Response Error", finalText, null, true)
            }
        }
    }

    fun regenerateLastResponse() {
        if (_state.value.isStreaming) return
        val sid = _state.value.activeSessionId
        scope.launch {
            val msgs = withContext(Dispatchers.IO) { dao.getMessagesSnapshot(sid) }
            val lastUser = msgs.lastOrNull { it.role == "user" } ?: return@launch
            val cleanPrompt = lastUser.content.replace(Regex("\n\\[Attachment: .*?\\]"), "").trim()
            withContext(Dispatchers.IO) {
                dao.deleteMessagesAfter(sid, lastUser.timestamp)
                dao.deleteMessageById(lastUser.id)
            }
            sendMessage(cleanPrompt)
        }
    }

    fun analyzeVisionInput(prompt: String, base64Jpeg: String) {
        activeAuxJob?.cancel()
        activeAuxJob = scope.launch {
            val bmp = withContext(Dispatchers.Default) {
                val bytes = Base64.decode(base64Jpeg, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
            if (bmp == null) {
                _state.value = _state.value.copy(visionAnswer = "Could not decode captured image.")
                return@launch
            }
            val prefs = currentPrefs()
            val routing = modelManager.buildRoutingConfig(prefs)
            _state.value = _state.value.copy(isAnalyzingVision = true, visionAnswer = "")
            val sys = aiRepo.buildSystemInstruction(
                personality = prefs.personality,
                language = prefs.language,
                subject = "Vision & OCR",
                speedMode = prefs.speedMode,
                masterPrompt = prefs.masterPrompt
            )
            val sb = StringBuilder()
            var err: String? = null
            aiRepo.streamChat(
                systemInstruction = sys,
                history = emptyList(),
                userPrompt = prompt.ifBlank { "Describe everything visible in detail and extract any text or errors." },
                imageBitmap = bmp,
                temperature = 0.4f,
                maxTokens = prefs.speedMode.maxTokens,
                routingConfig = routing
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        sb.append(ev.textChunk)
                        _state.value = _state.value.copy(visionAnswer = sb.toString())
                    }
                    is AiStreamEvent.Completed -> _state.value = _state.value.copy(
                        lastLatencyMs = ev.latencyMs,
                        activeModelLabel = ev.modelUsed
                    )
                    is AiStreamEvent.Error -> err = ev.message
                }
            }
            val out = err?.let { "Vision Error: $it" } ?: sb.toString()
            _state.value = _state.value.copy(isAnalyzingVision = false, visionAnswer = out)
            onNotifyResult(
                if (err != null) "Vision Error" else "Vision Scan Complete",
                out,
                if (err == null) out else null,
                err != null
            )
            if (err == null) onSpeakReply(out.take(500))
        }
    }

    fun summarizeBrowserPage(url: String, extractedText: String, instruction: String) {
        activeAuxJob?.cancel()
        activeAuxJob = scope.launch {
            val prefs = currentPrefs()
            val routing = modelManager.buildRoutingConfig(prefs)
            _state.value = _state.value.copy(isAnalyzingBrowser = true, browserSummary = "")
            val sys = aiRepo.buildSystemInstruction(
                personality = prefs.personality,
                language = prefs.language,
                subject = "Web Assistant",
                speedMode = prefs.speedMode,
                masterPrompt = prefs.masterPrompt
            )
            val sb = StringBuilder()
            var err: String? = null
            aiRepo.streamChat(
                systemInstruction = sys,
                history = emptyList(),
                userPrompt = "$instruction\n\nURL: $url\nPage Text:\n${extractedText.take(5000)}",
                temperature = 0.45f,
                maxTokens = 1600,
                routingConfig = routing
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        sb.append(ev.textChunk)
                        _state.value = _state.value.copy(browserSummary = sb.toString())
                    }
                    is AiStreamEvent.Completed -> _state.value = _state.value.copy(
                        lastLatencyMs = ev.latencyMs,
                        activeModelLabel = ev.modelUsed
                    )
                    is AiStreamEvent.Error -> err = ev.message
                }
            }
            val out = err?.let { "Web AI Error: $it" } ?: sb.toString()
            _state.value = _state.value.copy(isAnalyzingBrowser = false, browserSummary = out)
            onNotifyResult(
                if (err != null) "Web Summary Error" else "Web Summary Ready",
                out,
                if (err == null) out else null,
                err != null
            )
        }
    }

    fun runAiCodingTask(taskLabel: String, code: String, language: StudioLanguage, prompt: String) {
        activeAuxJob?.cancel()
        activeAuxJob = scope.launch {
            val prefs = currentPrefs()
            val routing = modelManager.buildRoutingConfig(prefs)
            _state.value = _state.value.copy(isCodingBusy = true, codingAiResponse = "")
            val sys = aiRepo.buildSystemInstruction(
                personality = AssistantPersonality.CODING_MENTOR,
                language = prefs.language,
                subject = "Code (${language.label})",
                speedMode = SpeedMode.FAST,
                masterPrompt = prefs.masterPrompt
            )
            val sb = StringBuilder()
            var err: String? = null
            aiRepo.streamChat(
                systemInstruction = sys,
                history = emptyList(),
                userPrompt = "Task: $taskLabel (${language.label})\nInstruction: $prompt\n\nCode:\n```${language.extension}\n${code.take(6000)}\n```",
                temperature = 0.3f,
                maxTokens = 3200,
                routingConfig = routing
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        sb.append(ev.textChunk)
                        _state.value = _state.value.copy(codingAiResponse = sb.toString())
                    }
                    is AiStreamEvent.Completed -> _state.value = _state.value.copy(
                        lastLatencyMs = ev.latencyMs,
                        activeModelLabel = ev.modelUsed
                    )
                    is AiStreamEvent.Error -> err = ev.message
                }
            }
            val out = err?.let { "Coding AI Error: $it" } ?: sb.toString()
            _state.value = _state.value.copy(isCodingBusy = false, codingAiResponse = out)
            if (taskLabel.equals("Auto-Fix & Apply", true) && err == null) {
                val extracted = extractPrimaryCodeBlock(out)
                val fid = codingController.selectedFileId.value
                if (fid > 0L && extracted.isNotBlank()) {
                    codingController.updateFileContent(fid, extracted, saveHistory = true)
                }
            }
            onNotifyResult(
                if (err != null) "Coding AI Error" else "Coding $taskLabel Done",
                out,
                if (err == null) extractPrimaryCodeBlock(out).ifBlank { out } else null,
                err != null
            )
        }
    }

    private fun extractPrimaryCodeBlock(markdown: String): String {
        val m = Regex("```[a-zA-Z0-9_+-]*\\n([\\s\\S]*?)```").find(markdown)
        return m?.groupValues?.getOrNull(1)?.trim() ?: markdown.trim()
    }

    private suspend fun persistMessage(
        sessionId: Long,
        subject: String,
        role: String,
        content: String,
        providerName: String = "JARVIS AI",
        modelName: String = "",
        hasImage: Boolean = false,
        attachmentLabel: String = "",
        isError: Boolean = false
    ) {
        dao.insert(
            ConversationMessageEntity(
                sessionId = sessionId,
                subject = subject,
                role = role,
                content = content,
                languageCode = currentPrefs().language.id,
                providerName = providerName,
                modelName = modelName,
                hasImageAttachment = hasImage,
                attachmentLabel = attachmentLabel,
                isError = isError
            )
        )
    }

    fun clearAllChats() {
        scope.launch(Dispatchers.IO) {
            dao.clearAllMessages()
            dao.clearAllSessions()
            withContext(Dispatchers.Main) { createNewSession() }
        }
    }
}
