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
import com.example.ai.MemoryAndGreetingEngine
import com.example.ai.PhoneticBanglaTransliterator
import com.example.ai.SpeedMode
import com.example.coding.CodingStudioController
import com.example.coding.StudioLanguage
import com.example.data.local.ConversationDao
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisMemoryEntity
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.MemoryDao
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private data class LocalChatItem(
    val tempId: Long,
    val persistedId: Long? = null,
    val entity: ConversationMessageEntity
)

data class PendingChatRequest(
    val sessionId: Long,
    val tool: JarvisToolId,
    val prompt: String,
    val imageBitmap: Bitmap? = null,
    val attachmentLabel: String = "",
    val attachmentTextContext: String = "",
    val localUserTempId: Long? = null,
    val persistedUserId: Long? = null,
    val persistJob: Job? = null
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
    private val onExecuteAiDirectives: (List<AutomationStepSpec>) -> Unit = {},
    private val memoryDao: MemoryDao? = null,
    private val onNewEmptySessionCreated: () -> Unit = {}
) {
    private val startSessionId = initialSessionId?.takeIf { it > 0L } ?: System.currentTimeMillis()
    private val _state = MutableStateFlow(ChatRuntimeState(activeSessionId = startSessionId))
    val state: StateFlow<ChatRuntimeState> = _state.asStateFlow()

    val sessions: StateFlow<List<ConversationSessionEntity>> = dao.observeSessions()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _activeSessionIdFlow = MutableStateFlow(startSessionId)
    private val _localMessages = MutableStateFlow<Map<Long, List<LocalChatItem>>>(emptyMap())
    private val nextTempIdSeq = AtomicLong(-10L)
    private val lastTimestampSeq = AtomicLong(0L)
    private val hasUserInteractedWithSession = AtomicBoolean(false)

    val activeMessages: StateFlow<List<ConversationMessageEntity>> = combine(
        _activeSessionIdFlow.flatMapLatest { sid -> dao.observeMessagesForSession(sid) },
        _localMessages,
        _activeSessionIdFlow
    ) { roomMessages, localMap, sid ->
        val roomIds = roomMessages.map { it.id }.toSet()
        val pendingOrEphemeral = localMap[sid].orEmpty()
            .filter { item -> item.persistedId == null || item.persistedId !in roomIds }
            .map { it.entity }
        if (pendingOrEphemeral.isEmpty()) {
            roomMessages
        } else {
            (roomMessages + pendingOrEphemeral).sortedWith(
                compareBy<ConversationMessageEntity> { it.timestamp }.thenBy { it.id }
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val allMessages: StateFlow<List<ConversationMessageEntity>> = dao.observeAll()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val requestQueue = ArrayDeque<PendingChatRequest>()
    private var isRequestActive = false
    private var lastFailedRequest: PendingChatRequest? = null
    private var activeStreamJob: Job? = null
    private var activeAuxJob: Job? = null

    init {
        onActiveSessionChanged(startSessionId)
        scope.launch {
            if (initialSessionId != null && initialSessionId > 0L) {
                val existing = withContext(Dispatchers.IO) { dao.getSessionById(initialSessionId) }
                if (existing != null) {
                    _state.value = _state.value.copy(
                        activeTool = JarvisToolId.fromId(existing.toolId),
                        activeModelLabel = existing.modelId.ifBlank { _state.value.activeModelLabel }
                    )
                }
            } else {
                val restored = withContext(Dispatchers.IO) {
                    val lastId = prefsRepo.getLastActiveSessionId()
                    val byId = if (lastId > 0L) dao.getSessionById(lastId) else null
                    if (byId != null) {
                        val msgs = dao.getMessagesSnapshot(byId.id)
                        if (msgs.isNotEmpty()) byId else (dao.getMostRecentSession() ?: byId)
                    } else {
                        dao.getMostRecentSession()
                    }
                }
                if (restored != null && !hasUserInteractedWithSession.get()) {
                    _activeSessionIdFlow.value = restored.id
                    onActiveSessionChanged(restored.id)
                    _state.value = _state.value.copy(
                        activeSessionId = restored.id,
                        activeTool = JarvisToolId.fromId(restored.toolId),
                        activeModelLabel = restored.modelId.ifBlank { _state.value.activeModelLabel }
                    )
                    withContext(Dispatchers.IO) { prefsRepo.setLastActiveSessionId(restored.id) }
                }
            }
        }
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

    private fun nextTempId(): Long = nextTempIdSeq.decrementAndGet()

    private fun nextMonotonicTimestamp(): Long {
        while (true) {
            val prev = lastTimestampSeq.get()
            val candidate = maxOf(System.currentTimeMillis(), prev + 1L)
            if (lastTimestampSeq.compareAndSet(prev, candidate)) return candidate
        }
    }

    private fun addLocalMessage(sessionId: Long, entity: ConversationMessageEntity): LocalChatItem {
        val tempId = nextTempId()
        val item = LocalChatItem(
            tempId = tempId,
            persistedId = null,
            entity = entity.copy(id = tempId)
        )
        val current = _localMessages.value.toMutableMap()
        val list = current[sessionId].orEmpty().toMutableList()
        list.add(item)
        current[sessionId] = list
        _localMessages.value = current
        return item
    }

    private fun markLocalMessagePersisted(sessionId: Long, tempId: Long, rowId: Long) {
        if (rowId <= 0L) return
        val current = _localMessages.value.toMutableMap()
        val list = current[sessionId] ?: return
        var updated = false
        val newList = list.map { item ->
            if (item.tempId == tempId) {
                updated = true
                item.copy(persistedId = rowId)
            } else {
                item
            }
        }
        if (updated) {
            current[sessionId] = newList
            _localMessages.value = current
        }
    }

    private fun removeLocalMessageById(sessionId: Long, messageId: Long) {
        val current = _localMessages.value.toMutableMap()
        val list = current[sessionId] ?: return
        val filtered = list.filterNot { it.tempId == messageId || it.persistedId == messageId || it.entity.id == messageId }
        if (filtered.size != list.size) {
            if (filtered.isEmpty()) current.remove(sessionId) else current[sessionId] = filtered
            _localMessages.value = current
        }
    }

    private fun removeLocalMessagesAfter(sessionId: Long, afterTimestamp: Long) {
        val current = _localMessages.value.toMutableMap()
        val list = current[sessionId] ?: return
        val filtered = list.filterNot { it.entity.timestamp > afterTimestamp }
        if (filtered.size != list.size) {
            if (filtered.isEmpty()) current.remove(sessionId) else current[sessionId] = filtered
            _localMessages.value = current
        }
    }

    fun createNewSession(tool: JarvisToolId = JarvisToolId.GENERAL_ASSISTANT) {
        hasUserInteractedWithSession.set(true)
        synchronized(requestQueue) { requestQueue.clear() }
        stopGeneration()
        lastFailedRequest = null
        val id = nextMonotonicTimestamp()
        _activeSessionIdFlow.value = id
        onActiveSessionChanged(id)
        val modelLabel = modelManager.state.value.activeModelDisplayName.ifBlank { "Auto" }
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
        onNewEmptySessionCreated()
        scope.launch(Dispatchers.IO) {
            prefsRepo.setLastActiveSessionId(id)
            val prefs = currentPrefs()
            if (prefs.saveChatHistory && !prefs.privacyStrictMode) {
                val existingTitles = dao.getRecentSessionsSnapshot(50).map { it.title }.toSet()
                val baseTitle = if (tool == JarvisToolId.GENERAL_ASSISTANT) "New Chat" else tool.title
                val uniqueTitle = if (baseTitle !in existingTitles) {
                    baseTitle
                } else {
                    var idx = 2
                    while ("$baseTitle $idx" in existingTitles) idx++
                    "$baseTitle $idx"
                }
                dao.upsertSession(
                    ConversationSessionEntity(
                        id = id,
                        title = uniqueTitle,
                        toolId = tool.id,
                        modelId = modelLabel
                    )
                )
            }
        }
    }

    fun selectSession(session: ConversationSessionEntity) {
        hasUserInteractedWithSession.set(true)
        synchronized(requestQueue) { requestQueue.clear() }
        stopGeneration()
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
        scope.launch(Dispatchers.IO) {
            prefsRepo.setLastActiveSessionId(session.id)
        }
    }

    fun openSessionById(sessionId: Long) {
        if (sessionId <= 0L) return
        hasUserInteractedWithSession.set(true)
        val existing = sessions.value.firstOrNull { it.id == sessionId }
        if (existing != null) {
            selectSession(existing)
            return
        }
        synchronized(requestQueue) { requestQueue.clear() }
        stopGeneration()
        lastFailedRequest = null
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
        scope.launch(Dispatchers.IO) {
            prefsRepo.setLastActiveSessionId(sessionId)
            val dbSession = dao.getSessionById(sessionId)
            if (dbSession != null && _state.value.activeSessionId == sessionId) {
                _state.value = _state.value.copy(
                    activeTool = JarvisToolId.fromId(dbSession.toolId)
                )
            }
        }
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
        hasUserInteractedWithSession.set(true)
        val currentMap = _localMessages.value.toMutableMap()
        if (currentMap.remove(sessionId) != null) {
            _localMessages.value = currentMap
        }
        scope.launch(Dispatchers.IO) {
            dao.deleteMessagesForSession(sessionId)
            dao.deleteSession(sessionId)
            if (_state.value.activeSessionId == sessionId) {
                val remaining = dao.getMostRecentSession()
                    ?: sessions.value.firstOrNull { it.id != sessionId }
                withContext(Dispatchers.Main) {
                    if (remaining != null) selectSession(remaining) else createNewSession()
                }
            }
        }
    }

    fun deleteMessage(messageId: Long) {
        removeLocalMessageById(_state.value.activeSessionId, messageId)
        if (messageId > 0L) {
            scope.launch(Dispatchers.IO) {
                dao.deleteMessageById(messageId)
            }
        }
    }

    fun editAndResendUserMessage(message: ConversationMessageEntity, editedContent: String) {
        val clean = editedContent.trim()
        if (clean.isBlank()) return
        removeLocalMessagesAfter(message.sessionId, message.timestamp)
        removeLocalMessageById(message.sessionId, message.id)
        scope.launch {
            withContext(Dispatchers.IO) {
                dao.deleteMessagesAfter(message.sessionId, message.timestamp)
                if (message.id > 0L) dao.deleteMessageById(message.id)
            }
            sendMessage(clean)
        }
    }

    fun stopGeneration() {
        val job = activeStreamJob
        activeStreamJob = null
        job?.cancel()
        val partial = _state.value.streamingText.trim()
        val sid = _state.value.activeSessionId
        val tool = _state.value.activeTool
        val modelLabel = _state.value.activeModelLabel
        if (partial.isNotBlank()) {
            val prefs = currentPrefs()
            val stopContent = "$partial\n\n[Generation stopped]"
            val localItem = addLocalMessage(
                sid,
                ConversationMessageEntity(
                    sessionId = sid,
                    subject = tool.title,
                    timestamp = nextMonotonicTimestamp(),
                    role = "assistant",
                    content = stopContent,
                    languageCode = prefs.language.id,
                    providerName = "Google Gemini",
                    modelName = modelLabel
                )
            )
            if (prefs.saveChatHistory && !prefs.privacyStrictMode) {
                scope.launch(Dispatchers.IO) {
                    val rowId = persistMessage(
                        sessionId = sid,
                        subject = tool.title,
                        role = "assistant",
                        content = stopContent,
                        modelName = modelLabel,
                        timestamp = localItem.entity.timestamp
                    )
                    markLocalMessagePersisted(sid, localItem.tempId, rowId)
                }
            }
        }
        _state.value = _state.value.copy(
            isConnecting = false,
            isStreaming = false,
            streamingText = ""
        )
        // Drain next queued prompt if user already queued another message
        val (next, remainingQueueSize) = synchronized(requestQueue) {
            val polled = requestQueue.removeFirstOrNull()
            if (polled == null) {
                isRequestActive = false
            }
            polled to requestQueue.size
        }
        _state.value = _state.value.copy(queuedMessagesCount = remainingQueueSize)
        if (next != null) {
            launchChatRequest(next, persistUserTurn = true)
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
        hasUserInteractedWithSession.set(true)

        val sid = _state.value.activeSessionId
        val tool = _state.value.activeTool
        val prefs = currentPrefs()

        val queuedSize = synchronized(requestQueue) {
            if (isRequestActive) {
                requestQueue.addLast(
                    PendingChatRequest(
                        sessionId = sid,
                        tool = tool,
                        prompt = text,
                        imageBitmap = imageBitmap,
                        attachmentLabel = attachmentLabel,
                        attachmentTextContext = attachmentTextContext
                    )
                )
                requestQueue.size
            } else {
                isRequestActive = true
                -1
            }
        }
        if (queuedSize >= 0) {
            _state.value = _state.value.copy(queuedMessagesCount = queuedSize)
            return
        }

        val modelDisplayLabel = modelManager.state.value.activeModelDisplayName.ifBlank { "Gemini Auto" }
        val convertedPair = PhoneticBanglaTransliterator.formatUserPromptWithPhoneticHint(
            rawUserInput = text,
            phoneticBanglaEnabled = prefs.phoneticBanglaModeEnabled
        )
        val displayPrompt = if (convertedPair.first != text && prefs.phoneticBanglaModeEnabled) {
            "${convertedPair.first}\n($text)"
        } else {
            text
        }
        val displayText = buildDisplayUserText(displayPrompt, imageBitmap != null, attachmentLabel)
        val userTs = nextMonotonicTimestamp()
        val localUserItem = addLocalMessage(
            sid,
            ConversationMessageEntity(
                sessionId = sid,
                subject = tool.title,
                timestamp = userTs,
                role = "user",
                content = displayText,
                languageCode = prefs.language.id,
                providerName = "User",
                modelName = "",
                hasImageAttachment = imageBitmap != null,
                attachmentLabel = attachmentLabel
            )
        )

        val baseReq = PendingChatRequest(
            sessionId = sid,
            tool = tool,
            prompt = text,
            imageBitmap = imageBitmap,
            attachmentLabel = attachmentLabel,
            attachmentTextContext = attachmentTextContext,
            localUserTempId = localUserItem.tempId
        )

        val persistJob = scope.launch(Dispatchers.IO) {
            val rowId = persistUserMessageToRoomIfAllowed(
                req = baseReq,
                displayText = displayText,
                timestamp = userTs,
                modelDisplayLabel = modelDisplayLabel
            )
            if (rowId > 0L) {
                markLocalMessagePersisted(sid, localUserItem.tempId, rowId)
            }
        }
        launchChatRequest(baseReq.copy(persistJob = persistJob), persistUserTurn = false)
    }

    fun retryLastFailedMessage() {
        val failed = lastFailedRequest
        if (failed != null) {
            scope.launch {
                val sid = failed.sessionId
                val trailingLocalError = _localMessages.value[sid].orEmpty().lastOrNull()?.entity
                if (trailingLocalError != null && trailingLocalError.isError) {
                    removeLocalMessageById(sid, trailingLocalError.id)
                }
                val msgs = withContext(Dispatchers.IO) { dao.getMessagesSnapshot(sid) }
                val trailingError = msgs.lastOrNull()
                if (trailingError != null && trailingError.isError) {
                    removeLocalMessageById(sid, trailingError.id)
                    withContext(Dispatchers.IO) { dao.deleteMessageById(trailingError.id) }
                }
                synchronized(requestQueue) { isRequestActive = true }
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
            val msgs = (withContext(Dispatchers.IO) { dao.getMessagesSnapshot(sid) } +
                _localMessages.value[sid].orEmpty().map { it.entity })
                .distinctBy { it.id }
                .sortedWith(compareBy<ConversationMessageEntity> { it.timestamp }.thenBy { it.id })
            val lastUser = msgs.lastOrNull { it.role == "user" } ?: return@launch
            val cleanPrompt = lastUser.content.replace(Regex("\n\\[Attachment: .*?\\]"), "").trim()
            removeLocalMessagesAfter(sid, lastUser.timestamp)
            removeLocalMessageById(sid, lastUser.id)
            withContext(Dispatchers.IO) {
                dao.deleteMessagesAfter(sid, lastUser.timestamp)
                if (lastUser.id > 0L) dao.deleteMessageById(lastUser.id)
            }
            sendMessage(cleanPrompt)
        }
    }

    private fun launchChatRequest(req: PendingChatRequest, persistUserTurn: Boolean) {
        activeStreamJob?.cancel()
        val initialModelLabel = modelManager.state.value.activeModelDisplayName.ifBlank { "Gemini Auto" }
        _state.value = _state.value.copy(
            isConnecting = true,
            isStreaming = true,
            streamingText = "",
            lastError = null,
            lastErrorCategory = null,
            canRetryLastFailed = false,
            activeModelLabel = initialModelLabel
        )
        activeStreamJob = scope.launch {
            req.persistJob?.join()

            val prefs = currentPrefs()
            val sid = req.sessionId
            val tool = req.tool
            val apiKey = modelManager.getActiveGeminiKey().orEmpty()
            val modelDisplayLabel = modelManager.state.value.activeModelDisplayName.ifBlank { initialModelLabel }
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

            var currentTempId = req.localUserTempId
            if (persistUserTurn) {
                val displayPrompt = if (convertedPair.first != req.prompt && prefs.phoneticBanglaModeEnabled) {
                    "${convertedPair.first}\n(${req.prompt})"
                } else req.prompt
                val displayText = buildDisplayUserText(displayPrompt, req.imageBitmap != null, req.attachmentLabel)
                val ts = nextMonotonicTimestamp()
                val localUser = addLocalMessage(
                    sid,
                    ConversationMessageEntity(
                        sessionId = sid,
                        subject = tool.title,
                        timestamp = ts,
                        role = "user",
                        content = displayText,
                        languageCode = prefs.language.id,
                        providerName = "User",
                        hasImageAttachment = req.imageBitmap != null,
                        attachmentLabel = req.attachmentLabel
                    )
                )
                currentTempId = localUser.tempId
                val rowId = withContext(Dispatchers.IO) {
                    persistUserMessageToRoomIfAllowed(req, displayText, ts, modelDisplayLabel)
                }
                if (rowId > 0L) markLocalMessagePersisted(sid, localUser.tempId, rowId)
            }

            val currentLocalItem = _localMessages.value[sid].orEmpty().firstOrNull { it.tempId == currentTempId }
            val currentUserPersistedId = currentLocalItem?.persistedId
            val currentUserTs = currentLocalItem?.entity?.timestamp ?: Long.MAX_VALUE

            val history = withContext(Dispatchers.IO) {
                val dbMsgs = dao.getMessagesSnapshot(sid)
                val dbIds = dbMsgs.map { it.id }.toSet()
                val memMsgs = _localMessages.value[sid].orEmpty()
                    .filter { it.persistedId == null || it.persistedId !in dbIds }
                    .map { it.entity }
                (dbMsgs + memMsgs)
                    .filter { msg ->
                        !msg.isError &&
                            msg.id != currentTempId &&
                            (currentUserPersistedId == null || msg.id != currentUserPersistedId) &&
                            msg.timestamp <= currentUserTs
                    }
                    .sortedWith(compareBy<ConversationMessageEntity> { it.timestamp }.thenBy { it.id })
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

            val memoryContext = withContext(Dispatchers.IO) {
                if (prefs.privacyStrictMode) {
                    ""
                } else {
                    val savedMemories = runCatching {
                        val existing = memoryDao?.getMemoriesSnapshot(100).orEmpty().toMutableList()
                        val extracted = MemoryAndGreetingEngine.extractMemoriesFromUserMessage(req.prompt)
                        for (fact in extracted) {
                            if (!MemoryAndGreetingEngine.isDuplicateMemory(existing, fact.content)) {
                                val entity = JarvisMemoryEntity(
                                    category = fact.category,
                                    content = fact.content,
                                    sourceSessionId = sid
                                )
                                memoryDao?.insert(entity)
                                existing.add(0, entity)
                            }
                        }
                        existing
                    }.getOrDefault(emptyList())
                    val recentAcrossAll = runCatching {
                        dao.getRecentMessagesAcrossAllSessions(60)
                    }.getOrDefault(emptyList())
                    MemoryAndGreetingEngine.buildMemoryContext(
                        memories = savedMemories,
                        currentSessionId = sid,
                        recentAllMessages = recentAcrossAll,
                        currentPrompt = req.prompt
                    )
                }
            }

            val sysPrompt = aiRepo.buildSystemInstruction(
                personality = prefs.personality,
                language = prefs.language,
                subject = tool.title,
                speedMode = prefs.speedMode,
                masterPrompt = prefs.masterPrompt,
                phoneticBanglaEnabled = prefs.phoneticBanglaModeEnabled,
                autoVoiceSpeechEnabled = prefs.autoVoiceSpeechEnabled,
                memoryContext = memoryContext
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
                    timeoutMs = prefs.requestTimeoutSeconds.coerceIn(15, 120) * 1000,
                    providerHint = modelManager.state.value.activeProviderType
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
            }

            try {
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

                // Commit assistant message to local/Room state BEFORE clearing streamingText,
                // guaranteeing neither user message nor AI reply ever disappears or flickers.
                val replyTs = nextMonotonicTimestamp()
                val localReply = addLocalMessage(
                    sid,
                    ConversationMessageEntity(
                        sessionId = sid,
                        subject = tool.title,
                        timestamp = replyTs,
                        role = "assistant",
                        content = resolvedReply,
                        languageCode = prefs.language.id,
                        providerName = "Google Gemini",
                        modelName = usedModel,
                        isError = errorMsg != null
                    )
                )

                val latestPrefs = currentPrefs()
                if (latestPrefs.saveChatHistory && !latestPrefs.privacyStrictMode) {
                    withContext(Dispatchers.IO) {
                        ensureSessionExistsAndTouch(
                            sessionId = sid,
                            fallbackTitle = req.prompt.ifBlank { tool.title },
                            tool = tool,
                            modelLabel = usedModel
                        )
                        val rowId = persistMessage(
                            sessionId = sid,
                            subject = tool.title,
                            role = "assistant",
                            content = resolvedReply,
                            providerName = "Google Gemini",
                            modelName = usedModel,
                            isError = errorMsg != null,
                            timestamp = replyTs
                        )
                        markLocalMessagePersisted(sid, localReply.tempId, rowId)
                        prefsRepo.setLastActiveSessionId(sid)
                    }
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
            } finally {
                if (_state.value.isStreaming || _state.value.isConnecting) {
                    _state.value = _state.value.copy(
                        isConnecting = false,
                        isStreaming = false,
                        streamingText = ""
                    )
                }
            }

            // Automatically drain next queued prompt if present
            val (next, remainingQueueSize) = synchronized(requestQueue) {
                val polled = requestQueue.removeFirstOrNull()
                if (polled == null) {
                    isRequestActive = false
                }
                polled to requestQueue.size
            }
            _state.value = _state.value.copy(queuedMessagesCount = remainingQueueSize)
            if (next != null) {
                activeStreamJob = null
                launchChatRequest(next, persistUserTurn = true)
            }
        }
    }

    private fun buildDisplayUserText(prompt: String, hasImage: Boolean, attachmentLabel: String): String {
        return buildString {
            append(
                prompt.ifBlank {
                    if (hasImage) "Analyze attached image." else "Analyze attached document."
                }
            )
            if (attachmentLabel.isNotBlank()) append("\n[Attachment: $attachmentLabel]")
        }
    }

    private suspend fun ensureSessionExistsAndTouch(
        sessionId: Long,
        fallbackTitle: String,
        tool: JarvisToolId,
        modelLabel: String
    ) {
        val existing = dao.getSessionById(sessionId)
        val cleanTitle = MemoryAndGreetingEngine.generateSmartSessionTitle(
            firstUserPrompt = fallbackTitle,
            fallback = tool.title
        )
        if (existing == null) {
            dao.upsertSession(
                ConversationSessionEntity(
                    id = sessionId,
                    title = cleanTitle,
                    toolId = tool.id,
                    modelId = modelLabel
                )
            )
        } else if (
            (existing.title == "New Chat" || existing.title.startsWith("New Chat ")) &&
            cleanTitle.isNotBlank() &&
            !cleanTitle.startsWith("New Chat")
        ) {
            dao.updateTitleAndTouch(sessionId, cleanTitle, modelLabel)
        } else {
            dao.touchSession(sessionId, modelLabel)
        }
    }

    private suspend fun persistUserMessageToRoomIfAllowed(
        req: PendingChatRequest,
        displayText: String,
        timestamp: Long,
        modelDisplayLabel: String
    ): Long {
        val prefs = currentPrefs()
        if (!prefs.saveChatHistory || prefs.privacyStrictMode) return 0L
        prefsRepo.setLastActiveSessionId(req.sessionId)
        ensureSessionExistsAndTouch(
            sessionId = req.sessionId,
            fallbackTitle = displayText,
            tool = req.tool,
            modelLabel = modelDisplayLabel
        )
        return persistMessage(
            sessionId = req.sessionId,
            subject = req.tool.title,
            role = "user",
            content = displayText,
            providerName = "User",
            modelName = "",
            hasImage = req.imageBitmap != null,
            attachmentLabel = req.attachmentLabel,
            timestamp = timestamp
        )
    }

    fun recordExternalUserTurn(rawPrompt: String): Long {
        val text = rawPrompt.trim()
        if (text.isBlank()) return 0L
        hasUserInteractedWithSession.set(true)
        val sid = _state.value.activeSessionId
        val tool = _state.value.activeTool
        val prefs = currentPrefs()
        val ts = nextMonotonicTimestamp()
        val local = addLocalMessage(
            sid,
            ConversationMessageEntity(
                sessionId = sid,
                subject = tool.title,
                timestamp = ts,
                role = "user",
                content = text,
                languageCode = prefs.language.id,
                providerName = "User",
                modelName = ""
            )
        )
        if (prefs.saveChatHistory && !prefs.privacyStrictMode) {
            scope.launch(Dispatchers.IO) {
                prefsRepo.setLastActiveSessionId(sid)
                ensureSessionExistsAndTouch(
                    sessionId = sid,
                    fallbackTitle = text,
                    tool = tool,
                    modelLabel = _state.value.activeModelLabel
                )
                val rowId = persistMessage(
                    sessionId = sid,
                    subject = tool.title,
                    role = "user",
                    content = text,
                    providerName = "User",
                    modelName = "",
                    timestamp = ts
                )
                markLocalMessagePersisted(sid, local.tempId, rowId)
            }
        }
        return ts
    }

    suspend fun recordExternalAssistantTurn(
        sessionId: Long,
        fallbackTitle: String,
        content: String,
        isError: Boolean = false
    ) {
        val prefs = currentPrefs()
        val tool = _state.value.activeTool
        val modelLabel = _state.value.activeModelLabel
        val ts = nextMonotonicTimestamp()
        val local = addLocalMessage(
            sessionId,
            ConversationMessageEntity(
                sessionId = sessionId,
                subject = "Assistant",
                timestamp = ts,
                role = "assistant",
                content = content,
                languageCode = prefs.language.id,
                providerName = "Google Gemini",
                modelName = modelLabel,
                isError = isError
            )
        )
        if (prefs.saveChatHistory && !prefs.privacyStrictMode) {
            withContext(Dispatchers.IO) {
                prefsRepo.setLastActiveSessionId(sessionId)
                ensureSessionExistsAndTouch(
                    sessionId = sessionId,
                    fallbackTitle = fallbackTitle,
                    tool = tool,
                    modelLabel = modelLabel
                )
                val rowId = persistMessage(
                    sessionId = sessionId,
                    subject = "Assistant",
                    role = "assistant",
                    content = content,
                    providerName = "Google Gemini",
                    modelName = modelLabel,
                    isError = isError,
                    timestamp = ts
                )
                markLocalMessagePersisted(sessionId, local.tempId, rowId)
            }
        }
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
                    timeoutMs = DEFAULT_GEMINI_TIMEOUT_MS,
                    providerHint = modelManager.state.value.activeProviderType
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
                    timeoutMs = DEFAULT_GEMINI_TIMEOUT_MS,
                    providerHint = modelManager.state.value.activeProviderType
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
                    timeoutMs = DEFAULT_GEMINI_TIMEOUT_MS,
                    providerHint = modelManager.state.value.activeProviderType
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
        isError: Boolean = false,
        timestamp: Long = nextMonotonicTimestamp()
    ): Long {
        return dao.insert(
            ConversationMessageEntity(
                sessionId = sessionId,
                subject = subject,
                timestamp = timestamp,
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
        val sid = _state.value.activeSessionId
        val ts = nextMonotonicTimestamp()
        val content = "**$title**\n$detail"
        val local = addLocalMessage(
            sid,
            ConversationMessageEntity(
                sessionId = sid,
                subject = "Device Action",
                timestamp = ts,
                role = "assistant",
                content = content,
                languageCode = prefs.language.id,
                providerName = "Jarvis Device Control",
                modelName = "",
                isError = isError
            )
        )
        if (!prefs.saveChatHistory || prefs.privacyStrictMode) return
        withContext(Dispatchers.IO) {
            ensureSessionExistsAndTouch(
                sessionId = sid,
                fallbackTitle = title,
                tool = _state.value.activeTool,
                modelLabel = _state.value.activeModelLabel
            )
            val rowId = dao.insert(
                ConversationMessageEntity(
                    sessionId = sid,
                    subject = "Device Action",
                    timestamp = ts,
                    role = "assistant",
                    content = content,
                    languageCode = prefs.language.id,
                    providerName = "Jarvis Device Control",
                    modelName = "",
                    isError = isError
                )
            )
            markLocalMessagePersisted(sid, local.tempId, rowId)
            prefsRepo.setLastActiveSessionId(sid)
        }
    }

    suspend fun clearAllChatsSync() {
        hasUserInteractedWithSession.set(true)
        activeStreamJob?.cancel()
        activeStreamJob = null
        requestQueue.clear()
        lastFailedRequest = null
        _localMessages.value = emptyMap()
        withContext(Dispatchers.IO) {
            dao.clearAllMessages()
            dao.clearAllSessions()
        }
        val id = nextMonotonicTimestamp()
        _activeSessionIdFlow.value = id
        onActiveSessionChanged(id)
        _state.value = ChatRuntimeState(
            activeSessionId = id,
            activeModelLabel = if (modelManager.state.value.hasKey) "Gemini Auto" else "Add Gemini Key"
        )
        withContext(Dispatchers.IO) {
            prefsRepo.setLastActiveSessionId(id)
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
