package com.example.viewmodel

import android.app.Application
import android.media.AudioManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiCommandInterpreter
import com.example.ai.SampleAiCommandInterpreter
import com.example.controllers.AndroidDeviceController
import com.example.controllers.DeviceTelemetryProvider
import com.example.controllers.SpeechUiState
import com.example.controllers.VoiceSpeechManager
import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionLogRepository
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.model.ActionCategory
import com.example.model.AiInterpretationResult
import com.example.model.AllowlistedActionId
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
import com.example.services.JarvisAccessibilityService
import com.example.services.JarvisNotificationListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val telemetryProvider = DeviceTelemetryProvider(application)
    private val controller = AndroidDeviceController(application, telemetryProvider)
    private val aiInterpreter: AiCommandInterpreter = SampleAiCommandInterpreter()
    private val actionLogRepo = ActionLogRepository(
        JarvisDatabase.getInstance(application).actionLogDao()
    )
    private val prefsRepo = UserPreferencesRepository(application)

    private val speechManager = VoiceSpeechManager(application) { transcript ->
        _uiState.value = _uiState.value.copy(commandInput = transcript)
        submitCommand(transcript, CommandSource.VOICE)
    }

    private val _uiState = MutableStateFlow(JarvisDashboardState())
    val uiState: StateFlow<JarvisDashboardState> = _uiState.asStateFlow()

    val speechState: StateFlow<SpeechUiState> = speechManager.speechState

    val recentLogs: StateFlow<List<ActionLogEntity>> = actionLogRepo.recentActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userPrefs: StateFlow<JarvisUserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), JarvisUserPreferences())

    val capturedNotifications: StateFlow<List<CapturedNotification>> =
        JarvisNotificationListenerService.notifications

    val accessibilityConnected: StateFlow<Boolean> = JarvisAccessibilityService.isConnected
    val notificationListenerConnected: StateFlow<Boolean> = JarvisNotificationListenerService.isConnected

    init {
        refreshSystemSnapshot()
        loadInstalledApps()
        loadContacts()
        viewModelScope.launch {
            telemetryProvider.torchState.collect {
                refreshTelemetryOnly()
            }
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
            _uiState.value = _uiState.value.copy(
                telemetry = telemetry,
                permissions = perms
            )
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

    fun startVoiceListening() {
        speechManager.startListening()
    }

    fun stopVoiceListening() {
        speechManager.stopListening()
    }

    fun clearSpeechError() {
        speechManager.clearError()
    }

    fun submitCommand(
        rawCommand: String = _uiState.value.commandInput,
        source: CommandSource = CommandSource.TEXT
    ) {
        val text = rawCommand.trim()
        if (text.isBlank()) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isProcessingCommand = true)
            val aiResult = withContext(Dispatchers.Default) {
                aiInterpreter.interpretCommand(text)
            }
            _uiState.value = _uiState.value.copy(
                lastAiResult = aiResult,
                isProcessingCommand = false
            )

            val action = aiResult.action
            if (!aiResult.isAllowed || action == null) {
                val blockedOutcome = ExecutionOutcome(
                    actionId = aiResult.intentLabel,
                    title = if (aiResult.intentLabel == "BLOCKED_UNSAFE_REQUEST") {
                        "Blocked by Allowlist"
                    } else {
                        "Command Not Mapped"
                    },
                    detail = aiResult.blockReason ?: aiResult.spokenReply,
                    verificationStatus = if (aiResult.intentLabel == "BLOCKED_UNSAFE_REQUEST") {
                        VerificationStatus.BLOCKED
                    } else {
                        VerificationStatus.FAILED
                    },
                    spokenResponse = aiResult.spokenReply
                )
                recordAndPublishOutcome(text, source, blockedOutcome, isSampleAi = true)
                return@launch
            }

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
                speakIfEnabled(aiResult.spokenReply)
            } else {
                executeAndLog(text, source, action, isSampleAi = true)
            }
        }
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.value = _uiState.value.copy(pendingConfirmation = null)
        viewModelScope.launch {
            executeAndLog(pending.action.summary, pending.source, pending.action, isSampleAi = false)
        }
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
        viewModelScope.launch {
            recordAndPublishOutcome(pending.action.summary, pending.source, cancelled, isSampleAi = false)
        }
    }

    fun executeManualAction(action: StructuredAction, label: String = action.summary) {
        if (action.requiresConfirmation) {
            _uiState.value = _uiState.value.copy(
                pendingConfirmation = PendingConfirmation(
                    action = action,
                    source = CommandSource.MANUAL,
                    promptTitle = "Confirm Action",
                    promptDetail = action.confirmationReason ?: action.summary
                )
            )
            return
        }
        viewModelScope.launch {
            executeAndLog(label, CommandSource.MANUAL, action, isSampleAi = false)
        }
    }

    fun launchApp(app: InstalledAppInfo) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) {
                controller.launchPackage(app.packageName, app.appName)
            }
            recordAndPublishOutcome("Open ${app.appName}", CommandSource.MANUAL, outcome, false)
        }
    }

    fun openAppSettings(app: InstalledAppInfo) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) {
                controller.openAppSettings(app.packageName)
            }
            recordAndPublishOutcome("App info: ${app.appName}", CommandSource.MANUAL, outcome, false)
        }
    }

    fun setBrightnessPercent(percent: Int) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.setBrightnessPercent(percent) }
            recordAndPublishOutcome("Brightness -> $percent%", CommandSource.MANUAL, outcome, false)
        }
    }

    fun setAutoBrightness(enabled: Boolean) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.setAutoBrightness(enabled) }
            recordAndPublishOutcome("Auto-brightness -> $enabled", CommandSource.MANUAL, outcome, false)
        }
    }

    fun setScreenTimeout(timeoutMs: Int) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.setScreenTimeout(timeoutMs) }
            recordAndPublishOutcome("Screen timeout -> ${timeoutMs / 1000}s", CommandSource.MANUAL, outcome, false)
        }
    }

    fun setAutoRotation(enabled: Boolean) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.setAutoRotation(enabled) }
            recordAndPublishOutcome("Auto-rotate -> $enabled", CommandSource.MANUAL, outcome, false)
        }
    }

    fun setStreamVolume(streamType: Int, value: Int) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.setStreamVolume(streamType, value) }
            recordAndPublishOutcome("Volume channel -> $value", CommandSource.MANUAL, outcome, false)
        }
    }

    fun toggleFlashlight(enable: Boolean) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.setFlashlight(enable) }
            recordAndPublishOutcome("Flashlight -> $enable", CommandSource.MANUAL, outcome, false)
        }
    }

    fun requestToggleDnd(enable: Boolean) {
        executeManualAction(
            StructuredAction(
                actionId = AllowlistedActionId.SET_DND,
                category = ActionCategory.SETTINGS,
                parameters = mapOf("mode" to if (enable) "on" else "off"),
                requiresConfirmation = true,
                confirmationReason = "Confirm turning Do Not Disturb ${if (enable) "ON" else "OFF"}.",
                summary = "Set Do Not Disturb ${if (enable) "ON" else "OFF"}"
            ),
            label = "Do Not Disturb -> $enable"
        )
    }

    fun requestCall(targetNameOrNumber: String) {
        executeManualAction(
            StructuredAction(
                actionId = AllowlistedActionId.CALL_CONTACT,
                category = ActionCategory.COMMUNICATION,
                parameters = mapOf("target" to targetNameOrNumber),
                requiresConfirmation = true,
                confirmationReason = "Place phone call to $targetNameOrNumber?",
                summary = "Call $targetNameOrNumber"
            ),
            label = "Call $targetNameOrNumber"
        )
    }

    fun prepareSms(phone: String, body: String) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.prepareSmsComposer(phone, body) }
            recordAndPublishOutcome("Prepare SMS to $phone", CommandSource.MANUAL, outcome, false)
        }
    }

    fun requestDirectSms(phone: String, body: String) {
        executeManualAction(
            StructuredAction(
                actionId = AllowlistedActionId.SEND_SMS,
                category = ActionCategory.COMMUNICATION,
                parameters = mapOf("phone" to phone, "body" to body),
                requiresConfirmation = true,
                confirmationReason = "Send SMS to $phone: \"$body\"?",
                summary = "Send SMS to $phone"
            ),
            label = "Send SMS to $phone"
        )
    }

    fun shareText(text: String) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.shareText(text) }
            recordAndPublishOutcome("Share text", CommandSource.MANUAL, outcome, false)
        }
    }

    fun performAccessibilityGlobalAction(kind: String) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.performAccessibilityAction(kind) }
            recordAndPublishOutcome("Accessibility $kind", CommandSource.MANUAL, outcome, false)
        }
    }

    fun openSystemSettings(settingsAction: String) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Main) { controller.openSystemSettingsAction(settingsAction) }
            recordAndPublishOutcome("Open $settingsAction", CommandSource.MANUAL, outcome, false)
        }
    }

    fun setVoiceResponsesEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setVoiceResponsesEnabled(enabled) }
    }

    fun setConfirmSensitiveActions(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setConfirmSensitiveActions(enabled) }
    }

    fun clearActionLogs() {
        viewModelScope.launch(Dispatchers.IO) { actionLogRepo.clear() }
    }

    private suspend fun executeAndLog(
        commandText: String,
        source: CommandSource,
        action: StructuredAction,
        isSampleAi: Boolean
    ) {
        val outcome = withContext(Dispatchers.Main) {
            controller.executeAction(action)
        }
        recordAndPublishOutcome(commandText, source, outcome, isSampleAi)
    }

    private suspend fun recordAndPublishOutcome(
        commandText: String,
        source: CommandSource,
        outcome: ExecutionOutcome,
        isSampleAi: Boolean
    ) {
        _uiState.value = _uiState.value.copy(lastOutcome = outcome)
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
            speechManager.speak(text)
        }
    }

    override fun onCleared() {
        super.onCleared()
        telemetryProvider.unregister()
        speechManager.release()
    }
}
