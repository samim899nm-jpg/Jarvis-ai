package com.example.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.ai.AiErrorCategory
import com.example.ai.AiStreamEvent
import com.example.ai.AutomationStepSpec
import com.example.ai.ChatTurn
import com.example.ai.DEFAULT_GEMINI_TIMEOUT_MS
import com.example.ai.GeminiAiRepository
import com.example.ai.JarvisAiDirectiveParser
import com.example.ai.PhoneticBanglaTransliterator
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

data class PendingChatRequest(
    val sessionId: Long,
    val tool: JarvisToolId,
    val prompt: String,
    val imageBitmap: Bitmap? = null,
    val attachmentLabel: String = "",
    val attachmentTextContext: String = ""
)

data class ChatRuntimeState(
    val activeSessionId: Long = System.currentTimeMillis(),
    val activeTool: JarvisToolId = JarvisToolId.GENERAL_ASSISTANT,
    val isConnecting: Boolean = false,
    val isStreaming: Boolean = false,
    val streamingText: String = "",
    val queuedMessagesCount: Int = 0,
    val lastError: String? = null,
    val lastErrorCategory: AiErrorCategory? = null,
    val canRetryLastFailed: Boolean = false,
    val activeModelLabel: String = "Gemini Auto",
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
    private val isAppInForeground: () -> Boolean,
    private val onActiveSessionChanged: (Long) -> Unit,
    private val onSpeakReply: (String) -> Unit,
    private val onBackgroundReply: (sessionId: Long, title: String, replyText: String, isError: Boolean) -> Unit,
    initialSessionId: Long? = null,
    private val onExecuteAiDirectives: (List<AutomationStepSpec>) -> Unit = {}
) {
    private val startSessionId = initialSessionId?.takeIf { it > 0L } ?: System.currentTimeMillis()
    private val _state = MutableStateFlow(ChatRuntimeState(activeSessionId = startSessionId))
    val state: StateFlow<ChatRuntimeState> = _state.asStateFlow()

    val sessions: StateFlow<List<ConversationSessionEntity>> = dao.observeSessions()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeSessionIdFlow = MutableStateFlow(startSessionId)

    val activeMessages: StateFlow<List<ConversationMessageEntity>> = _activeSessionIdFlow
        .flatMapLatest { sid -> dao.observeMessagesForSession(sid) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMessages: StateFlow<List<ConversationMessageEntity>> = dao.observeAll()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val requestQueue = ArrayDeque<PendingChatRequest>()
    private var lastFailedRequest: PendingChatRequest? = null
    private var activeStreamJob: Job? = null
    private var activeAuxJob: Job? = null

    init {
        onActiveSessionChanged(startSessionId)
        scope.launch {
            modelManager.state.collect { mod ->
                val label = when {
                    !mod.hasKey -> "Add Gemini Key"
                    mod.activeModelDisplayName.isNotBlank() -> mod.activeModelDisplayName
                    else -> "Gemini Auto"
                }
                if (_state.value.activeModelLabel != label && !_state.value.isStreaming) {
                    _state.value = _state.value.copy(activeModelLabel = label)
                }
            }
        }
    }

    fun createNewSession(tool: JarvisToolId = JarvisToolId.GENERAL_ASSISTANT) {
        stopGeneration()
        requestQueue.clear()
        lastFailedRequest = null
        val id = System.currentTimeMillis()
        _activeSessionIdFlow.value = id
        onActiveSessionChanged(id)
        val modelLabel = modelManager.state.value.activeModelDisplayName.ifBlank { "Gemini Auto" }
        _state.value = _state.value.copy(
            activeSessionId = id,
            activeTool = tool,
            streamingText = "",
            queuedMessagesCount = 0,
            lastError = null,
            lastErrorCategory = null,
            canRetryLastFailed = false,
            activeModelLabel = modelLabel
        )
        scope.launch(Dispatchers.IO) {
            dao.upsertSession(
                ConversationSessionEntity(
                    id = id,
                    title = if (tool == JarvisToolId.GENERAL_ASSISTANT) "New Chat" else tool.title,
                    toolId = tool.id,
                    modelId = modelLabel
                )
            )
        }
    }

    fun selectSession(session: ConversationSessionEntity) {
        stopGeneration()
        requestQueue.clear()
        lastFailedRequest = null
        _activeSessionIdFlow.value = session.id
        onActiveSessionChanged(session.id)
        _state.value = _state.value.copy(
            activeSessionId = session.id,
            activeTool = JarvisToolId.fromId(session.toolId),
            streamingText = "",
            queuedMessagesCount = 0,
            lastError = null,
            lastErrorCategory = null,
            canRetryLastFailed = false
        )
    }

    fun openSessionById(sessionId: Long) {
        if (sessionId <= 0L) return
        val existing = sessions.value.firstOrNull { it.id == sessionId }
        if (existing != null) {
            selectSession(existing)
            return
        }
        stopGeneration()
        requestQueue.clear()
        _activeSessionIdFlow.value = sessionId
        onActiveSessionChanged(sessionId)
        _state.value = _state.value.copy(
            activeSessionId = sessionId,
            streamingText = "",
            queuedMessagesCount = 0,
            lastError = null,
            lastErrorCategory = null,
            canRetryLastFailed = false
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
        if (clean.isBlank()) return
        scope.launch {
            withContext(Dispatchers.IO) {
                dao.deleteMessagesAfter(message.sessionId, message.timestamp)
                dao.deleteMessageById(message.id)
            }
            sendMessage(clean)
        }
    }

    fun stopGeneration() {
        val job = activeStreamJob
        activeStreamJob = null
        job?.cancel()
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
        // Drain next queued prompt if user already queued another message
        val next = requestQueue.removeFirstOrNull()
        _state.value = _state.value.copy(queuedMessagesCount = requestQueue.size)
        if (next != null) {
            launchChatRequest(next, persistUserTurn = false)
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

        val req = PendingChatRequest(
            sessionId = _state.value.activeSessionId,
            tool = _state.value.activeTool,
            prompt = text,
            imageBitmap = imageBitmap,
            attachmentLabel = attachmentLabel,
            attachmentTextContext = attachmentTextContext
        )

        if (_state.value.isStreaming && activeStreamJob?.isActive == true) {
            // Queue cleanly so the input field and Send button never get stuck or drop user messages
            requestQueue.addLast(req)
            _state.value = _state.value.copy(queuedMessagesCount = requestQueue.size)
            scope.launch(Dispatchers.IO) {
                persistUserMessageIfAllowed(req)
            }
            return
        }

        launchChatRequest(req, persistUserTurn = true)
    }

    fun retryLastFailedMessage() {
        val failed = lastFailedRequest
        if (failed != null) {
            scope.launch {
                val sid = failed.sessionId
                val msgs = withContext(Dispatchers.IO) { dao.getMessagesSnapshot(sid) }
                val trailingError = msgs.lastOrNull()
                if (trailingError != null && trailingError.isError) {
                    withContext(Dispatchers.IO) { dao.deleteMessageById(trailingError.id) }
                }
                launchChatRequest(failed, persistUserTurn = false)
            }
            return
        }
        regenerateLastResponse()
    }

    fun dismissErrorBanner() {
        _state.value = _state.value.copy(
            lastError = null,
            lastErrorCategory = null,
            canRetryLastFailed = false
        )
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

    private fun launchChatRequest(req: PendingChatRequest, persistUserTurn: Boolean) {
        activeStreamJob?.cancel()
        activeStreamJob = scope.launch {
            val prefs = currentPrefs()
            val sid = req.sessionId
            val tool = req.tool
            val apiKey = modelManager.getActiveGeminiKey().orEmpty()
            val modelDisplayLabel = modelManager.state.value.activeModelDisplayName.ifBlank { "Gemini Auto" }
            prefsRepo.incrementRequestCount()

            val convertedPair = PhoneticBanglaTransliterator.formatUserPromptWithPhoneticHint(
                rawUserInput = req.prompt,
                phoneticBanglaEnabled = prefs.phoneticBanglaModeEnabled
            )
            val effectiveUserPrompt = convertedPair.first

            val fullPromptForAi = buildString {
                if (tool.promptTemplate.isNotBlank() && !effectiveUserPrompt.startsWith(tool.promptTemplate)) {
                    append(tool.promptTemplate)
                }
                append(effectiveUserPrompt.ifBlank { "Analyze the attached input thoroughly." })
                if (convertedPair.second != null) {
                    append("\n[Original phonetic input: ${convertedPair.second}]")
                }
                if (req.attachmentTextContext.isNotBlank()) {
                    append("\n\nAttached Document (${req.attachmentLabel}):\n")
                    append(req.attachmentTextContext.take(6000))
                }
            }

            if (persistUserTurn) {
                val persistedReq = if (convertedPair.first != req.prompt && prefs.phoneticBanglaModeEnabled) {
                    req.copy(prompt = "${convertedPair.first}\n(${req.prompt})")
                } else req
                withContext(Dispatchers.IO) {
                    persistUserMessageIfAllowed(persistedReq, modelDisplayLabel)
                }
            }

            val history = withContext(Dispatchers.IO) {
                dao.getMessagesSnapshot(sid)
                    .filterNot { it.isError }
                    .dropLast(1)
                    .takeLast(14)
                    .map { ChatTurn(it.role, it.content) }
            }

            _state.value = _state.value.copy(
                isConnecting = true,
                isStreaming = true,
                streamingText = "",
                lastError = null,
                lastErrorCategory = null,
                canRetryLastFailed = false,
                activeModelLabel = modelDisplayLabel
            )

            val sysPrompt = aiRepo.buildSystemInstruction(
                personality = prefs.personality,
                language = prefs.language,
                subject = tool.title,
                speedMode = prefs.speedMode,
                masterPrompt = prefs.masterPrompt,
                phoneticBanglaEnabled = prefs.phoneticBanglaModeEnabled,
                autoVoiceSpeechEnabled = prefs.autoVoiceSpeechEnabled
            )

            val buffer = StringBuilder()
            var errorMsg: String? = null
            var errorCategory: AiErrorCategory? = null
            var usedModel = modelDisplayLabel
            var latency = 0L

            try {
                aiRepo.streamChat(
                    apiKey = apiKey,
                    systemInstruction = sysPrompt,
                    history = history,
                    userPrompt = fullPromptForAi,
                    imageBitmap = req.imageBitmap,
                    temperature = prefs.aiTemperature,
                    maxTokens = prefs.speedMode.maxTokens,
                    timeoutMs = prefs.requestTimeoutSeconds.coerceIn(15, 120) * 1000
                ).collect { ev ->
                    when (ev) {
                        is AiStreamEvent.Delta -> {
                            buffer.append(ev.textChunk)
                            _state.value = _state.value.copy(
                                isConnecting = false,
                                streamingText = JarvisAiDirectiveParser.stripTagsForDisplay(buffer.toString())
                            )
                        }
                        is AiStreamEvent.Completed -> {
                            latency = ev.latencyMs
                            usedModel = ev.modelUsed
                            modelManager.recordActiveModelUsed(ev.modelUsed)
                        }
                        is AiStreamEvent.Error -> {
                            errorMsg = ev.message
                            errorCategory = ev.category
                        }
                    }
                }
            } catch (ce: CancellationException) {
                _state.value = _state.value.copy(
                    isConnecting = false,
                    isStreaming = false,
                    streamingText = ""
                )
                throw ce
            } catch (t: Throwable) {
                errorMsg = "Unexpected error occurred. Tap Retry to try again."
                errorCategory = AiErrorCategory.NETWORK_OR_SERVER
            } finally {
                _state.value = _state.value.copy(
                    isConnecting = false,
                    isStreaming = false,
                    streamingText = ""
                )
            }

            val rawResolvedReply = if (errorMsg == null && buffer.isBlank()) {
                errorMsg = "Gemini returned an empty response. Tap Retry."
                errorCategory = AiErrorCategory.EMPTY_RESPONSE
                errorMsg!!
            } else {
                errorMsg ?: buffer.toString()
            }

            val (cleanReply, extractedDirectives) = if (errorMsg == null) {
                JarvisAiDirectiveParser.extractDirectives(rawResolvedReply)
            } else {
                rawResolvedReply to emptyList()
            }
            val resolvedReply = if (errorMsg == null && cleanReply.isBlank() && extractedDirectives.isNotEmpty()) {
                "Opening that for you now."
            } else {
                cleanReply
            }

            if (errorMsg != null) {
                lastFailedRequest = req
                if (errorCategory == AiErrorCategory.INVALID_KEY) {
                    modelManager.markKeyRejectedInChat(errorMsg!!)
                }
            } else {
                lastFailedRequest = null
                modelManager.clearKeyRejectedFlag()
            }

            _state.value = _state.value.copy(
                isConnecting = false,
                isStreaming = false,
                streamingText = "",
                lastError = errorMsg,
                lastErrorCategory = errorCategory,
                canRetryLastFailed = errorMsg != null,
                activeModelLabel = usedModel,
                lastLatencyMs = if (latency > 0L) latency else _state.value.lastLatencyMs
            )

            if (prefs.saveChatHistory && !prefs.privacyStrictMode) {
                withContext(Dispatchers.IO) {
                    if (usedModel.isNotBlank()) {
                        dao.touchSession(sid, usedModel)
                    }
                    persistMessage(
                        sessionId = sid,
                        subject = tool.title,
                        role = "assistant",
                        content = resolvedReply,
                        providerName = "Google Gemini",
                        modelName = usedModel,
                        isError = errorMsg != null
                    )
                }
            }

            if (errorMsg == null && extractedDirectives.isNotEmpty()) {
                onExecuteAiDirectives(extractedDirectives)
            }

            if (errorMsg == null) {
                onSpeakReply(resolvedReply.take(750))
            }

            // Heads-up notification ONLY when app is in background
            if (!isAppInForeground()) {
                onBackgroundReply(
                    sid,
                    if (errorMsg != null) "Jarvis Couldn't Complete Reply" else "Jarvis Reply",
                    resolvedReply,
                    errorMsg != null
                )
            }

            // Automatically drain next queued prompt if present
            val next = requestQueue.removeFirstOrNull()
            _state.value = _state.value.copy(queuedMessagesCount = requestQueue.size)
            if (next != null) {
                launchChatRequest(next, persistUserTurn = false)
            }
        }
    }

    private suspend fun persistUserMessageIfAllowed(
        req: PendingChatRequest,
        modelDisplayLabel: String = _state.value.activeModelLabel
    ) {
        val prefs = currentPrefs()
        if (!prefs.saveChatHistory || prefs.privacyStrictMode) return
        val displayText = buildString {
            append(
                req.prompt.ifBlank {
                    if (req.imageBitmap != null) "Analyze attached image." else "Analyze attached document."
                }
            )
            if (req.attachmentLabel.isNotBlank()) append("\n[Attachment: ${req.attachmentLabel}]")
        }
        val existing = sessions.value.any { it.id == req.sessionId }
        val autoTitle = displayText.lineSequence().firstOrNull().orEmpty().take(42).ifBlank { req.tool.title }
        if (!existing) {
            dao.upsertSession(
                ConversationSessionEntity(
                    id = req.sessionId,
                    title = autoTitle,
                    toolId = req.tool.id,
                    modelId = modelDisplayLabel
                )
            )
        } else {
            dao.touchSession(req.sessionId, modelDisplayLabel)
        }
        persistMessage(
            sessionId = req.sessionId,
            subject = req.tool.title,
            role = "user",
            content = displayText,
            providerName = "User",
            modelName = "",
            hasImage = req.imageBitmap != null,
            attachmentLabel = req.attachmentLabel
        )
    }

    fun analyzeVisionInput(prompt: String, base64Jpeg: String) {
        activeAuxJob?.cancel()
        activeAuxJob = scope.launch {
            val bmp = withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = Base64.decode(base64Jpeg, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }
            if (bmp == null) {
                _state.value = _state.value.copy(visionAnswer = "Could not decode captured image.")
                return@launch
            }
            val prefs = currentPrefs()
            val apiKey = modelManager.getActiveGeminiKey().orEmpty()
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
            try {
                aiRepo.streamChat(
                    apiKey = apiKey,
                    systemInstruction = sys,
                    history = emptyList(),
                    userPrompt = prompt.ifBlank { "Describe everything visible in detail and extract any text or errors." },
                    imageBitmap = bmp,
                    temperature = 0.4f,
                    maxTokens = prefs.speedMode.maxTokens,
                    timeoutMs = DEFAULT_GEMINI_TIMEOUT_MS
                ).collect { ev ->
                    when (ev) {
                        is AiStreamEvent.Delta -> {
                            sb.append(ev.textChunk)
                            _state.value = _state.value.copy(visionAnswer = sb.toString())
                        }
                        is AiStreamEvent.Completed -> {
                            modelManager.recordActiveModelUsed(ev.modelUsed)
                            _state.value = _state.value.copy(
                                lastLatencyMs = ev.latencyMs,
                                activeModelLabel = ev.modelUsed
                            )
                        }
                        is AiStreamEvent.Error -> err = ev.message
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                err = "Vision scan failed. Check connection and try again."
            } finally {
                _state.value = _state.value.copy(isAnalyzingVision = false)
            }

            val out = err?.let { "Vision Error: $it" } ?: sb.toString().ifBlank { "No text or details detected." }
            _state.value = _state.value.copy(isAnalyzingVision = false, visionAnswer = out)
            if (err == null) onSpeakReply(out.take(500))
            if (!isAppInForeground()) {
                onBackgroundReply(_state.value.activeSessionId, if (err != null) "Vision Error" else "Vision Ready", out, err != null)
            }
        }
    }

    fun summarizeBrowserPage(url: String, extractedText: String, instruction: String) {
        activeAuxJob?.cancel()
        activeAuxJob = scope.launch {
            val prefs = currentPrefs()
            val apiKey = modelManager.getActiveGeminiKey().orEmpty()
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
            try {
                aiRepo.streamChat(
                    apiKey = apiKey,
                    systemInstruction = sys,
                    history = emptyList(),
                    userPrompt = "$instruction\n\nURL: $url\nPage Text:\n${extractedText.take(5000)}",
                    temperature = 0.45f,
                    maxTokens = 1600,
                    timeoutMs = DEFAULT_GEMINI_TIMEOUT_MS
                ).collect { ev ->
                    when (ev) {
                        is AiStreamEvent.Delta -> {
                            sb.append(ev.textChunk)
                            _state.value = _state.value.copy(browserSummary = sb.toString())
                        }
                        is AiStreamEvent.Completed -> {
                            modelManager.recordActiveModelUsed(ev.modelUsed)
                            _state.value = _state.value.copy(
                                lastLatencyMs = ev.latencyMs,
                                activeModelLabel = ev.modelUsed
                            )
                        }
                        is AiStreamEvent.Error -> err = ev.message
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                err = "Web summary failed. Tap retry to try again."
            } finally {
                _state.value = _state.value.copy(isAnalyzingBrowser = false)
            }
            val out = err?.let { "Web AI Error: $it" } ?: sb.toString().ifBlank { "No summary produced." }
            _state.value = _state.value.copy(isAnalyzingBrowser = false, browserSummary = out)
        }
    }

    fun runAiCodingTask(taskLabel: String, code: String, language: StudioLanguage, prompt: String) {
        activeAuxJob?.cancel()
        activeAuxJob = scope.launch {
            val prefs = currentPrefs()
            val apiKey = modelManager.getActiveGeminiKey().orEmpty()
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
            try {
                aiRepo.streamChat(
                    apiKey = apiKey,
                    systemInstruction = sys,
                    history = emptyList(),
                    userPrompt = "Task: $taskLabel (${language.label})\nInstruction: $prompt\n\nCode:\n```${language.extension}\n${code.take(6000)}\n```",
                    temperature = 0.3f,
                    maxTokens = 3200,
                    timeoutMs = DEFAULT_GEMINI_TIMEOUT_MS
                ).collect { ev ->
                    when (ev) {
                        is AiStreamEvent.Delta -> {
                            sb.append(ev.textChunk)
                            _state.value = _state.value.copy(codingAiResponse = sb.toString())
                        }
                        is AiStreamEvent.Completed -> {
                            modelManager.recordActiveModelUsed(ev.modelUsed)
                            _state.value = _state.value.copy(
                                lastLatencyMs = ev.latencyMs,
                                activeModelLabel = ev.modelUsed
                            )
                        }
                        is AiStreamEvent.Error -> err = ev.message
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                err = "Coding AI request failed. Check network and retry."
            } finally {
                _state.value = _state.value.copy(isCodingBusy = false)
            }

            val out = err?.let { "Coding AI Error: $it" } ?: sb.toString().ifBlank { "No response received." }
            _state.value = _state.value.copy(isCodingBusy = false, codingAiResponse = out)
            if (taskLabel.equals("Auto-Fix & Apply", true) && err == null) {
                val extracted = extractPrimaryCodeBlock(out)
                val fid = codingController.selectedFileId.value
                if (fid > 0L && extracted.isNotBlank()) {
                    codingController.updateFileContent(fid, extracted, saveHistory = true)
                }
            }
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
        providerName: String = "Google Gemini",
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

    suspend fun appendActionHistoryMessage(
        title: String,
        detail: String,
        isError: Boolean = false
    ) {
        val prefs = currentPrefs()
        if (!prefs.saveChatHistory || prefs.privacyStrictMode) return
        val sid = _state.value.activeSessionId
        withContext(Dispatchers.IO) {
            dao.upsertSession(
                ConversationSessionEntity(
                    id = sid,
                    title = title.take(42).ifBlank { "Jarvis Action" },
                    toolId = _state.value.activeTool.id,
                    modelId = _state.value.activeModelLabel,
                    updatedAt = System.currentTimeMillis()
                )
            )
            dao.insert(
                ConversationMessageEntity(
                    sessionId = sid,
                    subject = "Device Action",
                    role = "assistant",
                    content = "**$title**\n$detail",
                    languageCode = prefs.language.id,
                    providerName = "Jarvis Device Control",
                    modelName = "",
                    isError = isError
                )
            )
        }
    }

    suspend fun clearAllChatsSync() {
        activeStreamJob?.cancel()
        activeStreamJob = null
        requestQueue.clear()
        lastFailedRequest = null
        withContext(Dispatchers.IO) {
            dao.clearAllMessages()
            dao.clearAllSessions()
        }
        val id = System.currentTimeMillis()
        _activeSessionIdFlow.value = id
        onActiveSessionChanged(id)
        _state.value = ChatRuntimeState(
            activeSessionId = id,
            activeModelLabel = if (modelManager.state.value.hasKey) "Gemini Auto" else "Add Gemini Key"
        )
        withContext(Dispatchers.IO) {
            dao.upsertSession(
                ConversationSessionEntity(
                    id = id,
                    title = "New Chat",
                    toolId = JarvisToolId.GENERAL_ASSISTANT.id,
                    modelId = "Gemini Auto"
                )
            )
        }
    }

    fun clearAllChats() {
        scope.launch {
            clearAllChatsSync()
        }
    }
}
