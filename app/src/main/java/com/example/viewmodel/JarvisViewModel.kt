package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiCommandInterpreter
import com.example.ai.AiProviderType
import com.example.ai.AiStreamEvent
import com.example.ai.ChatTurn
import com.example.ai.CloudAiBrain
import com.example.ai.KeyValidationResult
import com.example.ai.SampleAiCommandInterpreter
import com.example.coding.CodingStudioController
import com.example.coding.StudioLanguage
import com.example.controllers.AndroidDeviceController
import com.example.controllers.DeviceTelemetryProvider
import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionLogRepository
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisUserPreferences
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
import com.example.security.SecureApiKeyStore
import com.example.security.StoredApiKeySummary
import com.example.services.JarvisNotificationListenerService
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
    val isStreamingChat: Boolean = false,
    val streamingChatText: String = "",
    val visionAnswer: String = "",
    val isAnalyzingVision: Boolean = false,
    val browserSummary: String = "",
    val isAnalyzingBrowser: Boolean = false,
    val codingAiResponse: String = "",
    val isCodingAiBusy: Boolean = false,
    val geminiTestResult: KeyValidationResult? = null,
    val openRouterTestResult: KeyValidationResult? = null,
    val isTestingKey: Boolean = false,
    val lastLatencyMs: Long = 0L
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application
    private val db = JarvisDatabase.getInstance(application)
    private val telemetryProvider = DeviceTelemetryProvider(application)
    private val controller = AndroidDeviceController(application, telemetryProvider)
    private val localInterpreter: AiCommandInterpreter = SampleAiCommandInterpreter()
    private val cloudBrain = CloudAiBrain()
    private val keyStore = SecureApiKeyStore(application)
    private val actionLogRepo = ActionLogRepository(db.actionLogDao())
    private val conversationDao = db.conversationDao()
    private val prefsRepo = UserPreferencesRepository(application)

    val codingController = CodingStudioController(db.codingProjectDao(), viewModelScope)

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
    val capturedNotifications: StateFlow<List<CapturedNotification>> = JarvisNotificationListenerService.notifications

    val recentLogs: StateFlow<List<ActionLogEntity>> = actionLogRepo.recentActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chatMessages: StateFlow<List<ConversationMessageEntity>> = conversationDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userPrefs: StateFlow<JarvisUserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), JarvisUserPreferences())

    val apiKeySummary: StateFlow<StoredApiKeySummary> = keyStore.keySummary
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StoredApiKeySummary())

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
                        _rotatedThemeId.value = if (hr in 7..18) "arctic_ice" else "cyber_blue"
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

    fun activeModelDisplayLabel(): String {
        val p = userPrefs.value
        return when (p.aiProvider) {
            AiProviderType.GEMINI -> if (apiKeySummary.value.hasGeminiKey) p.geminiModelId else "Gemini (Key Needed)"
            AiProviderType.OPENROUTER -> if (apiKeySummary.value.hasOpenRouterKey) p.openRouterModelId else "OpenRouter (Key Needed)"
            AiProviderType.LOCAL_HYBRID -> "Local Hybrid Engine"
        }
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

    // Voice & Avatar triggers
    fun startVoiceListening() = femaleVoiceManager.startListening()
    fun stopVoiceListening() = femaleVoiceManager.stopListening()
    fun setContinuousVoiceMode(enabled: Boolean) = femaleVoiceManager.setContinuousMode(enabled)
    fun previewVoice() = femaleVoiceManager.previewSelectedVoice()
    fun pauseOrStopSpeech() = femaleVoiceManager.pauseOrStopSpeech()
    fun replaySpeech() = femaleVoiceManager.replayLastSpeech()
    fun refreshVoices() = femaleVoiceManager.refreshVoices()
    fun startForegroundVoiceService() = JarvisVoiceForegroundService.startService(appContext)
    fun stopForegroundVoiceService() = JarvisVoiceForegroundService.stopService(appContext)

    fun greetOnAvatarTap() {
        val msg = when (userPrefs.value.language) {
            AssistantLanguage.BENGALI -> "নমস্কার, আমি জার্ভিস। বলুন, কীভাবে সাহায্য করতে পারি?"
            AssistantLanguage.HINDI -> "नमस्ते, मैं जार्विस हूँ। बताइए, मैं आपकी क्या मदद कर सकती हूँ?"
            else -> "Hello. All systems nominal. How may I assist you?"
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

    // Unified command/chat pipeline: runs Android device action if matched, otherwise streams Cloud AI Brain
    fun handleUnifiedUserInput(
        rawText: String,
        source: CommandSource = CommandSource.TEXT
    ) {
        val text = rawText.trim()
        if (text.isBlank()) return
        _uiState.value = _uiState.value.copy(commandInput = "")

        viewModelScope.launch {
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

            // Otherwise route to AI Chat Brain
            sendChatMessage(text)
        }
    }

    fun sendChatMessage(prompt: String) {
        val text = prompt.trim()
        if (text.isBlank()) return

        viewModelScope.launch {
            val prefs = userPrefs.value
            if (prefs.saveChatHistory && !prefs.privacyStrictMode) {
                withContext(Dispatchers.IO) {
                    conversationDao.insert(
                        ConversationMessageEntity(
                            role = "user",
                            content = text,
                            languageCode = prefs.language.id,
                            providerName = prefs.aiProvider.label
                        )
                    )
                }
            }

            val (provider, apiKey, modelId) = resolveActiveCredentials()
            if (provider == AiProviderType.LOCAL_HYBRID || apiKey.isBlank()) {
                val fallbackReply = "Cloud AI key is not configured for ${prefs.aiProvider.label}. Open AI Models to enter your Gemini or OpenRouter key, or ask me Android device commands like 'turn on flashlight', 'set brightness to 70%', or 'open YouTube'."
                saveAssistantMessage(fallbackReply, "Local Hybrid", "local")
                speakIfEnabled(fallbackReply)
                return@launch
            }

            _aiState.value = _aiState.value.copy(
                avatarState = AvatarState.THINKING,
                coreState = JarvisCoreState.THINKING,
                isStreamingChat = true,
                streamingChatText = ""
            )

            val history = chatMessages.value.takeLast(12).map { ChatTurn(it.role, it.content) }
            val sysPrompt = cloudBrain.buildSystemInstruction(prefs.personality, prefs.language)
            val buffer = StringBuilder()
            var errorMsg: String? = null
            var latency = 0L

            cloudBrain.streamChat(
                provider = provider,
                apiKey = apiKey,
                modelId = modelId,
                systemInstruction = sysPrompt,
                history = history,
                userPrompt = text,
                temperature = prefs.aiTemperature,
                maxTokens = prefs.aiMaxTokens
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        buffer.append(ev.textChunk)
                        _aiState.value = _aiState.value.copy(streamingChatText = buffer.toString())
                    }
                    is AiStreamEvent.Completed -> {
                        latency = ev.latencyMs
                    }
                    is AiStreamEvent.Error -> {
                        errorMsg = ev.message
                    }
                }
            }

            val finalReply = errorMsg?.let { "AI Error: $it" } ?: buffer.toString().ifBlank { "No response received." }
            _aiState.value = _aiState.value.copy(
                isStreamingChat = false,
                streamingChatText = "",
                lastLatencyMs = if (latency > 0L) latency else _aiState.value.lastLatencyMs,
                avatarState = if (errorMsg != null) AvatarState.ERROR else AvatarState.IDLE,
                coreState = if (errorMsg != null) JarvisCoreState.ERROR else JarvisCoreState.IDLE
            )
            saveAssistantMessage(finalReply, provider.label, modelId)
            if (errorMsg == null) speakIfEnabled(finalReply.take(550))
        }
    }

    fun analyzeVisionInput(prompt: String, base64Jpeg: String) {
        viewModelScope.launch {
            val prefs = userPrefs.value
            val (provider, apiKey, modelId) = resolveActiveCredentials(vision = true)
            if (provider == AiProviderType.LOCAL_HYBRID || apiKey.isBlank()) {
                _aiState.value = _aiState.value.copy(
                    visionAnswer = "Please configure a Gemini or OpenRouter API key in AI Models to run Vision/OCR analysis."
                )
                return@launch
            }
            _aiState.value = _aiState.value.copy(
                avatarState = AvatarState.VISION,
                coreState = JarvisCoreState.VISION,
                isAnalyzingVision = true,
                visionAnswer = ""
            )
            val sys = cloudBrain.buildSystemInstruction(prefs.personality, prefs.language)
            val sb = StringBuilder()
            var err: String? = null
            cloudBrain.streamChat(
                provider = provider,
                apiKey = apiKey,
                modelId = modelId,
                systemInstruction = sys,
                history = emptyList(),
                userPrompt = prompt,
                imageBase64Jpeg = base64Jpeg,
                temperature = 0.4f,
                maxTokens = prefs.aiMaxTokens
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        sb.append(ev.textChunk)
                        _aiState.value = _aiState.value.copy(visionAnswer = sb.toString())
                    }
                    is AiStreamEvent.Completed -> _aiState.value = _aiState.value.copy(lastLatencyMs = ev.latencyMs)
                    is AiStreamEvent.Error -> err = ev.message
                }
            }
            val result = err?.let { "Vision Error: $it" } ?: sb.toString()
            _aiState.value = _aiState.value.copy(
                isAnalyzingVision = false,
                visionAnswer = result,
                avatarState = AvatarState.IDLE,
                coreState = JarvisCoreState.IDLE
            )
            if (err == null) speakIfEnabled(result.take(450))
        }
    }

    fun summarizeBrowserPage(url: String, extractedText: String, instruction: String) {
        viewModelScope.launch {
            val prefs = userPrefs.value
            val (provider, apiKey, modelId) = resolveActiveCredentials()
            if (provider == AiProviderType.LOCAL_HYBRID || apiKey.isBlank()) {
                _aiState.value = _aiState.value.copy(
                    browserSummary = "Offline preview (${extractedText.length} chars extracted from $url). Configure an AI key in AI Models for full AI summarization."
                )
                return@launch
            }
            _aiState.value = _aiState.value.copy(
                avatarState = AvatarState.THINKING,
                coreState = JarvisCoreState.THINKING,
                isAnalyzingBrowser = true,
                browserSummary = ""
            )
            val sys = cloudBrain.buildSystemInstruction(prefs.personality, prefs.language)
            val sb = StringBuilder()
            var err: String? = null
            cloudBrain.streamChat(
                provider = provider,
                apiKey = apiKey,
                modelId = modelId,
                systemInstruction = sys,
                history = emptyList(),
                userPrompt = "$instruction\n\nURL: $url\nPage Text:\n${extractedText.take(5000)}",
                temperature = 0.45f,
                maxTokens = 1024
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        sb.append(ev.textChunk)
                        _aiState.value = _aiState.value.copy(browserSummary = sb.toString())
                    }
                    is AiStreamEvent.Completed -> Unit
                    is AiStreamEvent.Error -> err = ev.message
                }
            }
            _aiState.value = _aiState.value.copy(
                isAnalyzingBrowser = false,
                browserSummary = err?.let { "Browser AI Error: $it" } ?: sb.toString(),
                avatarState = AvatarState.IDLE,
                coreState = JarvisCoreState.IDLE
            )
        }
    }

    fun runAiCodingTask(taskLabel: String, code: String, language: StudioLanguage, prompt: String) {
        viewModelScope.launch {
            val prefs = userPrefs.value
            val (provider, apiKey, modelId) = resolveActiveCredentials()
            if (provider == AiProviderType.LOCAL_HYBRID || apiKey.isBlank()) {
                _aiState.value = _aiState.value.copy(
                    codingAiResponse = "Configure a Gemini or OpenRouter API key in AI Models to use AI code generation/debugging."
                )
                return@launch
            }
            _aiState.value = _aiState.value.copy(
                avatarState = AvatarState.CODING,
                coreState = JarvisCoreState.CODING,
                isCodingAiBusy = true,
                codingAiResponse = ""
            )
            val sys = cloudBrain.buildSystemInstruction(AssistantPersonality.CODING_MENTOR, prefs.language)
            val sb = StringBuilder()
            var err: String? = null
            cloudBrain.streamChat(
                provider = provider,
                apiKey = apiKey,
                modelId = modelId,
                systemInstruction = sys,
                history = emptyList(),
                userPrompt = "Task: $taskLabel (${language.label})\nInstruction: $prompt\n\nCode:\n```${language.extension}\n${code.take(6000)}\n```",
                temperature = 0.35f,
                maxTokens = 2048
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Delta -> {
                        sb.append(ev.textChunk)
                        _aiState.value = _aiState.value.copy(codingAiResponse = sb.toString())
                    }
                    is AiStreamEvent.Completed -> Unit
                    is AiStreamEvent.Error -> err = ev.message
                }
            }
            _aiState.value = _aiState.value.copy(
                isCodingAiBusy = false,
                codingAiResponse = err?.let { "Coding AI Error: $it" } ?: sb.toString(),
                avatarState = AvatarState.IDLE,
                coreState = JarvisCoreState.IDLE
            )
        }
    }

    // API Key Management
    fun saveGeminiKey(key: String) = viewModelScope.launch { keyStore.saveGeminiKey(key) }
    fun saveOpenRouterKey(key: String) = viewModelScope.launch { keyStore.saveOpenRouterKey(key) }

    fun testGeminiKey(entered: String) {
        viewModelScope.launch {
            _aiState.value = _aiState.value.copy(isTestingKey = true)
            val keyToTest = entered.trim().ifBlank { keyStore.getGeminiKey() }
            val res = cloudBrain.testGeminiKey(keyToTest, userPrefs.value.geminiModelId)
            _aiState.value = _aiState.value.copy(
                isTestingKey = false,
                geminiTestResult = res,
                lastLatencyMs = if (res.isValid) res.latencyMs else _aiState.value.lastLatencyMs
            )
        }
    }

    fun testOpenRouterKey(entered: String) {
        viewModelScope.launch {
            _aiState.value = _aiState.value.copy(isTestingKey = true)
            val keyToTest = entered.trim().ifBlank { keyStore.getOpenRouterKey() }
            val res = cloudBrain.testOpenRouterKey(keyToTest)
            _aiState.value = _aiState.value.copy(
                isTestingKey = false,
                openRouterTestResult = res,
                lastLatencyMs = if (res.isValid) res.latencyMs else _aiState.value.lastLatencyMs
            )
        }
    }

    private suspend fun resolveActiveCredentials(vision: Boolean = false): Triple<AiProviderType, String, String> {
        val prefs = userPrefs.value
        return when (prefs.aiProvider) {
            AiProviderType.GEMINI -> Triple(
                AiProviderType.GEMINI,
                keyStore.getGeminiKey(),
                if (vision) prefs.geminiVisionModelId else prefs.geminiModelId
            )
            AiProviderType.OPENROUTER -> Triple(
                AiProviderType.OPENROUTER,
                keyStore.getOpenRouterKey(),
                if (vision) prefs.openRouterVisionModelId else prefs.openRouterModelId
            )
            AiProviderType.LOCAL_HYBRID -> Triple(AiProviderType.LOCAL_HYBRID, "", "local")
        }
    }

    private suspend fun saveAssistantMessage(text: String, provider: String, model: String) {
        if (!userPrefs.value.saveChatHistory || userPrefs.value.privacyStrictMode) return
        withContext(Dispatchers.IO) {
            conversationDao.insert(
                ConversationMessageEntity(
                    role = "assistant",
                    content = text,
                    languageCode = userPrefs.value.language.id,
                    providerName = provider,
                    modelName = model
                )
            )
        }
    }

    // Preference & Device Control Delegations (preserving v1 100%)
    fun setOnboardingCompleted(done: Boolean) = viewModelScope.launch { prefsRepo.setOnboardingCompleted(done) }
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
    fun updateAiConfig(p: AiProviderType, gm: String, gvm: String, orm: String, orvm: String, temp: Float, maxT: Int) =
        viewModelScope.launch { prefsRepo.setAiConfiguration(p, gm, gvm, orm, orvm, temp, maxT) }
    fun setVoiceResponsesEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setVoiceResponsesEnabled(enabled) }
    fun setConfirmSensitiveActions(enabled: Boolean) = viewModelScope.launch { prefsRepo.setConfirmSensitiveActions(enabled) }
    fun setSaveChatHistory(enabled: Boolean) = viewModelScope.launch { prefsRepo.setPrivacyAndBackground(saveHistory = enabled) }
    fun setStrictPrivacyMode(enabled: Boolean) = viewModelScope.launch { prefsRepo.setPrivacyAndBackground(strictMode = enabled) }
    fun clearChatMemory() = viewModelScope.launch(Dispatchers.IO) { conversationDao.clearAll() }
    fun clearActionLogs() = viewModelScope.launch(Dispatchers.IO) { actionLogRepo.clear() }
    fun wipeApiKeys() = viewModelScope.launch { keyStore.clearAllKeys() }
    fun resetAllPreferences() = viewModelScope.launch { prefsRepo.resetAllPreferences() }

    fun buildMemoryExportJson(): String {
        val root = JSONObject()
        root.put("app", "JARVIS AI v2.0 Ultimate")
        root.put("exportedAt", System.currentTimeMillis())
        val msgs = JSONArray()
        chatMessages.value.forEach { m ->
            msgs.put(JSONObject().apply {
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
            femaleVoiceManager.speak(text)
        }
    }

    override fun onCleared() {
        super.onCleared()
        telemetryProvider.unregister()
        femaleVoiceManager.release()
    }
}
