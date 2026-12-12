package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiCommandInterpreter
import com.example.ai.AiProviderMode
import com.example.ai.AiStreamEvent
import com.example.ai.ApiKeyTestResult
import com.example.ai.ChatTurn
import com.example.ai.DirectGeminiRestClient
import com.example.ai.GeminiAiRepository
import com.example.ai.SampleAiCommandInterpreter
import com.example.ai.SpeechCleaner
import com.example.ai.SpeedMode
import com.example.coding.CodingStudioController
import com.example.coding.StudioLanguage
import com.example.controllers.AndroidDeviceController
import com.example.controllers.DeviceTelemetryProvider
import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionLogRepository
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.UsageSessionEntity
import com.example.data.local.UserPreferencesRepository
import com.example.model.ActionCategory
import com.example.model.AiInterpretationResult
import com.example.model.AllowlistedActionId
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarState
import com.example.model.CapturedNotification
import com.example.model.CommandSource
import com.example.model.ContactItem
import com.example.model.DeviceTelemetry
import com.example.model.ExecutionOutcome
import com.example.model.InstalledAppInfo
import com.example.model.PendingConfirmation
import com.example.model.PermissionStatusItem
import com.example.model.StructuredAction
import com.example.model.VerificationStatus
import com.example.services.FloatingOverlayState
import com.example.services.JarvisFloatingOverlayService
import com.example.services.JarvisNotificationListenerService
import com.example.services.JarvisTaskNotifier
import com.example.services.JarvisVoiceForegroundService
import com.example.services.VoiceForegroundServiceState
import com.example.ui.components.JarvisCoreState
import com.example.ui.components.ParticleQualityTier
import com.example.ui.theme.JarvisThemeCatalog
import com.example.ui.theme.JarvisThemeSpec
import com.example.ui.theme.ThemeScheduleMode
import com.example.voice.FemaleVoiceManager
import com.example.voice.FemaleVoiceUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class JarvisDashboardState(
    val commandInput: String = "",
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val permissions: List<PermissionStatusItem> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val appSearchQuery: String = "",
    val contacts: List<ContactItem> = emptyList(),
    val contactSearchQuery: String = "",
    val lastAiResult: AiInterpretationResult? = null,
    val lastOutcome: ExecutionOutcome? = null,
    val pendingConfirmation: PendingConfirmation? = null,
    val isProcessingCommand: Boolean = false
)

data class JarvisAiRuntimeState(
    val avatarState: AvatarState = AvatarState.IDLE,
    val coreState: JarvisCoreState = JarvisCoreState.IDLE,
    val activeSubject: String = "General",
    val activeSessionId: Long = System.currentTimeMillis(),
    val activeModelName: String = "gemini-2.5-flash",
    val isStreamingChat: Boolean = false,
    val streamingChatText: String = "",
    val lastChatError: String? = null,
    val isAppCheckOrAuthError: Boolean = false,
    val visionAnswer: String = "",
    val isAnalyzingVision: Boolean = false,
    val browserSummary: String = "",
    val isAnalyzingBrowser: Boolean = false,
    val codingAiResponse: String = "",
    val isCodingAiBusy: Boolean = false,
    val isTestingGemini: Boolean = false,
    val isTestingKeys: Boolean = false,
    val keyTestResults: Map<Int, ApiKeyTestResult> = emptyMap(),
    val geminiHealthMessage: String = "Gemini Ready • Auto Failover",
    val geminiHealthOk: Boolean? = null,
    val lastLatencyMs: Long = 0L,
    val isVoiceCallActive: Boolean = false,
    val appSessionStartMs: Long = System.currentTimeMillis()
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application
    private val db = JarvisDatabase.getInstance(application)
    private val telemetryProvider = DeviceTelemetryProvider(application)
    private val controller = AndroidDeviceController(application, telemetryProvider)
    private val localInterpreter: AiCommandInterpreter = SampleAiCommandInterpreter()
    private val geminiRepo = GeminiAiRepository()
    private val actionLogRepo = ActionLogRepository(db.actionLogDao())
    private val conversationDao = db.conversationDao()
    private val usageSessionDao = db.usageSessionDao()
    private val prefsRepo = UserPreferencesRepository(application)

    val codingController = CodingStudioController(db.codingProjectDao(), viewModelScope)

    private var chatSessionStartedAtMs: Long = System.currentTimeMillis()
    private var chatSessionRequestCount: Int = 0

    private val femaleVoiceManager = FemaleVoiceManager(application) { transcript ->
        _uiState.value = _uiState.value.copy(commandInput = transcript)
        handleUnifiedUserInput(transcript, CommandSource.VOICE)
    }

    private val _uiState = MutableStateFlow(JarvisDashboardState())
    val uiState: StateFlow<JarvisDashboardState> = _uiState.asStateFlow()

    private val _aiState = MutableStateFlow(JarvisAiRuntimeState())
    val aiState: StateFlow<JarvisAiRuntimeState> = _aiState.asStateFlow()

    val voiceState: StateFlow<FemaleVoiceUiState> = femaleVoiceManager.state
    val fgVoiceServiceState: StateFlow<VoiceForegroundServiceState> = JarvisVoiceForegroundService.serviceState
    val overlayState: StateFlow<FloatingOverlayState> = JarvisFloatingOverlayService.overlayState
    val capturedNotifications: StateFlow<List<CapturedNotification>> = JarvisNotificationListenerService.notifications

    val recentLogs: StateFlow<List<ActionLogEntity>> = actionLogRepo.recentActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chatMessages: StateFlow<List<ConversationMessageEntity>> = conversationDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val usageSessions: StateFlow<List<UsageSessionEntity>> = usageSessionDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userPrefs: StateFlow<JarvisUserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), JarvisUserPreferences())

    private val _rotatedThemeId = MutableStateFlow<String?>(null)
    val rotatedThemeId: StateFlow<String?> = _rotatedThemeId.asStateFlow()

    init {
        refreshSystemSnapshot()
        loadInstalledApps()
        loadContacts()

        viewModelScope.launch {
            telemetryProvider.torchState.collect { refreshTelemetryOnly() }
        }

        // Sync saved voice prefs into FemaleVoiceManager
        viewModelScope.launch {
            userPrefs.collect { prefs ->
                femaleVoiceManager.setVoiceSettings(
                    language = prefs.language,
                    voiceName = prefs.voiceName,
                    pitch = prefs.voicePitch,
                    speed = prefs.voiceSpeed,
                    volume = prefs.voiceVolume,
                    externalProviderUrl = prefs.externalTtsUrl
                )
            }
        }

        // Sync voice speaking/listening status with AvatarState + CoreState
        viewModelScope.launch {
            femaleVoiceManager.state.collect { vs ->
                val cur = _aiState.value
                when {
                    vs.isListening -> _aiState.value = cur.copy(
                        avatarState = AvatarState.LISTENING,
                        coreState = JarvisCoreState.LISTENING
                    )
                    vs.isSpeaking -> _aiState.value = cur.copy(
                        avatarState = AvatarState.SPEAKING,
                        coreState = JarvisCoreState.SPEAKING
                    )
                    !cur.isStreamingChat && !cur.isAnalyzingVision && !cur.isCodingAiBusy -> {
                        if (cur.avatarState == AvatarState.LISTENING || cur.avatarState == AvatarState.SPEAKING) {
                            _aiState.value = cur.copy(
                                avatarState = AvatarState.IDLE,
                                coreState = JarvisCoreState.IDLE
                            )
                        }
                    }
                }
            }
        }

        // Theme schedule / auto-rotation loop
        viewModelScope.launch {
            var randomPicked = false
            while (true) {
                val mode = userPrefs.value.themeScheduleMode
                when (mode) {
                    ThemeScheduleMode.AUTO_ROTATE -> {
                        delay(30_000L)
                        _rotatedThemeId.value = JarvisThemeCatalog.allThemes.random().id
                    }
                    ThemeScheduleMode.RANDOM_ON_START -> {
                        if (!randomPicked) {
                            _rotatedThemeId.value = JarvisThemeCatalog.allThemes.random().id
                            randomPicked = true
                        }
                        delay(5_000L)
                    }
                    ThemeScheduleMode.DAY_NIGHT_SCHEDULE -> {
                        val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                        _rotatedThemeId.value = if (hr in 7..18) "arctic_ice" else "neon_obsidian"
                        delay(60_000L)
                    }
                    ThemeScheduleMode.MANUAL -> {
                        _rotatedThemeId.value = null
                        delay(4_000L)
                    }
                }
            }
        }
    }

    fun resolveActiveTheme(prefs: JarvisUserPreferences, rotatedId: String?): JarvisThemeSpec {
        val targetId = rotatedId ?: prefs.themeId
        return if (targetId == "custom") {
            JarvisThemeCatalog.buildCustomTheme(
                prefs.customThemePrimary,
                prefs.customThemeSecondary,
                prefs.customThemeBg,
                prefs.customThemeBorderAlpha,
                prefs.customThemeGlow
            )
        } else {
            JarvisThemeCatalog.findById(targetId)
        }
    }

    fun activeModelDisplayLabel(): String =
        if (userPrefs.value.geminiApiKeys.isNotEmpty()) {
            "Gemini Key #${userPrefs.value.activeApiKeyIndex + 1} (${userPrefs.value.speedMode.label})"
        } else {
            "Gemini AI (${userPrefs.value.speedMode.label})"
        }

    fun updateCommandInput(text: String) {
        _uiState.value = _uiState.value.copy(commandInput = text)
    }

    fun updateAppSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(appSearchQuery = query)
    }

    fun updateContactSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(contactSearchQuery = query)
        loadContacts(query)
    }

    fun refreshSystemSnapshot() {
        viewModelScope.launch(Dispatchers.IO) {
            val telemetry = telemetryProvider.readTelemetry()
            val perms = telemetryProvider.readPermissionMatrix()
            if (telemetry.notificationListenerEnabled) {
                JarvisNotificationListenerService.requestRefresh()
            }
            _uiState.value = _uiState.value.copy(telemetry = telemetry, permissions = perms)
        }
    }

    private fun refreshTelemetryOnly() {
        viewModelScope.launch(Dispatchers.IO) {
            val telemetry = telemetryProvider.readTelemetry()
            _uiState.value = _uiState.value.copy(telemetry = telemetry)
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingApps = true)
            val apps = withContext(Dispatchers.IO) { controller.loadInstalledApps() }
            _uiState.value = _uiState.value.copy(installedApps = apps, isLoadingApps = false)
        }
    }

    fun loadContacts(query: String = _uiState.value.contactSearchQuery) {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { controller.loadContacts(query) }
            _uiState.value = _uiState.value.copy(contacts = items)
        }
    }

    // Chat session & subject helpers
    fun startSubjectChatSession(subject: String, forcedLanguage: AssistantLanguage? = null) {
        commitCurrentUsageSession()
        val newId = System.currentTimeMillis()
        chatSessionStartedAtMs = newId
        chatSessionRequestCount = 0
        _aiState.value = _aiState.value.copy(
            activeSubject = subject,
            activeSessionId = newId,
            lastChatError = null
        )
        if (forcedLanguage != null) {
            setLanguage(forcedLanguage)
        }
    }

    fun reopenSavedSession(sessionId: Long, subject: String) {
        commitCurrentUsageSession()
        chatSessionStartedAtMs = System.currentTimeMillis()
        chatSessionRequestCount = 0
        _aiState.value = _aiState.value.copy(
            activeSubject = subject.ifBlank { "General" },
            activeSessionId = sessionId,
            lastChatError = null
        )
    }

    fun commitCurrentUsageSession() {
        val reqs = chatSessionRequestCount
        val dur = System.currentTimeMillis() - chatSessionStartedAtMs
        val subj = _aiState.value.activeSubject
        val started = chatSessionStartedAtMs
        if (reqs > 0 && dur >= 1_500L) {
            chatSessionRequestCount = 0
            chatSessionStartedAtMs = System.currentTimeMillis()
            viewModelScope.launch(Dispatchers.IO) {
                usageSessionDao.insert(
                    UsageSessionEntity(
                        startedAtMs = started,
                        durationMs = dur,
                        requestCount = reqs,
                        subject = subj
                    )
                )
            }
        }
    }

    // Voice & Call & Avatar triggers
    fun startVoiceListening() = femaleVoiceManager.startListening()
    fun stopVoiceListening() = femaleVoiceManager.stopListening()
    fun setContinuousVoiceMode(enabled: Boolean) = femaleVoiceManager.setContinuousMode(enabled)
    fun previewVoice() = femaleVoiceManager.previewSelectedVoice()
    fun pauseOrStopSpeech() = femaleVoiceManager.pauseOrStopSpeech()
    fun replaySpeech() = femaleVoiceManager.replayLastSpeech()
    fun refreshVoices() = femaleVoiceManager.refreshVoices()
    fun startForegroundVoiceService() = JarvisVoiceForegroundService.startService(appContext)
    fun stopForegroundVoiceService() = JarvisVoiceForegroundService.stopService(appContext)

    fun toggleFloatingOverlay() {
        if (overlayState.value.isRunning) {
            JarvisFloatingOverlayService.stopOverlay(appContext)
            JarvisTaskNotifier.notifyAction(appContext, "Floating HUD", "Background Vision HUD stopped.")
            return
        }
        if (!android.provider.Settings.canDrawOverlays(appContext)) {
            openSystemSettings(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            JarvisTaskNotifier.notifyAction(
                appContext,
                "Overlay Permission Needed",
                "Allow 'Display over other apps' so JARVIS can hover over other apps.",
                isError = true
            )
            return
        }
        JarvisFloatingOverlayService.startOverlay(appContext)
        JarvisTaskNotifier.notifyAction(
            appContext,
            "Vision Floating HUD Active",
            "Floating orb active over all apps for voice, screen reading, and code error fixes."
        )
    }

    fun speakCleanText(text: String) {
        val cleaned = SpeechCleaner.forSpeech(text)
        if (cleaned.isNotBlank()) {
            femaleVoiceManager.speak(cleaned, interrupt = true)
        }
    }

    fun setVoiceCallActive(active: Boolean) {
        _aiState.value = _aiState.value.copy(isVoiceCallActive = active)
        femaleVoiceManager.setContinuousMode(active)
        if (active) {
            greetOnAvatarTap()
            femaleVoiceManager.startListening()
        } else {
            femaleVoiceManager.stopListening()
            femaleVoiceManager.pauseOrStopSpeech()
        }
    }

    fun greetOnAvatarTap() {
        val name = userPrefs.value.userName
        val msg = when (userPrefs.value.language) {
            AssistantLanguage.BENGALI -> "নমস্কার $name, আমি জার্ভিস। বলুন, কীভাবে সাহায্য করতে পারি?"
            AssistantLanguage.HINDI -> "नमस्ते $name, मैं जार्विस हूँ। बताइए, मैं आपकी क्या मदद कर सकती हूँ?"
            else -> "Hello $name. Gemini systems are online. How may I assist you?"
        }
        speakIfEnabled(msg)
    }

    fun previewAvatarState(state: AvatarState) {
        _aiState.value = _aiState.value.copy(
            avatarState = state,
            coreState = when (state) {
                AvatarState.IDLE -> JarvisCoreState.IDLE
                AvatarState.LISTENING -> JarvisCoreState.LISTENING
                AvatarState.THINKING -> JarvisCoreState.THINKING
                AvatarState.SPEAKING -> JarvisCoreState.SPEAKING
                AvatarState.VISION -> JarvisCoreState.VISION
                AvatarState.CODING -> JarvisCoreState.CODING
                AvatarState.SUCCESS -> JarvisCoreState.SUCCESS
                AvatarState.ERROR -> JarvisCoreState.ERROR
                AvatarState.OFFLINE -> JarvisCoreState.OFFLINE
            }
        )
    }

    fun verifyGeminiConnection() {
        if (_aiState.value.isTestingGemini) return
        viewModelScope.launch {
            val prefs = userPrefs.value
            _aiState.value = _aiState.value.copy(
                isTestingGemini = true,
                geminiHealthMessage = "Testing Gemini engine & backup keys..."
            )
            val (ok, msg) = geminiRepo.pingGeminiHealth(
                apiKeys = prefs.geminiApiKeys,
                activeKeyIndex = prefs.activeApiKeyIndex,
                providerMode = prefs.aiProviderMode,
                onKeyRotated = { newIdx ->
                    viewModelScope.launch { prefsRepo.setActiveApiKeyIndex(newIdx) }
                }
            )
            _aiState.value = _aiState.value.copy(
                isTestingGemini = false,
                geminiHealthOk = ok,
                geminiHealthMessage = msg
            )
        }
    }

    fun addGeminiApiKey(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            prefsRepo.addGeminiApiKey(clean)
            if (userPrefs.value.aiProviderMode == AiProviderMode.FIREBASE_ONLY) {
                prefsRepo.setAiProviderMode(AiProviderMode.AUTO)
            }
            val res = withContext(Dispatchers.IO) { geminiRepo.testSingleApiKey(clean) }
            val updatedKeys = userPrefs.value.geminiApiKeys
            val idx = updatedKeys.indexOf(clean).takeIf { it >= 0 } ?: updatedKeys.lastIndex.coerceAtLeast(0)
            _aiState.value = _aiState.value.copy(
                keyTestResults = _aiState.value.keyTestResults + (idx to res),
                geminiHealthOk = res.isWorking,
                geminiHealthMessage = if (res.isWorking) {
                    "Key #${idx + 1} Active (${res.modelUsed})"
                } else {
                    "Key #${idx + 1}: ${res.detail}"
                },
                lastChatError = if (res.isWorking) null else _aiState.value.lastChatError,
                isAppCheckOrAuthError = if (res.isWorking) false else _aiState.value.isAppCheckOrAuthError
            )
        }
    }

    fun removeGeminiApiKey(index: Int) {
        viewModelScope.launch {
            prefsRepo.removeGeminiApiKey(index)
            _aiState.value = _aiState.value.copy(keyTestResults = emptyMap())
        }
    }

    fun selectActiveApiKey(index: Int) {
        viewModelScope.launch {
            prefsRepo.setActiveApiKeyIndex(index)
            _aiState.value = _aiState.value.copy(
                geminiHealthMessage = "Switched to API Key #${index + 1}"
            )
        }
    }

    fun testAllGeminiKeys() {
        val keys = userPrefs.value.geminiApiKeys
        if (keys.isEmpty() || _aiState.value.isTestingKeys) return
        viewModelScope.launch {
            _aiState.value = _aiState.value.copy(isTestingKeys = true)
            val results = mutableMapOf<Int, ApiKeyTestResult>()
            var firstWorkingIdx: Int? = null
            withContext(Dispatchers.IO) {
                keys.forEachIndexed { idx, key ->
                    val res = geminiRepo.testSingleApiKey(key)
                    results[idx] = res
                    if (res.isWorking && firstWorkingIdx == null) {
                        firstWorkingIdx = idx
                    }
                }
            }
            val activeIdx = firstWorkingIdx ?: userPrefs.value.activeApiKeyIndex
            if (firstWorkingIdx != null && firstWorkingIdx != userPrefs.value.activeApiKeyIndex) {
                prefsRepo.setActiveApiKeyIndex(activeIdx)
            }
            val workingCount = results.values.count { it.isWorking }
            _aiState.value = _aiState.value.copy(
                isTestingKeys = false,
                keyTestResults = results,
                geminiHealthOk = workingCount > 0,
                geminiHealthMessage = if (workingCount > 0) {
                    "$workingCount/${keys.size} Gemini Keys Working (Active: #${activeIdx + 1})"
                } else {
                    "0/${keys.size} keys working — check quota or add a new key"
                }
            )
        }
    }

    fun setAiProviderMode(mode: AiProviderMode) = viewModelScope.launch {
        prefsRepo.setAiProviderMode(mode)
    }

    fun setLiteModeEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setLiteModeEnabled(enabled)
    }

    fun openAppInfoForRestrictedSettings() {
        viewModelScope.launch {
            val out = withContext(Dispatchers.Main) { controller.openOwnAppInfo() }
            recordAndPublishOutcome("Unlock Restricted Settings", CommandSource.MANUAL, out, false)
        }
    }

    // Unified command/chat pipeline: runs Android device action if matched, otherwise streams Gemini AI
    fun handleUnifiedUserInput(
        rawText: String,
        source: CommandSource = CommandSource.TEXT,
        imageBitmap: Bitmap? = null
    ) {
        val text = rawText.trim()
        if (text.isBlank() && imageBitmap == null) return
        _uiState.value = _uiState.value.copy(commandInput = "")

        viewModelScope.launch {
            if (imageBitmap == null && text.isNotBlank()) {
                val localMatch = withContext(Dispatchers.Default) {
                    localInterpreter.interpretCommand(text)
                }
                if (localMatch.intentLabel == "BLOCKED_UNSAFE_REQUEST") {
                    val blocked = ExecutionOutcome(
                        actionId = "BLOCKED",
                        title = "Blocked by Allowlist",
                        detail = localMatch.blockReason ?: localMatch.spokenReply,
                        verificationStatus = VerificationStatus.BLOCKED,
                        spokenResponse = localMatch.spokenReply
                    )
                    recordAndPublishOutcome(text, source, blocked, isSampleAi = false)
                    return@launch
                }

                val action = localMatch.action
                if (localMatch.isAllowed && action != null) {
                    val mustConfirm = action.requiresConfirmation &&
                        (userPrefs.value.confirmSensitiveActions ||
                            action.actionId == AllowlistedActionId.CALL_CONTACT ||
                            action.actionId == AllowlistedActionId.SEND_SMS)
                    if (mustConfirm) {
                        _uiState.value = _uiState.value.copy(
                            pendingConfirmation = PendingConfirmation(
                                action = action,
                                source = source,
                                promptTitle = "Confirm Sensitive Action",
                                promptDetail = action.confirmationReason ?: action.summary
                            )
                        )
                        speakIfEnabled(localMatch.spokenReply)
                    } else {
                        executeAndLog(text, source, action, isSampleAi = false)
                    }
                    return@launch
                }
            }

            sendChatMessage(text, imageBitmap)
        }
    }

    fun sendChatMessage(prompt: String, imageBitmap: Bitmap? = null) {
        val text = prompt.trim()
        if (text.isBlank() && imageBitmap == null) return
        val displayPrompt = if (imageBitmap != null) {
            if (text.isNotBlank()) "$text\n[Image Attached]" else "Explain this image."
        } else {
            text
        }

        viewModelScope.launch {
            val prefs = userPrefs.value
            val currentSessionId = _aiState.value.activeSessionId
            val currentSubject = _aiState.value.activeSubject
            prefsRepo.incrementRequestCount()
            chatSessionRequestCount++

            if (prefs.saveChatHistory && !prefs.privacyStrictMode) {
                withContext(Dispatchers.IO) {
                    conversationDao.insert(
                        ConversationMessageEntity(
                            sessionId = currentSessionId,
                            subject = currentSubject,
                            role = "user",
                            content = displayPrompt,
                            languageCode = prefs.language.id,
                            providerName = "User",
                            modelName = "",
                            hasImageAttachment = imageBitmap != null
                        )
                    )
                }
            }

            _aiState.value = _aiState.value.copy(
                avatarState = AvatarState.THINKING,
                coreState = JarvisCoreState.THINKING,
                isStreamingChat = true,
                streamingChatText = "",
                lastChatError = null,
                isAppCheckOrAuthError = false
            )

            val sessionMsgs = chatMessages.value.filter { it.sessionId == currentSessionId || it.sessionId == 0L }
            val history = sessionMsgs.takeLast(12).map { ChatTurn(it.role, it.content) }
            val sysPrompt = geminiRepo.buildSystemInstruction(
                personality = prefs.personality,
                language = prefs.language,
                subject = currentSubject,
                speedMode = prefs.speedMode,
                masterPrompt = prefs.masterPrompt
            )

            val buffer = StringBuilder()
            var errorMsg: String? = null
            var isAuthErr = false
            var latency = 0L
            var usedModel = "gemini-2.5-flash"

            geminiRepo.streamChat(
                systemInstruction = sysPrompt,
                history = history,
                userPrompt = text.ifBlank { "Describe and explain this image clearly." },
                imageBitmap = imageBitmap,
                temperature = prefs.aiTemperature,
                maxTokens = prefs.speedMode.maxTokens,
                apiKeys = prefs.geminiApiKeys,
                activeKeyIndex = prefs.activeApiKeyIndex,
                providerMode = prefs.aiProviderMode,
                onKeyRotated = { newIdx ->
                    viewModelScope.launch { prefsRepo.setActiveApiKeyIndex(newIdx) }
                }
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        buffer.append(ev.textChunk)
                        _aiState.value = _aiState.value.copy(streamingChatText = buffer.toString())
                    }
                    is AiStreamEvent.Completed -> {
                        latency = ev.latencyMs
                        usedModel = ev.modelUsed
                    }
                    is AiStreamEvent.Error -> {
                        errorMsg = ev.message
                        isAuthErr = ev.isAuthOrAppCheckError
                    }
                }
            }

            val finalReply = errorMsg?.let { "Gemini Error: $it" }
                ?: buffer.toString().ifBlank { "No response received from Gemini." }

            _aiState.value = _aiState.value.copy(
                isStreamingChat = false,
                streamingChatText = "",
                activeModelName = usedModel,
                lastChatError = errorMsg,
                isAppCheckOrAuthError = isAuthErr,
                lastLatencyMs = if (latency > 0L) latency else _aiState.value.lastLatencyMs,
                avatarState = if (errorMsg != null) AvatarState.ERROR else AvatarState.IDLE,
                coreState = if (errorMsg != null) JarvisCoreState.ERROR else JarvisCoreState.IDLE
            )
            saveAssistantMessage(
                text = finalReply,
                sessionId = currentSessionId,
                subject = currentSubject,
                model = usedModel
            )
            if (errorMsg == null) {
                speakIfEnabled(finalReply.take(750))
            } else {
                JarvisTaskNotifier.notifyAction(
                    context = appContext,
                    title = "Gemini Chat Error",
                    message = finalReply,
                    isError = true
                )
            }
        }
    }

    fun regenerateLastResponse() {
        val sid = _aiState.value.activeSessionId
        val lastUserMsg = chatMessages.value
            .filter { it.sessionId == sid || it.sessionId == 0L }
            .lastOrNull { it.role == "user" }
            ?.content
            ?.replace("\n[Image Attached]", "")
            ?.trim()
            .orEmpty()
        if (lastUserMsg.isNotBlank() && !_aiState.value.isStreamingChat) {
            sendChatMessage(lastUserMsg, null)
        }
    }

    fun analyzeVisionInput(prompt: String, base64Jpeg: String) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                val bytes = Base64.decode(base64Jpeg, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
            if (bmp == null) {
                _aiState.value = _aiState.value.copy(visionAnswer = "Could not decode image for Gemini Vision.")
                return@launch
            }
            val prefs = userPrefs.value
            _aiState.value = _aiState.value.copy(
                avatarState = AvatarState.VISION,
                coreState = JarvisCoreState.VISION,
                isAnalyzingVision = true,
                visionAnswer = ""
            )
            val sys = geminiRepo.buildSystemInstruction(
                personality = prefs.personality,
                language = prefs.language,
                subject = "Vision & OCR",
                speedMode = prefs.speedMode,
                masterPrompt = prefs.masterPrompt
            )
            val sb = StringBuilder()
            var err: String? = null
            geminiRepo.streamChat(
                systemInstruction = sys,
                history = emptyList(),
                userPrompt = prompt,
                imageBitmap = bmp,
                temperature = 0.4f,
                maxTokens = prefs.speedMode.maxTokens,
                apiKeys = prefs.geminiApiKeys,
                activeKeyIndex = prefs.activeApiKeyIndex,
                providerMode = prefs.aiProviderMode,
                onKeyRotated = { newIdx ->
                    viewModelScope.launch { prefsRepo.setActiveApiKeyIndex(newIdx) }
                }
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        sb.append(ev.textChunk)
                        _aiState.value = _aiState.value.copy(visionAnswer = sb.toString())
                    }
                    is AiStreamEvent.Completed -> _aiState.value = _aiState.value.copy(
                        lastLatencyMs = ev.latencyMs,
                        activeModelName = ev.modelUsed
                    )
                    is AiStreamEvent.Error -> err = ev.message
                }
            }
            val result = err?.let { "Vision Error: $it" } ?: sb.toString()
            _aiState.value = _aiState.value.copy(
                isAnalyzingVision = false,
                visionAnswer = result,
                avatarState = if (err != null) AvatarState.ERROR else AvatarState.IDLE,
                coreState = if (err != null) JarvisCoreState.ERROR else JarvisCoreState.IDLE
            )
            JarvisTaskNotifier.notifyAction(
                context = appContext,
                title = if (err != null) "Vision Error" else "Vision Scan Complete",
                message = result,
                copyText = if (err == null) result else null,
                isError = err != null
            )
            if (err == null) speakIfEnabled(result.take(500))
        }
    }

    fun summarizeBrowserPage(url: String, extractedText: String, instruction: String) {
        viewModelScope.launch {
            val prefs = userPrefs.value
            _aiState.value = _aiState.value.copy(
                avatarState = AvatarState.THINKING,
                coreState = JarvisCoreState.THINKING,
                isAnalyzingBrowser = true,
                browserSummary = ""
            )
            val sys = geminiRepo.buildSystemInstruction(
                personality = prefs.personality,
                language = prefs.language,
                subject = "Web Assistant",
                speedMode = prefs.speedMode,
                masterPrompt = prefs.masterPrompt
            )
            val sb = StringBuilder()
            var err: String? = null
            geminiRepo.streamChat(
                systemInstruction = sys,
                history = emptyList(),
                userPrompt = "$instruction\n\nURL: $url\nPage Text:\n${extractedText.take(5000)}",
                temperature = 0.45f,
                maxTokens = 1400,
                apiKeys = prefs.geminiApiKeys,
                activeKeyIndex = prefs.activeApiKeyIndex,
                providerMode = prefs.aiProviderMode,
                onKeyRotated = { newIdx ->
                    viewModelScope.launch { prefsRepo.setActiveApiKeyIndex(newIdx) }
                }
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        sb.append(ev.textChunk)
                        _aiState.value = _aiState.value.copy(browserSummary = sb.toString())
                    }
                    is AiStreamEvent.Completed -> _aiState.value = _aiState.value.copy(
                        lastLatencyMs = ev.latencyMs,
                        activeModelName = ev.modelUsed
                    )
                    is AiStreamEvent.Error -> err = ev.message
                }
            }
            val summaryOut = err?.let { "Browser AI Error: $it" } ?: sb.toString()
            _aiState.value = _aiState.value.copy(
                isAnalyzingBrowser = false,
                browserSummary = summaryOut,
                avatarState = if (err != null) AvatarState.ERROR else AvatarState.IDLE,
                coreState = if (err != null) JarvisCoreState.ERROR else JarvisCoreState.IDLE
            )
            JarvisTaskNotifier.notifyAction(
                context = appContext,
                title = if (err != null) "Web Summary Error" else "Web Summary Ready",
                message = summaryOut,
                copyText = if (err == null) summaryOut else null,
                isError = err != null
            )
        }
    }

    fun runAiCodingTask(taskLabel: String, code: String, language: StudioLanguage, prompt: String) {
        viewModelScope.launch {
            val prefs = userPrefs.value
            _aiState.value = _aiState.value.copy(
                avatarState = AvatarState.CODING,
                coreState = JarvisCoreState.CODING,
                isCodingAiBusy = true,
                codingAiResponse = ""
            )
            val sys = geminiRepo.buildSystemInstruction(
                personality = AssistantPersonality.CODING_MENTOR,
                language = prefs.language,
                subject = "Programming (${language.label})",
                speedMode = SpeedMode.FAST,
                masterPrompt = prefs.masterPrompt
            )
            val sb = StringBuilder()
            var err: String? = null
            geminiRepo.streamChat(
                systemInstruction = sys,
                history = emptyList(),
                userPrompt = "Task: $taskLabel (${language.label})\nInstruction: $prompt\n\nCode:\n```${language.extension}\n${code.take(6000)}\n```",
                temperature = 0.35f,
                maxTokens = 3200,
                apiKeys = prefs.geminiApiKeys,
                activeKeyIndex = prefs.activeApiKeyIndex,
                providerMode = prefs.aiProviderMode,
                onKeyRotated = { newIdx ->
                    viewModelScope.launch { prefsRepo.setActiveApiKeyIndex(newIdx) }
                }
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        sb.append(ev.textChunk)
                        _aiState.value = _aiState.value.copy(codingAiResponse = sb.toString())
                    }
                    is AiStreamEvent.Completed -> _aiState.value = _aiState.value.copy(
                        lastLatencyMs = ev.latencyMs,
                        activeModelName = ev.modelUsed
                    )
                    is AiStreamEvent.Error -> err = ev.message
                }
            }
            val finalCodeOut = err?.let { "Coding AI Error: $it" } ?: sb.toString()
            _aiState.value = _aiState.value.copy(
                isCodingAiBusy = false,
                codingAiResponse = finalCodeOut,
                avatarState = AvatarState.IDLE,
                coreState = JarvisCoreState.IDLE
            )
            if (taskLabel.equals("Auto-Fix & Apply", ignoreCase = true) && err == null) {
                val extracted = extractPrimaryCodeBlock(finalCodeOut)
                val activeId = codingController.selectedFileId.value
                if (activeId > 0L && extracted.isNotBlank()) {
                    codingController.updateFileContent(activeId, extracted, saveHistory = true)
                }
            }
            JarvisTaskNotifier.notifyAction(
                context = appContext,
                title = if (err != null) "Coding AI Error" else "Coding $taskLabel Done",
                message = finalCodeOut,
                copyText = if (err == null) extractPrimaryCodeBlock(finalCodeOut).ifBlank { finalCodeOut } else null,
                isError = err != null
            )
        }
    }

    private fun extractPrimaryCodeBlock(markdown: String): String {
        val m = Regex("```[a-zA-Z0-9_+-]*\\n([\\s\\S]*?)```").find(markdown)
        return m?.groupValues?.getOrNull(1)?.trim() ?: markdown.trim()
    }

    private suspend fun saveAssistantMessage(text: String, sessionId: Long, subject: String, model: String) {
        if (!userPrefs.value.saveChatHistory || userPrefs.value.privacyStrictMode) return
        withContext(Dispatchers.IO) {
            conversationDao.insert(
                ConversationMessageEntity(
                    sessionId = sessionId,
                    subject = subject,
                    role = "assistant",
                    content = text,
                    languageCode = userPrefs.value.language.id,
                    providerName = "Gemini AI",
                    modelName = model
                )
            )
        }
    }

    // Preference & Appearance Delegations
    fun setOnboardingCompleted(done: Boolean) = viewModelScope.launch { prefsRepo.setOnboardingCompleted(done) }
    fun setDarkTheme(isDark: Boolean) = viewModelScope.launch { prefsRepo.setDarkTheme(isDark) }
    fun setUserName(name: String) = viewModelScope.launch { prefsRepo.setUserName(name) }
    fun cycleSpeedMode() = viewModelScope.launch { prefsRepo.setSpeedMode(userPrefs.value.speedMode.next()) }
    fun setSpeedMode(mode: SpeedMode) = viewModelScope.launch { prefsRepo.setSpeedMode(mode) }
    fun setMasterPrompt(prompt: String) = viewModelScope.launch { prefsRepo.setMasterPrompt(prompt) }
    fun selectTheme(themeId: String, particleId: String?) = viewModelScope.launch { prefsRepo.setTheme(themeId, particleId) }
    fun setThemeScheduleMode(mode: ThemeScheduleMode) = viewModelScope.launch { prefsRepo.setThemeScheduleMode(mode) }
    fun saveCustomTheme(p: Long, s: Long, bg: Long, b: Float, g: Float) = viewModelScope.launch { prefsRepo.saveCustomTheme(p, s, bg, b, g) }
    fun updateParticleSettings(presetId: String?, enabled: Boolean?, q: ParticleQualityTier?, d: Float?, spd: Float?) =
        viewModelScope.launch { prefsRepo.setParticleSettings(presetId, enabled, q, d, spd) }
    fun setPersonality(p: AssistantPersonality) = viewModelScope.launch { prefsRepo.setPersonality(p) }
    fun setLanguage(l: AssistantLanguage) = viewModelScope.launch {
        val cur = userPrefs.value
        prefsRepo.setVoicePreferences(l, cur.voiceName, cur.voicePitch, cur.voiceSpeed, cur.voiceVolume, cur.externalTtsUrl)
    }
    fun updateVoiceSettings(l: AssistantLanguage, v: String, p: Float, s: Float, vol: Float, url: String) =
        viewModelScope.launch { prefsRepo.setVoicePreferences(l, v, p, s, vol, url) }
    fun updateAvatarAppearance(config: AvatarAppearanceConfig) = viewModelScope.launch { prefsRepo.setAvatarAppearance(config) }
    fun setVoiceResponsesEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setVoiceResponsesEnabled(enabled) }
    fun setConfirmSensitiveActions(enabled: Boolean) = viewModelScope.launch { prefsRepo.setConfirmSensitiveActions(enabled) }
    fun setSaveChatHistory(enabled: Boolean) = viewModelScope.launch { prefsRepo.setPrivacyAndBackground(saveHistory = enabled) }
    fun setStrictPrivacyMode(enabled: Boolean) = viewModelScope.launch { prefsRepo.setPrivacyAndBackground(strictMode = enabled) }
    fun clearChatMemory() = viewModelScope.launch(Dispatchers.IO) { conversationDao.clearAll() }
    fun clearUsageHistory() = viewModelScope.launch(Dispatchers.IO) { usageSessionDao.clearAll() }
    fun clearActionLogs() = viewModelScope.launch(Dispatchers.IO) { actionLogRepo.clear() }
    fun resetAllPreferences() = viewModelScope.launch { prefsRepo.resetAllPreferences() }

    fun buildMemoryExportJson(): String {
        val root = JSONObject()
        root.put("app", "JARVIS AI v2.3 Lite")
        root.put("exportedAt", System.currentTimeMillis())
        val msgs = JSONArray()
        chatMessages.value.forEach { m ->
            msgs.put(JSONObject().apply {
                put("sessionId", m.sessionId)
                put("subject", m.subject)
                put("role", m.role)
                put("content", m.content)
                put("timestamp", m.timestamp)
            })
        }
        root.put("messages", msgs)
        return root.toString(2)
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.value = _uiState.value.copy(pendingConfirmation = null)
        viewModelScope.launch { executeAndLog(pending.action.summary, pending.source, pending.action, false) }
    }

    fun dismissPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.value = _uiState.value.copy(pendingConfirmation = null)
        val cancelled = ExecutionOutcome(
            actionId = pending.action.actionId.name,
            title = "Action Cancelled",
            detail = "User cancelled sensitive action: ${pending.action.summary}.",
            verificationStatus = VerificationStatus.BLOCKED,
            spokenResponse = "Action cancelled."
        )
        viewModelScope.launch { recordAndPublishOutcome(pending.action.summary, pending.source, cancelled, false) }
    }

    fun executeManualAction(action: StructuredAction, label: String = action.summary) {
        if (action.requiresConfirmation) {
            _uiState.value = _uiState.value.copy(
                pendingConfirmation = PendingConfirmation(action, CommandSource.MANUAL, "Confirm Action", action.confirmationReason ?: action.summary)
            )
            return
        }
        viewModelScope.launch { executeAndLog(label, CommandSource.MANUAL, action, false) }
    }

    fun launchApp(app: InstalledAppInfo) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.launchPackage(app.packageName, app.appName) }
        recordAndPublishOutcome("Open ${app.appName}", CommandSource.MANUAL, out, false)
    }

    fun openAppSettings(app: InstalledAppInfo) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.openAppSettings(app.packageName) }
        recordAndPublishOutcome("App info: ${app.appName}", CommandSource.MANUAL, out, false)
    }

    fun setBrightnessPercent(percent: Int) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setBrightnessPercent(percent) }
        recordAndPublishOutcome("Brightness -> $percent%", CommandSource.MANUAL, out, false)
    }

    fun setAutoBrightness(enabled: Boolean) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setAutoBrightness(enabled) }
        recordAndPublishOutcome("Auto-brightness -> $enabled", CommandSource.MANUAL, out, false)
    }

    fun setScreenTimeout(ms: Int) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setScreenTimeout(ms) }
        recordAndPublishOutcome("Timeout -> ${ms / 1000}s", CommandSource.MANUAL, out, false)
    }

    fun setAutoRotation(enabled: Boolean) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setAutoRotation(enabled) }
        recordAndPublishOutcome("Auto-rotate -> $enabled", CommandSource.MANUAL, out, false)
    }

    fun setStreamVolume(stream: Int, value: Int) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setStreamVolume(stream, value) }
        recordAndPublishOutcome("Volume -> $value", CommandSource.MANUAL, out, false)
    }

    fun toggleFlashlight(enable: Boolean) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setFlashlight(enable) }
        recordAndPublishOutcome("Flashlight -> $enable", CommandSource.MANUAL, out, false)
    }

    fun requestToggleDnd(enable: Boolean) = executeManualAction(
        StructuredAction(
            AllowlistedActionId.SET_DND, ActionCategory.SETTINGS,
            mapOf("mode" to if (enable) "on" else "off"), true,
            "Confirm turning Do Not Disturb ${if (enable) "ON" else "OFF"}.",
            "Set Do Not Disturb ${if (enable) "ON" else "OFF"}"
        )
    )

    fun requestCall(target: String) = executeManualAction(
        StructuredAction(
            AllowlistedActionId.CALL_CONTACT, ActionCategory.COMMUNICATION,
            mapOf("target" to target), true,
            "Place phone call to $target?", "Call $target"
        )
    )

    fun prepareSms(phone: String, body: String) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.prepareSmsComposer(phone, body) }
        recordAndPublishOutcome("Prepare SMS -> $phone", CommandSource.MANUAL, out, false)
    }

    fun requestDirectSms(phone: String, body: String) = executeManualAction(
        StructuredAction(
            AllowlistedActionId.SEND_SMS, ActionCategory.COMMUNICATION,
            mapOf("phone" to phone, "body" to body), true,
            "Send SMS to $phone: \"$body\"?", "Send SMS to $phone"
        )
    )

    fun shareText(text: String) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.shareText(text) }
        recordAndPublishOutcome("Share text", CommandSource.MANUAL, out, false)
    }

    fun openSystemSettings(settingsAction: String) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.openSystemSettingsAction(settingsAction) }
        recordAndPublishOutcome("Open $settingsAction", CommandSource.MANUAL, out, false)
    }

    private suspend fun executeAndLog(commandText: String, source: CommandSource, action: StructuredAction, isSampleAi: Boolean) {
        val outcome = withContext(Dispatchers.Main) { controller.executeAction(action) }
        recordAndPublishOutcome(commandText, source, outcome, isSampleAi)
    }

    private suspend fun recordAndPublishOutcome(
        commandText: String,
        source: CommandSource,
        outcome: ExecutionOutcome,
        isSampleAi: Boolean
    ) {
        _uiState.value = _uiState.value.copy(lastOutcome = outcome)
        _aiState.value = _aiState.value.copy(
            avatarState = if (outcome.verificationStatus == VerificationStatus.VERIFIED) AvatarState.SUCCESS else AvatarState.IDLE,
            coreState = if (outcome.verificationStatus == VerificationStatus.VERIFIED) JarvisCoreState.SUCCESS else JarvisCoreState.IDLE
        )
        refreshSystemSnapshot()
        speakIfEnabled(outcome.spokenResponse)
        JarvisTaskNotifier.notifyAction(
            context = appContext,
            title = outcome.title,
            message = outcome.detail,
            isError = outcome.verificationStatus == VerificationStatus.FAILED || outcome.verificationStatus == VerificationStatus.BLOCKED
        )
        withContext(Dispatchers.IO) {
            actionLogRepo.record(
                ActionLogEntity(
                    source = source.name,
                    commandText = commandText,
                    actionId = outcome.actionId,
                    status = outcome.verificationStatus.name,
                    detail = outcome.detail,
                    verifiedValue = outcome.verifiedValue,
                    isSampleAi = isSampleAi
                )
            )
        }
    }

    private fun speakIfEnabled(text: String) {
        if (userPrefs.value.voiceResponsesEnabled) {
            val cleaned = SpeechCleaner.forSpeech(text)
            if (cleaned.isNotBlank()) {
                femaleVoiceManager.speak(cleaned)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        commitCurrentUsageSession()
        telemetryProvider.unregister()
        femaleVoiceManager.release()
    }
}
