package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.ai.AiCommandInterpreter
import com.example.ai.AutomationStepSpec
import com.example.ai.GeminiAiRepository
import com.example.ai.JarvisAiDirectiveParser
import com.example.ai.MemoryAndGreetingEngine
import com.example.ai.ProactiveGreeting
import com.example.ai.SampleAiCommandInterpreter
import com.example.ai.SpeechCleaner
import com.example.ai.SpeedMode
import com.example.coding.CodingStudioController
import com.example.controllers.AndroidDeviceController
import com.example.controllers.DeviceTelemetryProvider
import com.example.controllers.JarvisBackgroundCoordinator
import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionLogRepository
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisMemoryEntity
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.ReminderEntity
import com.example.data.local.UserPreferencesRepository
import com.example.model.AccentPreset
import com.example.model.ActionCategory
import com.example.model.AiInterpretationResult
import com.example.model.AiOrbState
import com.example.model.AllowlistedActionId
import com.example.model.AnimationQuality
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.model.CapturedNotification
import com.example.model.CommandSource
import com.example.model.ContactItem
import com.example.model.DeviceTelemetry
import com.example.model.ExecutionOutcome
import com.example.model.InstalledAppInfo
import com.example.model.JarvisToolId
import com.example.model.PendingConfirmation
import com.example.model.PermissionStatusItem
import com.example.model.SensitiveConfirmationCategory
import com.example.model.StructuredAction
import com.example.model.ThemeMode
import com.example.model.VerificationStatus
import com.example.services.FloatingOverlayState
import com.example.services.JarvisFloatingOverlayService
import com.example.services.JarvisNotificationListenerService
import com.example.services.JarvisTaskNotifier
import com.example.services.JarvisVoiceForegroundService
import com.example.services.ReminderScheduler
import com.example.services.VoiceForegroundServiceState
import com.example.voice.ChatInputMicState
import com.example.voice.ChatInputVoiceHelper
import com.example.voice.FemaleVoiceManager
import com.example.voice.FemaleVoiceUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class DeviceHubState(
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val permissions: List<PermissionStatusItem> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val appSearchQuery: String = "",
    val contacts: List<ContactItem> = emptyList(),
    val contactSearchQuery: String = "",
    val lastAiResult: AiInterpretationResult? = null,
    val lastOutcome: ExecutionOutcome? = null,
    val pendingConfirmation: PendingConfirmation? = null
)

class JarvisViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val appContext = application
    private val db = JarvisDatabase.getInstance(application)
    private val telemetryProvider = DeviceTelemetryProvider(application)
    private val controller = AndroidDeviceController(application, telemetryProvider)
    private val localInterpreter: AiCommandInterpreter = SampleAiCommandInterpreter()
    private val aiRepo = GeminiAiRepository(application)
    private val backgroundCoordinator = JarvisBackgroundCoordinator(application, aiRepo)
    private val actionLogRepo = ActionLogRepository(db.actionLogDao())
    private val prefsRepo = UserPreferencesRepository(application)

    @Volatile
    private var appInForeground: Boolean = true

    @Volatile
    private var pendingFloatingOverlayAfterPermission: Boolean = false

    private val _permissionOnboardingCompleted = MutableStateFlow(prefsRepo.isPermissionOnboardingCompleted())
    val permissionOnboardingCompleted: StateFlow<Boolean> = _permissionOnboardingCompleted.asStateFlow()

    private val _fileAccessAcknowledged = MutableStateFlow(prefsRepo.isFileAccessAcknowledged())
    val fileAccessAcknowledged: StateFlow<Boolean> = _fileAccessAcknowledged.asStateFlow()

    private val _needsAccessibilitySetupBanner = MutableStateFlow(false)
    val needsAccessibilitySetupBanner: StateFlow<Boolean> = _needsAccessibilitySetupBanner.asStateFlow()

    private var automationJob: Job? = null

    val userPrefs: StateFlow<JarvisUserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, JarvisUserPreferences())

    val codingController = CodingStudioController(db.codingProjectDao(), viewModelScope)

    val modelManager = ModelManagerController(
        prefsRepo = prefsRepo,
        aiRepo = aiRepo,
        scope = viewModelScope,
        currentPrefs = { userPrefs.value }
    )

    private val femaleVoiceManager = FemaleVoiceManager(application) { transcript ->
        handleUnifiedUserInput(transcript, CommandSource.VOICE)
    }

    // Completely separate mic pipeline strictly for Chat composer — never triggers Voice Orb or Voice route
    private val chatInputVoiceHelper = ChatInputVoiceHelper(application) { transcript ->
        updateChatDraft("")
        handleUnifiedUserInput(transcript, CommandSource.TEXT)
    }

    val chatMicState: StateFlow<ChatInputMicState> = chatInputVoiceHelper.state
    val automationRunning: StateFlow<Boolean> = backgroundCoordinator.automationRunning

    private val _greetingSeed = MutableStateFlow((System.currentTimeMillis() / 1000L).toInt())

    val chatController = ChatSessionController(
        dao = db.conversationDao(),
        aiRepo = aiRepo,
        prefsRepo = prefsRepo,
        modelManager = modelManager,
        codingController = codingController,
        scope = viewModelScope,
        currentPrefs = { userPrefs.value },
        isAppInForeground = { appInForeground },
        onActiveSessionChanged = { sid -> savedStateHandle[KEY_ACTIVE_SESSION_ID] = sid },
        onSpeakReply = { text -> speakIfEnabled(text) },
        onBackgroundReply = { sessionId, title, replyText, isError ->
            JarvisTaskNotifier.notifyBackgroundReply(
                context = appContext,
                sessionId = sessionId,
                title = title,
                replyText = replyText,
                isError = isError
            )
        },
        initialSessionId = savedStateHandle.get<Long>(KEY_ACTIVE_SESSION_ID),
        onExecuteAiDirectives = { directives -> executeAiDirectives(directives) },
        memoryDao = db.memoryDao(),
        onNewEmptySessionCreated = { _greetingSeed.value = _greetingSeed.value + 1 }
    )

    val memories: StateFlow<List<JarvisMemoryEntity>> = db.memoryDao().observeMemories()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val proactiveGreeting: StateFlow<ProactiveGreeting> = combine(
        userPrefs,
        chatController.sessions,
        memories,
        _greetingSeed
    ) { prefs, sessions, mems, seed ->
        MemoryAndGreetingEngine.generateProactiveGreeting(
            userName = prefs.userName,
            language = prefs.language,
            recentSessions = sessions,
            memories = mems,
            seed = seed
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        MemoryAndGreetingEngine.generateProactiveGreeting(
            userName = "",
            language = AssistantLanguage.AUTO,
            recentSessions = emptyList(),
            memories = emptyList()
        )
    )

    val chatDraft: StateFlow<String> = savedStateHandle.getStateFlow(KEY_CHAT_DRAFT, "")

    private val _openChatSignal = MutableStateFlow(0L)
    val openChatSignal: StateFlow<Long> = _openChatSignal.asStateFlow()

    val reminders: StateFlow<List<ReminderEntity>> = db.reminderDao().observeReminders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _deviceState = MutableStateFlow(DeviceHubState())
    val deviceState: StateFlow<DeviceHubState> = _deviceState.asStateFlow()

    val voiceState: StateFlow<FemaleVoiceUiState> = femaleVoiceManager.state
    val fgVoiceServiceState: StateFlow<VoiceForegroundServiceState> = JarvisVoiceForegroundService.serviceState
    val overlayState: StateFlow<FloatingOverlayState> = JarvisFloatingOverlayService.overlayState
    val capturedNotifications: StateFlow<List<CapturedNotification>> = JarvisNotificationListenerService.notifications
    val recentLogs: StateFlow<List<ActionLogEntity>> = actionLogRepo.recentActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val orbState: StateFlow<AiOrbState> = combine(voiceState, chatController.state) { v, c ->
        when {
            v.isListening -> AiOrbState.LISTENING
            v.isSpeaking -> AiOrbState.SPEAKING
            c.isConnecting -> AiOrbState.CONNECTING
            c.isStreaming || c.isAnalyzingVision || c.isAnalyzingBrowser || c.isCodingBusy -> AiOrbState.THINKING
            c.lastError != null || v.errorMessage != null -> AiOrbState.ERROR
            else -> AiOrbState.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiOrbState.IDLE)

    val liveAudioLevel: StateFlow<Float> = combine(voiceState, orbState) { v, orb ->
        when (orb) {
            AiOrbState.LISTENING -> v.rmsLevel
            AiOrbState.SPEAKING -> v.liveAudioAmplitude
            else -> 0f
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0f)

    init {
        refreshSystemSnapshot()

        viewModelScope.launch {
            telemetryProvider.torchState.collect { refreshTelemetryOnly() }
        }
        viewModelScope.launch {
            combine(userPrefs, modelManager.state) { prefs, modState ->
                prefs to modState
            }.collect { (prefs, modState) ->
                femaleVoiceManager.setVoiceSettings(
                    language = prefs.language,
                    voiceName = prefs.voiceName,
                    pitch = prefs.voicePitch,
                    speed = prefs.voiceSpeed,
                    volume = prefs.voiceVolume,
                    externalProviderUrl = prefs.externalTtsUrl
                )
                val geminiKeys = modState.credentials
                    .filter { it.enabled && it.apiKey.isNotBlank() }
                    .map { it.apiKey }
                val ttsSlugs = modState.discoveredTtsModels.map { it.slug }
                femaleVoiceManager.setGeminiVoiceConfig(
                    apiKeys = geminiKeys,
                    ttsModelSlugs = ttsSlugs,
                    enabled = prefs.aiNaturalVoiceEnabled,
                    personaName = prefs.geminiVoicePersona
                )
            }
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        val wasBg = !appInForeground
        appInForeground = inForeground
        if (inForeground) {
            if (wasBg) _greetingSeed.value = _greetingSeed.value + 1
            refreshSystemSnapshot()
            if (pendingFloatingOverlayAfterPermission && Settings.canDrawOverlays(appContext)) {
                pendingFloatingOverlayAfterPermission = false
                JarvisFloatingOverlayService.startOverlay(appContext)
            }
        }
    }

    fun refreshProactiveGreeting() {
        _greetingSeed.value = _greetingSeed.value + 1
    }

    fun addMemory(content: String, category: String = "fact") {
        val clean = content.trim()
        if (clean.length < 3) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = db.memoryDao().getMemoriesSnapshot(100)
            if (!MemoryAndGreetingEngine.isDuplicateMemory(existing, clean)) {
                db.memoryDao().insert(
                    JarvisMemoryEntity(
                        category = category,
                        content = clean,
                        sourceSessionId = chatController.state.value.activeSessionId
                    )
                )
            }
        }
    }

    fun deleteMemory(memoryId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.memoryDao().deleteById(memoryId)
        }
    }

    fun clearMemories() {
        viewModelScope.launch(Dispatchers.IO) {
            db.memoryDao().clearAll()
        }
    }

    fun updateChatDraft(draft: String) {
        savedStateHandle[KEY_CHAT_DRAFT] = draft
    }

    fun openConversationFromNotification(sessionId: Long) {
        if (sessionId > 0L) {
            chatController.openSessionById(sessionId)
        }
        _openChatSignal.value = System.currentTimeMillis()
    }

    fun scheduleReminder(title: String, message: String, delayMinutes: Int) {
        val safeMinutes = delayMinutes.coerceIn(1, 10_080)
        val triggerAt = System.currentTimeMillis() + safeMinutes * 60_000L
        viewModelScope.launch(Dispatchers.IO) {
            ReminderScheduler.scheduleNewReminder(
                context = appContext,
                title = title,
                message = message,
                triggerAtMs = triggerAt,
                sessionId = chatController.state.value.activeSessionId
            )
        }
    }

    fun scheduleReminderAt(title: String, message: String, triggerAtMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            ReminderScheduler.scheduleNewReminder(
                context = appContext,
                title = title,
                message = message,
                triggerAtMs = triggerAtMs,
                sessionId = chatController.state.value.activeSessionId
            )
        }
    }

    fun deleteReminder(reminderId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            ReminderScheduler.cancelReminder(appContext, reminderId)
        }
    }

    fun completePermissionOnboarding() {
        prefsRepo.setPermissionOnboardingCompleted(true)
        _permissionOnboardingCompleted.value = true
    }

    fun acknowledgeFileAccess() {
        prefsRepo.setFileAccessAcknowledged(true)
        _fileAccessAcknowledged.value = true
        refreshSystemSnapshot()
    }

    fun dismissAccessibilitySetupBanner() {
        _needsAccessibilitySetupBanner.value = false
    }

    fun stopOnScreenAutomation() {
        backgroundCoordinator.stopAutomation()
        automationJob?.cancel()
        automationJob = null
    }

    fun removeKeyAndClearAll() {
        modelManager.removeKeyAndClearAll {
            updateChatDraft("")
            chatController.clearAllChatsSync()
        }
    }

    fun refreshSystemSnapshot() {
        viewModelScope.launch(Dispatchers.IO) {
            val telemetry = telemetryProvider.readTelemetry()
            val perms = telemetryProvider.readPermissionMatrix()
            if (telemetry.notificationListenerEnabled) {
                JarvisNotificationListenerService.requestRefresh()
            }
            _deviceState.value = _deviceState.value.copy(telemetry = telemetry, permissions = perms)
        }
    }

    private fun refreshTelemetryOnly() {
        viewModelScope.launch(Dispatchers.IO) {
            val telemetry = telemetryProvider.readTelemetry()
            _deviceState.value = _deviceState.value.copy(telemetry = telemetry)
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _deviceState.value = _deviceState.value.copy(isLoadingApps = true)
            val apps = withContext(Dispatchers.IO) { controller.loadInstalledApps() }
            _deviceState.value = _deviceState.value.copy(installedApps = apps, isLoadingApps = false)
        }
    }

    fun updateAppSearchQuery(query: String) {
        _deviceState.value = _deviceState.value.copy(appSearchQuery = query)
    }

    fun loadContacts(query: String = _deviceState.value.contactSearchQuery) {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { controller.loadContacts(query) }
            _deviceState.value = _deviceState.value.copy(contacts = items)
        }
    }

    fun updateContactSearchQuery(query: String) {
        _deviceState.value = _deviceState.value.copy(contactSearchQuery = query)
        loadContacts(query)
    }

    // Voice delegations
    fun startVoiceListening() = femaleVoiceManager.startListening()
    fun stopVoiceListening() = femaleVoiceManager.stopListening()
    fun toggleVoiceListening() {
        if (voiceState.value.isListening) stopVoiceListening() else startVoiceListening()
    }
    fun setContinuousVoiceMode(enabled: Boolean) = femaleVoiceManager.setContinuousMode(enabled)
    fun toggleVoiceMute() = femaleVoiceManager.toggleMute()
    fun pauseSpeech() = femaleVoiceManager.pauseSpeech()
    fun resumeSpeech() = femaleVoiceManager.resumeSpeech()
    fun stopSpeech() = femaleVoiceManager.stopSpeech()
    fun replaySpeech() = femaleVoiceManager.replayLastSpeech()
    fun previewVoice() = femaleVoiceManager.previewSelectedVoice()
    fun refreshVoices() = femaleVoiceManager.refreshVoices()
    fun clearVoiceError() = femaleVoiceManager.clearError()
    fun openInstallTtsVoiceData(): Boolean = femaleVoiceManager.openInstallVoiceData()
    fun openTtsEngineSettings(): Boolean = femaleVoiceManager.openTtsEngineSettings()
    fun speakCleanText(text: String) {
        val cleaned = SpeechCleaner.forSpeech(text)
        if (cleaned.isNotBlank()) femaleVoiceManager.speak(cleaned, interrupt = true)
    }
    fun greetOnOrbTap() {
        val name = userPrefs.value.userName
        val msg = when (userPrefs.value.language) {
            AssistantLanguage.BENGALI -> "নমস্কার $name, আমি জার্ভিস। বলুন, কীভাবে সাহায্য করতে পারি?"
            AssistantLanguage.HINDI -> "नमस्ते $name, मैं जार्विस हूँ। बताइए, मैं आपकी क्या मदद कर सकती हूँ?"
            else -> "Hello $name. I am JARVIS. How can I help you today?"
        }
        speakIfEnabled(msg)
    }

    fun startForegroundVoiceService() = JarvisVoiceForegroundService.startService(appContext)
    fun stopForegroundVoiceService() = JarvisVoiceForegroundService.stopService(appContext)

    // Dedicated Chat-input Mic controls (isolated from Voice-mode Orb)
    fun startChatMic() {
        val p = userPrefs.value
        chatInputVoiceHelper.startListening(
            language = p.language,
            phoneticBanglaEnabled = p.phoneticBanglaModeEnabled,
            autoVoiceSpeechEnabled = p.autoVoiceSpeechEnabled
        )
    }

    fun stopChatMic() = chatInputVoiceHelper.stopListening()

    fun toggleChatMic() {
        if (chatMicState.value.isListening) stopChatMic() else startChatMic()
    }

    fun clearChatMicError() = chatInputVoiceHelper.clearError()

    fun openBatteryOptimizationExemption() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${appContext.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(intent) }
            .onFailure { runCatching { appContext.startActivity(fallback) } }
    }

    fun openExactPermissionSettings(permissionId: String) {
        val intent = when (permissionId) {
            "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${appContext.packageName}"))
            "write_settings" -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${appContext.packageName}"))
            "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "notification_listener" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "dnd_policy" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "post_notifications" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${appContext.packageName}"))
            }
            "battery_optimization" -> {
                openBatteryOptimizationExemption()
                return
            }
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${appContext.packageName}"))
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { appContext.startActivity(intent) }
    }

    fun toggleFloatingOverlay() {
        if (overlayState.value.isRunning) {
            pendingFloatingOverlayAfterPermission = false
            JarvisFloatingOverlayService.stopOverlay(appContext)
            return
        }
        if (!Settings.canDrawOverlays(appContext)) {
            pendingFloatingOverlayAfterPermission = true
            JarvisFloatingOverlayService.markPermissionRequired()
            openExactPermissionSettings("overlay")
            return
        }
        pendingFloatingOverlayAfterPermission = false
        JarvisFloatingOverlayService.startOverlay(appContext)
    }

    fun openAppInfoForRestrictedSettings() {
        viewModelScope.launch {
            val out = withContext(Dispatchers.Main) { controller.openOwnAppInfo() }
            recordOutcome("Unlock Restricted Settings", CommandSource.MANUAL, out)
        }
    }

    // Unified command/chat pipeline
    fun handleUnifiedUserInput(
        rawText: String,
        source: CommandSource = CommandSource.TEXT,
        imageBitmap: Bitmap? = null,
        attachmentLabel: String = "",
        attachmentTextContext: String = ""
    ) {
        val text = rawText.trim()
        if (text.isBlank() && imageBitmap == null && attachmentTextContext.isBlank()) return

        viewModelScope.launch {
            // Natural-language quick reminder extraction (e.g., "remind me in 5 minutes to call mom")
            if (imageBitmap == null && attachmentTextContext.isBlank() && text.isNotBlank()) {
                val reminderMatch = parseQuickReminder(text)
                if (reminderMatch != null) {
                    val (delayMs, taskTitle) = reminderMatch
                    val triggerAt = System.currentTimeMillis() + delayMs
                    withContext(Dispatchers.IO) {
                        ReminderScheduler.scheduleNewReminder(
                            context = appContext,
                            title = taskTitle,
                            message = taskTitle,
                            triggerAtMs = triggerAt,
                            sessionId = chatController.state.value.activeSessionId
                        )
                    }
                    val out = ExecutionOutcome(
                        actionId = "REMINDER",
                        title = "Reminder Scheduled",
                        detail = "I'll remind you: $taskTitle",
                        verificationStatus = VerificationStatus.VERIFIED,
                        spokenResponse = "Reminder set for $taskTitle."
                    )
                    recordOutcome(text, source, out)
                    return@launch
                }

                val localMatch = withContext(Dispatchers.Default) {
                    localInterpreter.interpretCommand(text)
                }
                if (localMatch.intentLabel == "BLOCKED_UNSAFE_REQUEST") {
                    val blocked = ExecutionOutcome(
                        actionId = "BLOCKED",
                        title = "Blocked by Safety Allowlist",
                        detail = localMatch.blockReason ?: localMatch.spokenReply,
                        verificationStatus = VerificationStatus.BLOCKED,
                        spokenResponse = localMatch.spokenReply
                    )
                    recordOutcome(text, source, blocked)
                    return@launch
                }
                val action = localMatch.action
                if (localMatch.isAllowed && action != null) {
                    val category = resolveSensitiveCategory(action)
                    val mustConfirm = action.requiresConfirmation && shouldConfirmCategory(category)
                    if (mustConfirm) {
                        _deviceState.value = _deviceState.value.copy(
                            pendingConfirmation = PendingConfirmation(
                                action = action,
                                source = source,
                                promptTitle = "Confirm ${category.label}",
                                promptDetail = action.confirmationReason ?: action.summary,
                                category = category
                            )
                        )
                        speakIfEnabled(localMatch.spokenReply)
                    } else {
                        val out = withContext(Dispatchers.Main) { controller.executeAction(action) }
                        recordOutcome(text, source, out)
                    }
                    return@launch
                }

                if (looksLikeOnScreenAutomationRequest(text)) {
                    val activeSid = chatController.state.value.activeSessionId
                    chatController.recordExternalUserTurn(text)
                    automationJob?.cancel()
                    automationJob = viewModelScope.launch {
                        val report = backgroundCoordinator.executePromptWithVisionContext(
                            rawCommand = text,
                            language = userPrefs.value.language,
                            includeScreenContext = true,
                            postNotification = !appInForeground,
                            persistSessionId = null,
                            isAppForeground = appInForeground
                        )
                        chatController.recordExternalAssistantTurn(
                            sessionId = activeSid,
                            fallbackTitle = text,
                            content = report.detail,
                            isError = report.isError
                        )
                        if (report.needsAccessibilitySetup) {
                            _needsAccessibilitySetupBanner.value = true
                        }
                        if (report.spokenReply.isNotBlank()) {
                            speakIfEnabled(report.spokenReply)
                        }
                    }
                    return@launch
                }
            }
            chatController.sendMessage(text, imageBitmap, attachmentLabel, attachmentTextContext)
        }
    }

    private fun resolveSensitiveCategory(action: StructuredAction): SensitiveConfirmationCategory {
        return when (action.actionId) {
            AllowlistedActionId.CALL_CONTACT -> SensitiveConfirmationCategory.CALLS
            AllowlistedActionId.PREPARE_SMS,
            AllowlistedActionId.SEND_SMS -> SensitiveConfirmationCategory.MESSAGES
            AllowlistedActionId.SHARE_TEXT -> SensitiveConfirmationCategory.SHARE_PERSONAL
            AllowlistedActionId.OPEN_APP_SETTINGS,
            AllowlistedActionId.SET_DND -> SensitiveConfirmationCategory.PERMISSIONS
            else -> SensitiveConfirmationCategory.GENERAL
        }
    }

    private fun shouldConfirmCategory(category: SensitiveConfirmationCategory): Boolean {
        val prefs = userPrefs.value
        return when (category) {
            SensitiveConfirmationCategory.MESSAGES -> prefs.confirmMessagesActions
            SensitiveConfirmationCategory.CALLS -> prefs.confirmCallActions
            SensitiveConfirmationCategory.PURCHASES -> prefs.confirmPurchaseActions
            SensitiveConfirmationCategory.DELETIONS -> prefs.confirmDeleteActions
            SensitiveConfirmationCategory.PERMISSIONS -> prefs.confirmPermissionActions
            SensitiveConfirmationCategory.SHARE_PERSONAL -> prefs.confirmPersonalShareActions
            SensitiveConfirmationCategory.GENERAL -> prefs.confirmSensitiveActions
        }
    }

    private fun executeAiDirectives(directives: List<AutomationStepSpec>) {
        if (directives.isEmpty()) return
        viewModelScope.launch {
            for (step in directives) {
                val action = JarvisAiDirectiveParser.toValidatedStructuredAction(step) ?: continue
                val category = resolveSensitiveCategory(action)
                if (action.requiresConfirmation && shouldConfirmCategory(category)) {
                    _deviceState.value = _deviceState.value.copy(
                        pendingConfirmation = PendingConfirmation(
                            action = action,
                            source = CommandSource.TEXT,
                            promptTitle = "Confirm ${category.label}",
                            promptDetail = action.confirmationReason ?: action.summary,
                            category = category
                        )
                    )
                    break
                } else {
                    val out = withContext(Dispatchers.Main) { controller.executeAction(action) }
                    _deviceState.value = _deviceState.value.copy(lastOutcome = out)
                    refreshSystemSnapshot()
                    withContext(Dispatchers.IO) {
                        actionLogRepo.record(
                            ActionLogEntity(
                                source = CommandSource.TEXT.name,
                                commandText = step.actionType,
                                actionId = out.actionId,
                                status = out.verificationStatus.name,
                                detail = out.detail,
                                verifiedValue = out.verifiedValue,
                                isSampleAi = false
                            )
                        )
                    }
                    if (out.verificationStatus == VerificationStatus.FAILED ||
                        out.verificationStatus == VerificationStatus.NEEDS_PERMISSION ||
                        out.verificationStatus == VerificationStatus.RESTRICTED_BY_OS
                    ) {
                        chatController.appendActionHistoryMessage(
                            title = out.title,
                            detail = out.detail,
                            isError = out.verificationStatus == VerificationStatus.FAILED
                        )
                    }
                }
            }
        }
    }

    private fun looksLikeOnScreenAutomationRequest(text: String): Boolean {
        val lower = text.lowercase()
        val uiVerbs = listOf(
            "scroll down", "scroll up", "click ", "tap ", "read screen",
            "read my screen", "press send", "insert text", "go back", "recent apps"
        )
        val hasMultiStepChain = ("open " in lower || "kholo" in lower) &&
            (" and " in lower || " then " in lower || " ar " in lower) &&
            ("search" in lower || "type" in lower || "write" in lower || "click" in lower || "send" in lower || "open" in lower || "kholo" in lower)
        return uiVerbs.any { it in lower } || hasMultiStepChain
    }

    private fun parseQuickReminder(raw: String): Pair<Long, String>? {
        val m = Regex(
            "^remind\\s+me\\s+in\\s+(\\d{1,3})\\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr)\\s*(?:to|about)?\\s*(.+)?$",
            RegexOption.IGNORE_CASE
        ).find(raw.trim()) ?: return null
        val amount = m.groupValues[1].toLongOrNull()?.coerceAtLeast(1L) ?: return null
        val unit = m.groupValues[2].lowercase()
        val task = m.groupValues[3].trim().ifBlank { "Jarvis Reminder" }
        val multiplier = when {
            unit.startsWith("sec") -> 1_000L
            unit.startsWith("min") -> 60_000L
            else -> 3_600_000L
        }
        return (amount * multiplier) to task
    }

    fun startToolChat(tool: JarvisToolId) {
        chatController.createNewSession(tool)
    }

    // Preferences & Theme
    fun setOnboardingCompleted(done: Boolean) = viewModelScope.launch { prefsRepo.setOnboardingCompleted(done) }
    fun setUserName(name: String) = viewModelScope.launch { prefsRepo.setUserName(name) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch { prefsRepo.setAccentPreset(preset) }
    fun setAnimationQuality(quality: AnimationQuality) = viewModelScope.launch { prefsRepo.setAnimationQuality(quality) }
    fun setLiteModeEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setLiteModeEnabled(enabled) }
    fun setCompactChatMode(compact: Boolean) = viewModelScope.launch { prefsRepo.setCompactChatMode(compact) }
    fun setSpeedMode(mode: SpeedMode) = viewModelScope.launch { prefsRepo.setSpeedMode(mode) }
    fun setMasterPrompt(prompt: String) = viewModelScope.launch { prefsRepo.setMasterPrompt(prompt) }
    fun setTemperatureAndMaxTokens(t: Float, max: Int) = viewModelScope.launch { prefsRepo.setTemperatureAndMaxTokens(t, max) }
    fun setPersonality(p: AssistantPersonality) = viewModelScope.launch { prefsRepo.setPersonality(p) }
    fun setLanguage(l: AssistantLanguage) = viewModelScope.launch {
        val c = userPrefs.value
        prefsRepo.setVoicePreferences(l, c.voiceName, c.voicePitch, c.voiceSpeed, c.voiceVolume, c.externalTtsUrl)
    }
    fun updateVoiceSettings(l: AssistantLanguage, v: String, p: Float, s: Float, vol: Float, url: String) =
        viewModelScope.launch { prefsRepo.setVoicePreferences(l, v, p, s, vol, url) }
    fun setAiNaturalVoice(enabled: Boolean, persona: String) =
        viewModelScope.launch { prefsRepo.setAiNaturalVoice(enabled, persona) }
    fun setVoiceResponsesEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setVoiceResponsesEnabled(enabled) }
    fun setConfirmSensitiveActions(enabled: Boolean) = viewModelScope.launch { prefsRepo.setConfirmSensitiveActions(enabled) }
    fun setAlwaysListenEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setAlwaysListenEnabled(enabled)
        if (enabled) {
            JarvisVoiceForegroundService.startService(appContext)
        } else {
            JarvisVoiceForegroundService.stopService(appContext, keepPref = true)
        }
    }
    fun setAutoVoiceSpeechEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoVoiceSpeechEnabled(enabled) }
    fun setPhoneticBanglaModeEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setPhoneticBanglaModeEnabled(enabled) }
    fun setActionConfirmationRules(
        messages: Boolean? = null,
        calls: Boolean? = null,
        purchases: Boolean? = null,
        deletions: Boolean? = null,
        permissions: Boolean? = null,
        personalShare: Boolean? = null
    ) = viewModelScope.launch {
        prefsRepo.setActionConfirmationRules(messages, calls, purchases, deletions, permissions, personalShare)
    }
    fun setSaveChatHistory(enabled: Boolean) = viewModelScope.launch { prefsRepo.setPrivacyAndBackground(saveHistory = enabled) }
    fun setStrictPrivacyMode(enabled: Boolean) = viewModelScope.launch { prefsRepo.setPrivacyAndBackground(strictMode = enabled) }
    fun clearActionLogs() = viewModelScope.launch(Dispatchers.IO) { actionLogRepo.clear() }
    fun resetAllPreferences() = viewModelScope.launch {
        prefsRepo.resetAllPreferences()
        removeKeyAndClearAll()
    }

    fun buildMemoryExportJson(): String {
        val root = JSONObject()
        root.put("app", "JARVIS 5")
        root.put("version", com.example.BuildConfig.VERSION_NAME)
        root.put("exportedAt", System.currentTimeMillis())
        val memArr = JSONArray()
        memories.value.forEach { mem ->
            memArr.put(JSONObject().apply {
                put("id", mem.id)
                put("category", mem.category)
                put("content", mem.content)
                put("sourceSessionId", mem.sourceSessionId)
                put("createdAtMs", mem.createdAtMs)
                put("updatedAtMs", mem.updatedAtMs)
            })
        }
        root.put("memories", memArr)
        val msgs = JSONArray()
        chatController.allMessages.value.forEach { m ->
            msgs.put(JSONObject().apply {
                put("sessionId", m.sessionId)
                put("subject", m.subject)
                put("role", m.role)
                put("content", m.content)
                put("model", m.modelName)
                put("timestamp", m.timestamp)
            })
        }
        root.put("messages", msgs)
        return root.toString(2)
    }

    // Device Actions
    fun confirmPendingAction() {
        val pending = _deviceState.value.pendingConfirmation ?: return
        _deviceState.value = _deviceState.value.copy(pendingConfirmation = null)
        viewModelScope.launch {
            val out = withContext(Dispatchers.Main) { controller.executeAction(pending.action) }
            recordOutcome(pending.action.summary, pending.source, out)
        }
    }

    fun dismissPendingAction() {
        val pending = _deviceState.value.pendingConfirmation ?: return
        _deviceState.value = _deviceState.value.copy(pendingConfirmation = null)
        val cancelled = ExecutionOutcome(
            actionId = pending.action.actionId.name,
            title = "Action Cancelled",
            detail = "Cancelled: ${pending.action.summary}.",
            verificationStatus = VerificationStatus.BLOCKED,
            spokenResponse = "Cancelled."
        )
        viewModelScope.launch { recordOutcome(pending.action.summary, pending.source, cancelled) }
    }

    fun executeManualAction(action: StructuredAction, label: String = action.summary) {
        if (action.requiresConfirmation) {
            _deviceState.value = _deviceState.value.copy(
                pendingConfirmation = PendingConfirmation(action, CommandSource.MANUAL, "Confirm Action", action.confirmationReason ?: action.summary)
            )
            return
        }
        viewModelScope.launch {
            val out = withContext(Dispatchers.Main) { controller.executeAction(action) }
            recordOutcome(label, CommandSource.MANUAL, out)
        }
    }

    fun launchApp(app: InstalledAppInfo) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.launchPackage(app.packageName, app.appName) }
        recordOutcome("Open ${app.appName}", CommandSource.MANUAL, out)
    }
    fun openAppSettings(app: InstalledAppInfo) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.openAppSettings(app.packageName) }
        recordOutcome("App info: ${app.appName}", CommandSource.MANUAL, out)
    }
    fun setBrightnessPercent(percent: Int) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setBrightnessPercent(percent) }
        recordOutcome("Brightness $percent%", CommandSource.MANUAL, out)
    }
    fun setAutoBrightness(enabled: Boolean) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setAutoBrightness(enabled) }
        recordOutcome("Auto-brightness", CommandSource.MANUAL, out)
    }
    fun setScreenTimeout(ms: Int) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setScreenTimeout(ms) }
        recordOutcome("Timeout ${ms / 1000}s", CommandSource.MANUAL, out)
    }
    fun setAutoRotation(enabled: Boolean) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setAutoRotation(enabled) }
        recordOutcome("Auto-rotate", CommandSource.MANUAL, out)
    }
    fun setStreamVolume(stream: Int, value: Int) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setStreamVolume(stream, value) }
        recordOutcome("Volume", CommandSource.MANUAL, out)
    }
    fun toggleFlashlight(enable: Boolean) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.setFlashlight(enable) }
        recordOutcome("Flashlight", CommandSource.MANUAL, out)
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
        recordOutcome("SMS $phone", CommandSource.MANUAL, out)
    }
    fun shareText(text: String) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.shareText(text) }
        recordOutcome("Share text", CommandSource.MANUAL, out)
    }
    fun openSystemSettings(settingsAction: String) = viewModelScope.launch {
        val out = withContext(Dispatchers.Main) { controller.openSystemSettingsAction(settingsAction) }
        recordOutcome("Settings $settingsAction", CommandSource.MANUAL, out)
    }

    private suspend fun recordOutcome(commandText: String, source: CommandSource, outcome: ExecutionOutcome) {
        _deviceState.value = _deviceState.value.copy(lastOutcome = outcome)
        if (outcome.verificationStatus == VerificationStatus.NEEDS_PERMISSION ||
            outcome.verificationStatus == VerificationStatus.RESTRICTED_BY_OS
        ) {
            if (outcome.fallbackSettingsAction == Settings.ACTION_ACCESSIBILITY_SETTINGS) {
                _needsAccessibilitySetupBanner.value = true
            }
        }
        refreshSystemSnapshot()
        speakIfEnabled(outcome.spokenResponse)
        val timestampLabel = java.text.SimpleDateFormat("MMM d, yyyy h:mm a", java.util.Locale.getDefault())
            .format(java.util.Date())
        chatController.appendActionHistoryMessage(
            title = "${outcome.title} ($timestampLabel)",
            detail = outcome.detail,
            isError = outcome.verificationStatus == VerificationStatus.FAILED ||
                outcome.verificationStatus == VerificationStatus.BLOCKED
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
                    isSampleAi = false
                )
            )
        }
    }

    private fun speakIfEnabled(text: String) {
        if (userPrefs.value.voiceResponsesEnabled) {
            val cleaned = SpeechCleaner.forSpeech(text)
            if (cleaned.isNotBlank()) {
                femaleVoiceManager.speak(
                    text = cleaned,
                    preferCloudAiVoice = userPrefs.value.autoVoiceSpeechEnabled
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        telemetryProvider.unregister()
        femaleVoiceManager.release()
        chatInputVoiceHelper.release()
    }

    companion object {
        private const val KEY_ACTIVE_SESSION_ID = "jarvis_active_session_id"
        private const val KEY_CHAT_DRAFT = "jarvis_chat_draft_text"
    }
}
