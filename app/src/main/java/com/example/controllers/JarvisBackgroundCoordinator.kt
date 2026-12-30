package com.example.controllers

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import com.example.ai.ActionAllowlistValidator
import com.example.ai.AiProviderType
import com.example.ai.AiStreamEvent
import com.example.ai.AndroidConnectivityProbe
import com.example.ai.AutomationStepSpec
import com.example.ai.DirectRestAttempt
import com.example.ai.GeminiAiRepository
import com.example.ai.JarvisAiDirectiveParser
import com.example.ai.MultiProviderAiClient
import com.example.ai.MultiStepAutomationPlan
import com.example.ai.PhoneticBanglaTransliterator
import com.example.ai.SampleAiCommandInterpreter
import com.example.ai.SpeechCleaner
import com.example.data.local.ActionLogEntity
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.model.ActionCategory
import com.example.model.AllowlistedActionId
import com.example.model.AssistantLanguage
import com.example.model.JarvisToolId
import com.example.model.StructuredAction
import com.example.model.VerificationStatus
import com.example.services.JarvisAccessibilityService
import com.example.services.JarvisTaskNotifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class BackgroundExecutionReport(
    val title: String,
    val detail: String,
    val spokenReply: String,
    val codeOutput: String = "",
    val isError: Boolean = false,
    val needsAccessibilitySetup: Boolean = false,
    val wasCancelled: Boolean = false,
    val stepLogs: List<String> = emptyList()
)

/**
 * Unified executor for background Vision + Voice + Coding Fix + Multi-step Accessibility Control.
 * Enforces protected-screen safety guards, cooperative cancellation, ConnectivityProbe validation,
 * and automatic Room history logging with date and time.
 */
class JarvisBackgroundCoordinator(
    private val context: Context,
    private val geminiRepo: GeminiAiRepository = GeminiAiRepository(context)
) {
    private val connectivityProbe = AndroidConnectivityProbe(context)
    private val telemetryProvider = DeviceTelemetryProvider(context, connectivityProbe)
    private val controller = AndroidDeviceController(context, telemetryProvider)
    private val localInterpreter = SampleAiCommandInterpreter()
    private val multiProviderClient = MultiProviderAiClient(connectivityProbe)
    private val prefsRepo = UserPreferencesRepository(context)
    private val db = JarvisDatabase.getInstance(context)

    private val stopRequested = AtomicBoolean(false)
    private val _automationRunning = MutableStateFlow(false)
    val automationRunning: StateFlow<Boolean> = _automationRunning.asStateFlow()

    fun stopAutomation() {
        stopRequested.set(true)
        _automationRunning.value = false
    }

    suspend fun executePromptWithVisionContext(
        rawCommand: String,
        language: AssistantLanguage = AssistantLanguage.AUTO,
        includeScreenContext: Boolean = true,
        imageBitmap: Bitmap? = null,
        postNotification: Boolean = false,
        persistSessionId: Long? = null,
        isAppForeground: Boolean = false
    ): BackgroundExecutionReport {
        stopRequested.set(false)
        _automationRunning.value = true

        try {
            val prefs = runCatching { prefsRepo.preferences.first() }.getOrNull()
            val phoneticEnabled = prefs?.phoneticBanglaModeEnabled == true
            val effectiveInput = if (phoneticEnabled && PhoneticBanglaTransliterator.containsLatinLetters(rawCommand)) {
                PhoneticBanglaTransliterator.transliterateBanglishToBangla(rawCommand)
            } else {
                rawCommand.trim()
            }

            val safety = ActionAllowlistValidator.validateRawInputSafety(
                effectiveInput.ifBlank { "Analyze screen" }
            )
            if (!safety.isAllowed) {
                return BackgroundExecutionReport(
                    title = "Restricted Safety Boundary",
                    detail = safety.reason ?: "Unsupported command.",
                    spokenReply = safety.reason ?: "That command cannot be executed.",
                    isError = true
                )
            }

            // Fast local Intent/device command path
            if (effectiveInput.isNotBlank() && imageBitmap == null && !looksLikeMultiStepOrScreenPrompt(effectiveInput)) {
                val local = localInterpreter.interpretCommand(effectiveInput)
                val action = local.action
                if (local.isAllowed && action != null && !action.requiresConfirmation) {
                    val out = executeControllerActionWithBgFallback(action, isAppForeground)
                    val report = BackgroundExecutionReport(
                        title = out.title,
                        detail = out.detail,
                        spokenReply = SpeechCleaner.forSpeech(out.spokenResponse),
                        isError = out.verificationStatus == VerificationStatus.FAILED ||
                            out.verificationStatus == VerificationStatus.BLOCKED,
                        needsAccessibilitySetup = out.verificationStatus == VerificationStatus.NEEDS_PERMISSION ||
                            out.verificationStatus == VerificationStatus.RESTRICTED_BY_OS,
                        stepLogs = listOf("${formatNow()}: ${out.title} — ${out.detail}")
                    )
                    maybePersistTurnAndLog(persistSessionId, rawCommand, report)
                    if (postNotification) {
                        JarvisTaskNotifier.notifyBackgroundReply(
                            context = context,
                            sessionId = persistSessionId ?: 0L,
                            title = report.title,
                            replyText = report.detail,
                            isError = report.isError
                        )
                    }
                    return report
                }
            }

            val accEnabled = JarvisAccessibilityService.isEnabled(context)
            val protectedGuard = if (includeScreenContext && accEnabled) {
                JarvisAccessibilityService.checkProtectedScreen(context)
            } else {
                null
            }
            if (protectedGuard?.isProtected == true) {
                val report = BackgroundExecutionReport(
                    title = "Protected Screen Guard",
                    detail = protectedGuard.reason,
                    spokenReply = protectedGuard.reason,
                    isError = true
                )
                maybePersistTurnAndLog(persistSessionId, rawCommand, report)
                return report
            }

            val screen = if (includeScreenContext && accEnabled) {
                JarvisAccessibilityService.collectVisibleScreenContext()
            } else {
                null
            }

            val cred = runCatching { prefsRepo.getPrimaryCredential() }.getOrNull()
            val apiKey = cred?.apiKey.orEmpty()
            val provider = cred?.providerType ?: AiProviderType.GEMINI_DIRECT
            val plan = if (provider == AiProviderType.GEMINI_DIRECT) {
                geminiRepo.planMultiStepAutomation(
                    apiKey = apiKey,
                    userCommand = effectiveInput.ifBlank { "Inspect screen, explain visible items, or help fix any issue." },
                    screenContext = screen?.visibleText.orEmpty(),
                    activePackage = screen?.activePackage.orEmpty(),
                    imageBitmap = imageBitmap,
                    language = language,
                    phoneticBanglaEnabled = phoneticEnabled
                )
            } else {
                val sb = StringBuilder()
                val models = multiProviderClient.discoverModels(provider, apiKey).chatModels
                val screenPrompt = buildString {
                    appendLine(effectiveInput.ifBlank { "Inspect screen and help answer clearly." })
                    if (!screen?.visibleText.isNullOrBlank()) {
                        appendLine("\nVisible Screen (${screen?.activePackage}):\n${screen?.visibleText?.take(3000)}")
                    }
                }
                val attempt = multiProviderClient.streamWithFastFallback(
                    provider = provider,
                    apiKey = apiKey,
                    models = models,
                    systemInstruction = "You are JARVIS, an intelligent phone & screen assistant.",
                    history = emptyList(),
                    userPrompt = screenPrompt,
                    imageBitmap = imageBitmap,
                    temperature = 0.4f,
                    maxTokens = 1400,
                    onDelta = { chunk -> sb.append(chunk) }
                )
                when (attempt) {
                    is DirectRestAttempt.Success -> if (sb.isBlank()) sb.append(attempt.fullText)
                    is DirectRestAttempt.Failure -> if (sb.isBlank()) sb.append(attempt.message)
                }
                MultiStepAutomationPlan(
                    steps = listOf(AutomationStepSpec("ANSWER_ONLY")),
                    spokenReply = sb.toString().ifBlank { "Completed." }
                )
            }

            val report = executeMultiStepPlan(
                steps = plan.steps,
                blockedSafetyNote = plan.blockedSafetyNote,
                spokenReply = plan.spokenReply,
                accEnabled = accEnabled,
                isAppForeground = isAppForeground
            )

            maybePersistTurnAndLog(persistSessionId, rawCommand, report)
            if (postNotification) {
                JarvisTaskNotifier.notifyBackgroundReply(
                    context = context,
                    sessionId = persistSessionId ?: 0L,
                    title = report.title,
                    replyText = report.detail,
                    isError = report.isError
                )
            }
            return report
        } finally {
            _automationRunning.value = false
        }
    }

    private suspend fun executeMultiStepPlan(
        steps: List<AutomationStepSpec>,
        blockedSafetyNote: String,
        spokenReply: String,
        accEnabled: Boolean,
        isAppForeground: Boolean
    ): BackgroundExecutionReport {
        if (steps.isEmpty()) {
            val detail = buildString {
                if (blockedSafetyNote.isNotBlank()) appendLine(blockedSafetyNote)
                append(spokenReply.ifBlank { "Completed." })
            }.trim()
            return BackgroundExecutionReport(
                title = if (blockedSafetyNote.isNotBlank()) "Partial Safety Response" else "Jarvis",
                detail = detail,
                spokenReply = detail,
                isError = false
            )
        }

        val logs = mutableListOf<String>()
        var lastCode = ""
        var needsAccSetup = false
        var blockedByProtectedScreen = false
        var wasCancelled = false

        for ((index, step) in steps.withIndex()) {
            if (stopRequested.get()) {
                wasCancelled = true
                logs += "${formatNow()}: Stopped by user at step ${index + 1}."
                break
            }

            val isUiStep = step.actionType.uppercase() in UI_ACCESSIBILITY_ACTIONS
            if (isUiStep && !accEnabled) {
                needsAccSetup = true
                logs += "${formatNow()}: Skipped '${step.actionType}' — Accessibility Helper is OFF."
                continue
            }
            if (isUiStep) {
                val guard = JarvisAccessibilityService.checkProtectedScreen(context)
                if (guard.isProtected) {
                    blockedByProtectedScreen = true
                    logs += "${formatNow()}: Stopped — ${guard.reason}"
                    break
                }
            }

            val stepReport = dispatchPlanStep(step, spokenReply, isAppForeground)
            logs += "${formatNow()}: ${stepReport.title} — ${stepReport.detail}"
            if (stepReport.codeOutput.isNotBlank()) {
                lastCode = stepReport.codeOutput
            }
            if (stepReport.needsAccessibilitySetup) {
                needsAccSetup = true
            }
            if (index < steps.lastIndex && !stopRequested.get()) {
                delay(420L)
            }
        }

        val summaryDetail = buildString {
            if (blockedSafetyNote.isNotBlank()) appendLine(blockedSafetyNote)
            if (wasCancelled) {
                appendLine("Automation stopped.")
            } else if (blockedByProtectedScreen) {
                appendLine("Stopped because a protected screen, password field, or system dialog appeared. Please complete that step manually.")
            } else if (needsAccSetup) {
                appendLine("On-screen taps or typing need the Accessibility Helper enabled; any app/system steps above ran directly.")
            }
            if (logs.isNotEmpty() && !(steps.size == 1 && steps.first().actionType == "ANSWER_ONLY")) {
                appendLine(logs.joinToString("\n"))
            }
            if (spokenReply.isNotBlank()) {
                append(spokenReply)
            }
        }.trim()

        val title = when {
            wasCancelled -> "Automation Stopped"
            blockedByProtectedScreen -> "Manual Step Required"
            needsAccSetup -> "Enable Accessibility for On-Screen Steps"
            steps.size > 1 -> "Completed ${steps.size} Steps"
            else -> "Jarvis"
        }

        return BackgroundExecutionReport(
            title = title,
            detail = summaryDetail.ifBlank { spokenReply.ifBlank { "Done." } },
            spokenReply = spokenReply.ifBlank { summaryDetail },
            codeOutput = lastCode,
            isError = blockedByProtectedScreen,
            needsAccessibilitySetup = needsAccSetup,
            wasCancelled = wasCancelled,
            stepLogs = logs
        )
    }

    private fun dispatchPlanStep(
        step: AutomationStepSpec,
        spokenReply: String,
        isAppForeground: Boolean
    ): BackgroundExecutionReport {
        val actionType = step.actionType.uppercase()
        val target = step.target
        val codeOrText = step.codeOrText

        val validatedAction = JarvisAiDirectiveParser.toValidatedStructuredAction(step)
        if (validatedAction != null) {
            val out = executeControllerActionWithBgFallback(validatedAction, isAppForeground)
            return BackgroundExecutionReport(
                title = out.title,
                detail = out.detail,
                spokenReply = spokenReply.ifBlank { out.spokenResponse },
                isError = out.verificationStatus == VerificationStatus.FAILED ||
                    out.verificationStatus == VerificationStatus.BLOCKED,
                needsAccessibilitySetup = out.verificationStatus == VerificationStatus.NEEDS_PERMISSION ||
                    out.verificationStatus == VerificationStatus.RESTRICTED_BY_OS
            )
        }

        return when (actionType) {
            "CLICK_TEXT" -> {
                val ok = JarvisAccessibilityService.clickNodeByText(target)
                BackgroundExecutionReport(
                    title = if (ok) "Tapped \"$target\"" else "Tap Unavailable",
                    detail = if (ok) "Clicked \"$target\" on active screen." else "Could not find clickable \"$target\".",
                    spokenReply = spokenReply,
                    isError = !ok
                )
            }
            "PRESS_SEND" -> {
                val ok = JarvisAccessibilityService.pressSendOrSubmit()
                BackgroundExecutionReport(
                    title = if (ok) "Triggered Send" else "Send Button Not Found",
                    detail = if (ok) "Clicked visible Send/Submit control." else "Could not locate Send button on screen.",
                    spokenReply = spokenReply,
                    isError = !ok
                )
            }
            "SCROLL_DOWN", "SCROLL_UP" -> {
                val ok = JarvisAccessibilityService.scrollScreen(forward = actionType == "SCROLL_DOWN")
                BackgroundExecutionReport(
                    if (ok) "Scrolled Screen" else "Scroll Unavailable",
                    if (ok) "Scrolled active screen." else "No scrollable view found on active screen.",
                    spokenReply
                )
            }
            "GO_BACK" -> {
                val out = controller.performAccessibilityAction("BACK")
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "READ_SCREEN" -> {
                val snap = JarvisAccessibilityService.collectVisibleScreenContext()
                BackgroundExecutionReport(
                    title = "Read Screen (${snap.activePackage})",
                    detail = snap.visibleText.take(1500).ifBlank { "No visible readable text found." },
                    spokenReply = spokenReply
                )
            }
            "FIX_CODE_ON_SCREEN", "INSERT_TEXT" -> {
                val payload = codeOrText.ifBlank { spokenReply }
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("JARVIS Output", payload))
                val inserted = if (JarvisAccessibilityService.isEnabled(context)) {
                    JarvisAccessibilityService.pasteOrInsertTextIntoFocusedEditor(context, payload)
                } else false

                val statusMsg = if (inserted) {
                    "Inserted into active editor (also copied to clipboard)."
                } else {
                    "Ready and copied to clipboard."
                }
                BackgroundExecutionReport(
                    title = if (inserted) "Inserted Text" else "Copied to Clipboard",
                    detail = statusMsg,
                    spokenReply = spokenReply,
                    codeOutput = payload
                )
            }
            else -> BackgroundExecutionReport(
                title = "Jarvis",
                detail = spokenReply.ifBlank { "Completed." },
                spokenReply = spokenReply,
                codeOutput = codeOrText
            )
        }
    }

    private fun executeControllerActionWithBgFallback(
        action: StructuredAction,
        isAppForeground: Boolean
    ): com.example.model.ExecutionOutcome {
        if (action.actionId == AllowlistedActionId.OPEN_APP) {
            val appName = action.parameters["appName"].orEmpty()
            val resolved = controller.resolveAppTarget(appName)
            if (resolved != null && !isAppForeground) {
                val launchIntent = resolved.launchIntent
                val launchedViaAcc = JarvisAccessibilityService.isEnabled(context) &&
                    JarvisAccessibilityService.launchIntentFromAccessibility(launchIntent)
                if (launchedViaAcc) {
                    runCatching {
                        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                            prefsRepo.recordLaunchedApp(resolved.packageName, resolved.appName)
                        }
                    }
                    return com.example.model.ExecutionOutcome(
                        actionId = AllowlistedActionId.OPEN_APP.name,
                        title = "Opened ${resolved.appName}",
                        detail = "Launched ${resolved.appName} via permitted Accessibility path.",
                        verificationStatus = VerificationStatus.VERIFIED,
                        verifiedValue = resolved.packageName,
                        spokenResponse = "Opening ${resolved.appName}."
                    )
                }
                val directOk = runCatching {
                    context.startActivity(launchIntent)
                    true
                }.getOrDefault(false)
                if (!directOk) {
                    JarvisTaskNotifier.notifyOpenAppAction(
                        context = context,
                        appName = resolved.appName,
                        launchIntent = launchIntent
                    )
                    return com.example.model.ExecutionOutcome(
                        actionId = AllowlistedActionId.OPEN_APP.name,
                        title = "Tap Notification to Open ${resolved.appName}",
                        detail = "Android restricted background launch. Posted a one-tap notification to open ${resolved.appName}.",
                        verificationStatus = VerificationStatus.OPENED_SYSTEM_PANEL,
                        spokenResponse = "Tap the Open button in your notification to launch ${resolved.appName}."
                    )
                }
                runCatching {
                    kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                        prefsRepo.recordLaunchedApp(resolved.packageName, resolved.appName)
                    }
                }
                return com.example.model.ExecutionOutcome(
                    actionId = AllowlistedActionId.OPEN_APP.name,
                    title = "Launched ${resolved.appName}",
                    detail = "Started ${resolved.appName} (${resolved.packageName}).",
                    verificationStatus = VerificationStatus.VERIFIED,
                    verifiedValue = resolved.packageName,
                    spokenResponse = "Opening ${resolved.appName}."
                )
            }
        }
        return controller.executeAction(action)
    }

    private suspend fun maybePersistTurnAndLog(
        sessionId: Long?,
        rawCommand: String,
        report: BackgroundExecutionReport
    ) {
        val prefs = runCatching { prefsRepo.preferences.first() }.getOrNull() ?: return
        if (!prefs.saveChatHistory || prefs.privacyStrictMode) return

        val logDao = db.actionLogDao()
        runCatching {
            logDao.insert(
                ActionLogEntity(
                    source = "AUTOMATION",
                    commandText = rawCommand.take(200),
                    actionId = report.title.take(64),
                    status = if (report.isError) "ERROR" else "VERIFIED",
                    detail = report.detail.take(800)
                )
            )
        }

        if (sessionId != null && sessionId > 0L) {
            val convDao = db.conversationDao()
            runCatching {
                val modelId = prefs.activeDiscoveredModelName.ifBlank { "Gemini Auto" }
                val existing = convDao.getSessionById(sessionId)
                val autoTitle = rawCommand.trim().take(42).ifBlank { "Jarvis Assistant" }
                if (existing == null) {
                    convDao.upsertSession(
                        ConversationSessionEntity(
                            id = sessionId,
                            title = autoTitle,
                            toolId = JarvisToolId.GENERAL_ASSISTANT.id,
                            modelId = modelId,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                } else if (existing.title == "New Chat" && autoTitle.isNotBlank()) {
                    convDao.updateTitleAndTouch(sessionId, autoTitle, modelId)
                } else {
                    convDao.touchSession(sessionId, modelId)
                }
                if (rawCommand.isNotBlank()) {
                    convDao.insert(
                        ConversationMessageEntity(
                            sessionId = sessionId,
                            subject = "Assistant",
                            role = "user",
                            content = rawCommand.trim(),
                            languageCode = prefs.language.id,
                            providerName = "User"
                        )
                    )
                }
                convDao.insert(
                    ConversationMessageEntity(
                        sessionId = sessionId,
                        subject = "Assistant",
                        role = "assistant",
                        content = report.detail,
                        languageCode = prefs.language.id,
                        providerName = "Google Gemini",
                        modelName = prefs.activeDiscoveredModelName,
                        isError = report.isError
                    )
                )
            }
        }
    }

    private fun looksLikeMultiStepOrScreenPrompt(text: String): Boolean {
        val lower = text.lowercase()
        return listOf(
            "screen", "fix", "error", "bug", "code", "coding", "click", "tap", "scroll",
            "type ", "paste", "write ", "explain", "translate", "read this", "then ", " and ",
            "স্ক্রিন", "এরর", "ঠিক কর", "কোড", "ক্লিক", "লেখ", "পড়ো", "বোঝাও"
        ).any { lower.contains(it) }
    }

    private fun formatNow(): String =
        SimpleDateFormat("MMM d, h:mm:ss a", Locale.getDefault()).format(Date())

    companion object {
        private val UI_ACCESSIBILITY_ACTIONS = setOf(
            "CLICK_TEXT",
            "PRESS_SEND",
            "SCROLL_DOWN",
            "SCROLL_UP",
            "GO_BACK",
            "OPEN_RECENTS",
            "READ_SCREEN",
            "INSERT_TEXT",
            "FIX_CODE_ON_SCREEN"
        )
    }
}

