package com.example.controllers

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import com.example.ai.ActionAllowlistValidator
import com.example.ai.AiModelCatalog
import com.example.ai.AiProviderMode
import com.example.ai.AiRoutingRequestConfig
import com.example.ai.GeminiAiRepository
import com.example.ai.SampleAiCommandInterpreter
import com.example.ai.SpeechCleaner
import com.example.data.local.UserPreferencesRepository
import com.example.model.ActionCategory
import com.example.model.AllowlistedActionId
import com.example.model.AssistantLanguage
import com.example.model.StructuredAction
import com.example.services.JarvisAccessibilityService
import com.example.services.JarvisTaskNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class BackgroundExecutionReport(
    val title: String,
    val detail: String,
    val spokenReply: String,
    val codeOutput: String = "",
    val isError: Boolean = false
)

/**
 * Unified executor for background Vision + Voice + Coding Fix + Device Control.
 * Shared by both [com.example.services.JarvisFloatingOverlayService] and [com.example.viewmodel.JarvisViewModel].
 */
class JarvisBackgroundCoordinator(
    private val context: Context,
    private val geminiRepo: GeminiAiRepository = GeminiAiRepository()
) {
    private val telemetryProvider = DeviceTelemetryProvider(context)
    private val controller = AndroidDeviceController(context, telemetryProvider)
    private val localInterpreter = SampleAiCommandInterpreter()
    private val prefsRepo = UserPreferencesRepository(context)

    suspend fun executePromptWithVisionContext(
        rawCommand: String,
        language: AssistantLanguage = AssistantLanguage.AUTO,
        includeScreenContext: Boolean = true,
        imageBitmap: Bitmap? = null,
        postNotification: Boolean = true
    ): BackgroundExecutionReport {
        val trimmed = rawCommand.trim()
        val safety = ActionAllowlistValidator.validateRawInputSafety(
            trimmed.ifBlank { "Analyze screen" }
        )
        if (!safety.isAllowed) {
            val report = BackgroundExecutionReport(
                title = "Blocked by Safety Allowlist",
                detail = safety.reason ?: "Unsupported command.",
                spokenReply = safety.reason ?: "That command is blocked.",
                isError = true
            )
            if (postNotification) {
                JarvisTaskNotifier.notifyAction(context, report.title, report.detail, isError = true)
            }
            return report
        }

        if (trimmed.isNotBlank() && imageBitmap == null && !looksLikeScreenOrCodingPrompt(trimmed)) {
            val local = localInterpreter.interpretCommand(trimmed)
            val action = local.action
            if (local.isAllowed && action != null && !action.requiresConfirmation) {
                val out = controller.executeAction(action)
                val report = BackgroundExecutionReport(
                    title = out.title,
                    detail = out.detail,
                    spokenReply = SpeechCleaner.forSpeech(out.spokenResponse),
                    isError = false
                )
                if (postNotification) {
                    JarvisTaskNotifier.notifyAction(context, report.title, report.detail)
                }
                return report
            }
        }

        val screen = if (includeScreenContext && JarvisAccessibilityService.isEnabled(context)) {
            JarvisAccessibilityService.collectVisibleScreenContext()
        } else {
            null
        }

        val prefs = runCatching { prefsRepo.preferences.first() }.getOrNull()
        val creds = runCatching { prefsRepo.getEncryptedCredentials() }.getOrDefault(emptyList())
        val models = prefs?.aiModels ?: AiModelCatalog.builtInModels
        val activeModel = models.firstOrNull { it.id == prefs?.activeModelId } ?: models.first()
        val fallbacks = prefs?.fallbackModelIds.orEmpty().mapNotNull { id -> models.firstOrNull { it.id == id } }

        val routingConfig = AiRoutingRequestConfig(
            activeModel = activeModel,
            fallbackModels = fallbacks,
            credentials = creds,
            activeCredentialId = prefs?.activeCredentialId.orEmpty(),
            providerMode = prefs?.aiProviderMode ?: AiProviderMode.AUTO,
            timeoutMs = (prefs?.requestTimeoutSeconds ?: 25) * 1000,
            maxRetries = prefs?.maxRetries ?: 2,
            onCredentialRotated = { newId ->
                CoroutineScope(Dispatchers.IO).launch { prefsRepo.setActiveCredentialId(newId) }
            }
        )

        val plan = geminiRepo.planVisionOrTaskAction(
            userCommand = trimmed.ifBlank { "Inspect screen, diagnose any error or code issue, and fix it cleanly." },
            screenContext = screen?.visibleText.orEmpty(),
            activePackage = screen?.activePackage.orEmpty(),
            imageBitmap = imageBitmap,
            language = language,
            routingConfig = routingConfig
        )

        val report = dispatchPlan(plan.actionType, plan.target, plan.codeOrText, plan.spokenReply)
        if (postNotification) {
            JarvisTaskNotifier.notifyAction(
                context = context,
                title = report.title,
                message = report.detail,
                copyText = report.codeOutput.ifBlank { report.detail },
                isError = report.isError
            )
        }
        return report
    }

    private fun dispatchPlan(
        actionType: String,
        target: String,
        codeOrText: String,
        spokenReply: String
    ): BackgroundExecutionReport {
        return when (actionType.uppercase()) {
            "OPEN_APP" -> {
                val out = controller.executeAction(
                    StructuredAction(
                        AllowlistedActionId.OPEN_APP,
                        ActionCategory.APP_CONTROL,
                        mapOf("appName" to target),
                        summary = "Open $target"
                    )
                )
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "OPEN_WEBSITE" -> {
                val out = controller.executeAction(
                    StructuredAction(
                        AllowlistedActionId.OPEN_WEBSITE,
                        ActionCategory.UTILITY,
                        mapOf("url" to target),
                        summary = "Open $target"
                    )
                )
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "WEB_SEARCH" -> {
                val out = controller.executeAction(
                    StructuredAction(
                        AllowlistedActionId.WEB_SEARCH,
                        ActionCategory.UTILITY,
                        mapOf("query" to target),
                        summary = "Web search $target"
                    )
                )
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "CLICK_TEXT" -> {
                val ok = JarvisAccessibilityService.clickNodeByText(target)
                if (ok) {
                    BackgroundExecutionReport("Tapped \"$target\"", "Clicked element \"$target\" on active screen.", spokenReply)
                } else {
                    BackgroundExecutionReport(
                        "Tap Not Found",
                        "Could not find clickable \"$target\" (ensure Accessibility Helper is ON).",
                        "Could not find $target on the current screen.",
                        isError = true
                    )
                }
            }
            "SCROLL_DOWN", "SCROLL_UP" -> {
                val ok = JarvisAccessibilityService.scrollScreen(forward = actionType.uppercase() == "SCROLL_DOWN")
                BackgroundExecutionReport(
                    if (ok) "Scrolled Screen" else "Scroll Unavailable",
                    if (ok) "Scrolled active screen." else "Enable Accessibility Helper or no scrollable view found.",
                    spokenReply
                )
            }
            "GO_HOME" -> {
                val out = controller.executeAction(
                    StructuredAction(AllowlistedActionId.GO_HOME, ActionCategory.ACCESSIBILITY, summary = "Go Home")
                )
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "GO_BACK" -> {
                val out = controller.performAccessibilityAction("BACK")
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "OPEN_RECENTS" -> {
                val out = controller.executeAction(
                    StructuredAction(AllowlistedActionId.OPEN_RECENTS, ActionCategory.ACCESSIBILITY, summary = "Open Recents")
                )
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "TOGGLE_FLASHLIGHT" -> {
                val state = if (target.equals("off", true)) "off" else "on"
                val out = controller.setFlashlight(state == "on")
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "SET_BRIGHTNESS" -> {
                val pct = target.toIntOrNull() ?: 60
                val out = controller.setBrightnessPercent(pct)
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "ADJUST_VOLUME" -> {
                val dir = if (target.contains("down", true)) "down" else if (target.contains("mute", true)) "mute" else "up"
                val out = controller.executeAction(
                    StructuredAction(AllowlistedActionId.ADJUST_VOLUME, ActionCategory.MEDIA, mapOf("direction" to dir), summary = "Adjust Volume")
                )
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "SET_ALARM" -> {
                val parts = Regex("(\\d{1,2}):(\\d{2})").find(target)
                val hr = parts?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 7
                val min = parts?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                val out = controller.executeAction(
                    StructuredAction(
                        AllowlistedActionId.SET_ALARM,
                        ActionCategory.UTILITY,
                        mapOf("hour" to hr.toString(), "minute" to min.toString(), "label" to "Jarvis Alarm"),
                        summary = "Set Alarm"
                    )
                )
                BackgroundExecutionReport(out.title, out.detail, spokenReply.ifBlank { out.spokenResponse })
            }
            "FIX_CODE_ON_SCREEN", "INSERT_TEXT" -> {
                val payload = codeOrText.ifBlank { spokenReply }
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("JARVIS Fix", payload))
                val inserted = if (JarvisAccessibilityService.isEnabled(context)) {
                    JarvisAccessibilityService.pasteOrInsertTextIntoFocusedEditor(context, payload)
                } else false

                val statusMsg = if (inserted) {
                    "Fixed & inserted into active editor (also copied to clipboard):\n\n$spokenReply"
                } else {
                    "Fix ready & copied to clipboard:\n\n$spokenReply"
                }
                BackgroundExecutionReport(
                    title = if (inserted) "Code Fixed & Inserted" else "Code Fix Copied",
                    detail = statusMsg,
                    spokenReply = spokenReply,
                    codeOutput = payload
                )
            }
            else -> BackgroundExecutionReport(
                title = "JARVIS Vision",
                detail = spokenReply.ifBlank { "Completed." },
                spokenReply = spokenReply,
                codeOutput = codeOrText
            )
        }
    }

    private fun looksLikeScreenOrCodingPrompt(text: String): Boolean {
        val lower = text.lowercase()
        return listOf(
            "screen", "fix", "error", "bug", "code", "coding", "click", "tap", "scroll",
            "type ", "paste", "write ", "explain", "translate", "read this",
            "স্ক্রিন", "এরর", "ঠিক কর", "কোড", "ক্লিক", "লেখ", "পড়ো", "বোঝাও"
        ).any { lower.contains(it) }
    }
}
