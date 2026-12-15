package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

data class KeyValidationOutcome(
    val isValid: Boolean,
    val discoveredChatModels: List<DiscoveredGeminiModel>,
    val discoveredTtsModels: List<DiscoveredGeminiModel>,
    val activeModel: DiscoveredGeminiModel?,
    val testResult: ApiKeyTestResult
)

class GeminiAiRepository(
    context: Context? = null,
    cacheBackend: ModelCacheBackend = if (context != null) SharedPrefsModelCacheBackend(context) else InMemoryModelCacheBackend(),
    private val connectivityProbe: ConnectivityProbe = if (context != null) AndroidConnectivityProbe(context) else AlwaysOnlineProbe,
    private val directClient: DirectGeminiRestClient = DirectGeminiRestClient(connectivityProbe = connectivityProbe),
    modelsFetcher: ModelsEndpointFetcher = HttpModelsEndpointFetcher(connectivityProbe = connectivityProbe),
    private val discoveryEngine: GeminiModelCatalogEngine = GeminiModelCatalogEngine(
        cacheStore = GeminiModelCacheStore(cacheBackend),
        fetcher = modelsFetcher,
        connectivityProbe = connectivityProbe
    )
) {

    fun clearModelCache() {
        discoveryEngine.clearCache()
    }

    fun getCachedChatModels(apiKey: String): List<DiscoveredGeminiModel> =
        discoveryEngine.getCachedChatModels(apiKey)

    fun getCachedTtsModels(apiKey: String): List<DiscoveredGeminiModel> =
        discoveryEngine.getCachedTtsModels(apiKey)

    suspend fun refreshModelsForKey(apiKey: String, forceRefresh: Boolean = true): ModelDiscoveryOutcome =
        discoveryEngine.getOrDiscoverModels(apiKey, forceRefresh = forceRefresh)

    suspend fun validateAndConnectKey(
        apiKey: String,
        timeoutMs: Int = 20_000
    ): KeyValidationOutcome {
        val cleanKey = apiKey.trim()
        val masked = DirectGeminiRestClient.maskApiKey(cleanKey)
        if (!AiProviderType.isLikelyGeminiApiKey(cleanKey)) {
            return KeyValidationOutcome(
                isValid = false,
                discoveredChatModels = emptyList(),
                discoveredTtsModels = emptyList(),
                activeModel = null,
                testResult = ApiKeyTestResult(
                    maskedKey = masked,
                    isWorking = false,
                    errorCategory = AiErrorCategory.INVALID_KEY,
                    isInvalidKey = true,
                    detail = "API key appears incomplete. Paste your full Google Gemini API key."
                )
            )
        }

        // Force fresh discovery when validating / changing key
        val discovery = discoveryEngine.getOrDiscoverModels(cleanKey, forceRefresh = true)
        if (discovery.chatModels.isEmpty()) {
            val cat = discovery.errorCategory ?: AiErrorCategory.MODEL_UNAVAILABLE
            return KeyValidationOutcome(
                isValid = false,
                discoveredChatModels = emptyList(),
                discoveredTtsModels = discovery.ttsModels,
                activeModel = null,
                testResult = ApiKeyTestResult(
                    maskedKey = masked,
                    isWorking = false,
                    errorCategory = cat,
                    isInvalidKey = cat == AiErrorCategory.INVALID_KEY,
                    isQuotaExceeded = cat == AiErrorCategory.QUOTA_EXCEEDED || cat == AiErrorCategory.RATE_LIMIT,
                    detail = discovery.errorMessage ?: "Could not retrieve available Gemini models."
                )
            )
        }

        val probe = directClient.verifyKeyOnDiscoveredModels(
            apiKey = cleanKey,
            discoveredModels = discovery.chatModels,
            timeoutMs = timeoutMs
        )
        val reorderedChat = prioritizeWorkingModels(
            models = discovery.chatModels,
            quotaLimitedSlugs = probe.quotaLimitedSlugs,
            preferredDisplayName = probe.modelUsed
        )
        if (reorderedChat != discovery.chatModels) {
            discoveryEngine.updateCachedChatOrder(cleanKey, reorderedChat)
        }

        val matchedModel = reorderedChat.firstOrNull { it.displayName == probe.modelUsed }
            ?: reorderedChat.firstOrNull()

        // GET /v1beta/models already authenticated this key (200 OK). Do not block valid keys on transient RPM rate limits.
        val isTransientRateLimitOnly = !probe.isWorking && probe.errorCategory == AiErrorCategory.RATE_LIMIT
        val finalTestResult = if (isTransientRateLimitOnly) {
            val topName = matchedModel?.displayName ?: "Gemini Auto"
            probe.copy(
                isWorking = true,
                modelUsed = topName,
                detail = "Connected • $topName (rate limit busy right now — ready to chat)"
            )
        } else {
            probe
        }

        return KeyValidationOutcome(
            isValid = finalTestResult.isWorking,
            discoveredChatModels = reorderedChat,
            discoveredTtsModels = discovery.ttsModels,
            activeModel = matchedModel,
            testResult = finalTestResult
        )
    }

    private fun prioritizeWorkingModels(
        models: List<DiscoveredGeminiModel>,
        quotaLimitedSlugs: List<String>,
        preferredDisplayName: String = ""
    ): List<DiscoveredGeminiModel> {
        if (models.size <= 1 || quotaLimitedSlugs.isEmpty()) return models
        val blocked = quotaLimitedSlugs.toSet()
        val available = models.filter { it.slug !in blocked }
        val limited = models.filter { it.slug in blocked }
        if (available.isEmpty()) return models
        val orderedAvailable = if (preferredDisplayName.isNotBlank()) {
            val match = available.firstOrNull { it.displayName == preferredDisplayName }
            if (match != null && available.first().slug != match.slug && "pro" in available.first().slug.lowercase()) {
                listOf(match) + available.filter { it.slug != match.slug }
            } else {
                available
            }
        } else {
            available
        }
        return orderedAvailable + limited
    }

    fun buildSystemInstruction(
        personality: AssistantPersonality,
        language: AssistantLanguage,
        subject: String = "General",
        speedMode: SpeedMode = SpeedMode.MEDIUM,
        masterPrompt: String = "",
        extraContext: String = "",
        phoneticBanglaEnabled: Boolean = false,
        autoVoiceSpeechEnabled: Boolean = false
    ): String {
        val langRule = when {
            phoneticBanglaEnabled -> "Respond naturally in Bangla script (বাংলা), even if the user types English or Banglish phonetic text."
            language == AssistantLanguage.BENGALI -> "Respond naturally in Bengali unless code or technical identifiers require English."
            language == AssistantLanguage.HINDI -> "Respond naturally in Hindi unless code or technical identifiers require English."
            language == AssistantLanguage.ENGLISH -> "Respond naturally in clear English."
            else -> "Match the user's language automatically (Bengali, Hindi, or English)."
        }
        val modeDirective = PhoneticBanglaTransliterator.buildLanguageDirective(
            phoneticBanglaEnabled = phoneticBanglaEnabled,
            autoVoiceSpeechEnabled = autoVoiceSpeechEnabled
        )
        return buildString {
            append(personality.systemPromptDirective)
            append("\n")
            append(langRule)
            if (modeDirective.isNotBlank()) {
                append("\n")
                append(modeDirective)
            }
            append("\nActive mode: $subject. ${speedMode.brevityHint}")
            append("\nUse clean Markdown and fenced code blocks (e.g. ```kotlin, ```html, ```python) for code.")
            append("\nNever refuse programming, coding, or debugging questions outright; always deliver working code or clear partial steps.")
            append(
                "\nDevice Opening Access: Whenever the user clearly asks to open/launch/go to/show an installed app, website, web search, Maps location, Play Store app/search, YouTube video/search, Gallery/Photos, Files/Downloads, Clock/Timer, Calculator, Calendar, Email, Camera, Contacts, Media controls, or Android Settings page, briefly confirm and append one or more directive tags at the VERY END of your reply:\n" +
                    "[[JARVIS_ACTION:{\"actionType\":\"ACTION\",\"target\":\"VALUE\"}]]\n" +
                    "Allowed ACTION values: OPEN_APP (target=app name), OPEN_SYSTEM_SETTINGS (target=SETTINGS|WIFI|BLUETOOTH|MOBILE_DATA|AIRPLANE|DISPLAY|SOUND|BATTERY_SAVER|BATTERY_USAGE|STORAGE|SECURITY|PRIVACY|ACCESSIBILITY|APPS|NOTIFICATIONS|DATE_TIME|LANGUAGE|KEYBOARD|DEVELOPER_OPTIONS|ABOUT_PHONE|NFC|CAST|DEFAULT_APPS|LOCATION|HOTSPOT), OPEN_GALLERY, OPEN_MAPS (target=place or empty), OPEN_PLAY_STORE (target=app search or empty), OPEN_FILES (target=downloads or files), OPEN_CLOCK (target=timers or alarms), OPEN_CALCULATOR, OPEN_CALENDAR, OPEN_EMAIL, OPEN_CAMERA, OPEN_CONTACTS, OPEN_YOUTUBE, SEARCH_YOUTUBE (target=query), OPEN_WEBSITE (target=url), WEB_SEARCH (target=query), TOGGLE_FLASHLIGHT (target=on|off), SET_BRIGHTNESS (target=5..100), ADJUST_VOLUME (target=up|down|mute), SET_ALARM (target=HH:MM), MEDIA_PLAY_PAUSE, MEDIA_NEXT, MEDIA_PREVIOUS.\n" +
                    "Never invent actions to bypass lock screens, passwords, PINs, or system permission prompts. Only emit [[JARVIS_ACTION:...]] when the user asked to open/control something."
            )
            if (masterPrompt.isNotBlank()) {
                append("\nCustom User Instructions:\n")
                append(masterPrompt.take(1500))
            }
            if (extraContext.isNotBlank()) {
                append("\nContext:\n")
                append(extraContext.take(3000))
            }
        }
    }

    fun streamChat(
        apiKey: String,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.65f,
        maxTokens: Int = 2200,
        timeoutMs: Int = DEFAULT_GEMINI_TIMEOUT_MS
    ): Flow<AiStreamEvent> = flow {
        val started = System.currentTimeMillis()
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            emit(
                AiStreamEvent.Error(
                    message = "Add your Google Gemini API key in Settings to start chatting.",
                    category = AiErrorCategory.INVALID_KEY,
                    isRetryable = false
                )
            )
            return@flow
        }

        val discovery = discoveryEngine.getOrDiscoverModels(cleanKey, forceRefresh = false)
        if (discovery.chatModels.isEmpty()) {
            val cat = discovery.errorCategory ?: AiErrorCategory.MODEL_UNAVAILABLE
            emit(
                AiStreamEvent.Error(
                    message = discovery.errorMessage ?: "Could not connect to Gemini models.",
                    category = cat,
                    isRetryable = cat != AiErrorCategory.INVALID_KEY
                )
            )
            return@flow
        }

        val effectiveTokens = if (userPrompt.contains("code", true) || userPrompt.contains("html", true)) {
            maxOf(maxTokens, 3200)
        } else {
            maxTokens
        }

        var emittedAny = false
        val attempt = directClient.streamWithModelFallback(
            apiKey = cleanKey,
            models = discovery.chatModels,
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            imageBitmap = imageBitmap,
            temperature = temperature,
            maxTokens = effectiveTokens,
            timeoutMs = timeoutMs,
            onDelta = { chunk ->
                emittedAny = true
                emit(AiStreamEvent.Delta(chunk))
            }
        )

        when (attempt) {
            is DirectRestAttempt.Success -> {
                if (attempt.quotaLimitedModelSlugs.isNotEmpty()) {
                    val reordered = prioritizeWorkingModels(
                        models = discovery.chatModels,
                        quotaLimitedSlugs = attempt.quotaLimitedModelSlugs,
                        preferredDisplayName = attempt.displayModelName
                    )
                    if (reordered != discovery.chatModels) {
                        discoveryEngine.updateCachedChatOrder(cleanKey, reordered)
                    }
                }
                emit(
                    AiStreamEvent.Completed(
                        fullText = attempt.fullText,
                        latencyMs = System.currentTimeMillis() - started,
                        modelUsed = attempt.displayModelName
                    )
                )
            }
            is DirectRestAttempt.Failure -> {
                // If cached models all failed without streaming any output, force refresh model catalog once
                if (!emittedAny && attempt.shouldRefreshModelsCache && discovery.fromCache) {
                    val refreshed = discoveryEngine.getOrDiscoverModels(cleanKey, forceRefresh = true)
                    if (refreshed.chatModels.isNotEmpty()) {
                        val retryAttempt = directClient.streamWithModelFallback(
                            apiKey = cleanKey,
                            models = refreshed.chatModels,
                            systemInstruction = systemInstruction,
                            history = history,
                            userPrompt = userPrompt,
                            imageBitmap = imageBitmap,
                            temperature = temperature,
                            maxTokens = effectiveTokens,
                            timeoutMs = timeoutMs,
                            onDelta = { chunk -> emit(AiStreamEvent.Delta(chunk)) }
                        )
                        if (retryAttempt is DirectRestAttempt.Success) {
                            if (retryAttempt.quotaLimitedModelSlugs.isNotEmpty()) {
                                val reordered = prioritizeWorkingModels(
                                    models = refreshed.chatModels,
                                    quotaLimitedSlugs = retryAttempt.quotaLimitedModelSlugs,
                                    preferredDisplayName = retryAttempt.displayModelName
                                )
                                if (reordered != refreshed.chatModels) {
                                    discoveryEngine.updateCachedChatOrder(cleanKey, reordered)
                                }
                            }
                            emit(
                                AiStreamEvent.Completed(
                                    fullText = retryAttempt.fullText,
                                    latencyMs = System.currentTimeMillis() - started,
                                    modelUsed = retryAttempt.displayModelName
                                )
                            )
                            return@flow
                        } else if (retryAttempt is DirectRestAttempt.Failure) {
                            emit(
                                AiStreamEvent.Error(
                                    message = retryAttempt.message,
                                    category = retryAttempt.category,
                                    isRetryable = retryAttempt.category != AiErrorCategory.INVALID_KEY
                                )
                            )
                            return@flow
                        }
                    }
                }
                emit(
                    AiStreamEvent.Error(
                        message = attempt.message,
                        category = attempt.category,
                        isRetryable = attempt.category != AiErrorCategory.INVALID_KEY
                    )
                )
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun planVisionOrTaskAction(
        apiKey: String,
        userCommand: String,
        screenContext: String,
        activePackage: String,
        imageBitmap: Bitmap? = null,
        language: AssistantLanguage = AssistantLanguage.AUTO
    ): GeminiActionPlan {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return GeminiActionPlan("ANSWER_ONLY", "", "", "Add your Gemini API key in Settings first.")
        }

        val discovery = discoveryEngine.getOrDiscoverModels(cleanKey, forceRefresh = false)
        if (discovery.chatModels.isEmpty()) {
            return GeminiActionPlan(
                "ANSWER_ONLY",
                "",
                "",
                discovery.errorMessage ?: "Unable to fetch Gemini models."
            )
        }

        val langNote = when (language) {
            AssistantLanguage.BENGALI -> "Write spokenReply in natural Bengali."
            AssistantLanguage.HINDI -> "Write spokenReply in natural Hindi."
            AssistantLanguage.ENGLISH -> "Write spokenReply in clear English."
            AssistantLanguage.AUTO -> "Match the user's language (Bengali, Hindi, or English) for spokenReply."
        }
        val sys = """
            You are JARVIS, an Android AI assistant running in background Vision mode.
            Analyze the user's request and visible screen context from active app "$activePackage".
            $langNote
            Respond ONLY with valid raw JSON (no markdown fences) containing these exact keys:
            {
              "actionType": "ONE_OF(OPEN_APP,OPEN_SYSTEM_SETTINGS,OPEN_GALLERY,OPEN_MAPS,OPEN_PLAY_STORE,OPEN_FILES,OPEN_CLOCK,OPEN_CALCULATOR,OPEN_CALENDAR,OPEN_EMAIL,OPEN_CAMERA,OPEN_YOUTUBE,SEARCH_YOUTUBE,OPEN_WEBSITE,WEB_SEARCH,CLICK_TEXT,SCROLL_DOWN,SCROLL_UP,GO_HOME,GO_BACK,OPEN_RECENTS,TOGGLE_FLASHLIGHT,SET_BRIGHTNESS,ADJUST_VOLUME,SET_ALARM,FIX_CODE_ON_SCREEN,INSERT_TEXT,ANSWER_ONLY)",
              "target": "app name / settings target (STORAGE,DEVELOPER_OPTIONS,SETTINGS,etc.) / url / search query / exact button text / brightness 5-100 / on|off / up|down",
              "codeOrText": "if actionType is FIX_CODE_ON_SCREEN or INSERT_TEXT, put complete corrected code or text here; otherwise empty string",
              "spokenReply": "concise natural spoken reply explaining what was done or answered"
            }
        """.trimIndent()

        val promptText = buildString {
            appendLine("User Request: ${userCommand.ifBlank { "Analyze screen and fix any visible issue." }}")
            if (screenContext.isNotBlank()) {
                appendLine("\nVisible Screen Context ($activePackage):")
                appendLine(screenContext.take(4000))
            }
        }

        return when (
            val res = directClient.generateUnaryWithModelFallback(
                apiKey = cleanKey,
                models = discovery.chatModels,
                systemInstruction = sys,
                userPrompt = promptText,
                imageBitmap = imageBitmap,
                temperature = 0.25f,
                maxTokens = 2200,
                timeoutMs = DEFAULT_GEMINI_TIMEOUT_MS
            )
        ) {
            is DirectRestAttempt.Success -> parseActionPlanJson(res.fullText)
            is DirectRestAttempt.Failure -> GeminiActionPlan("ANSWER_ONLY", "", "", res.message)
        }
    }

    private fun parseActionPlanJson(raw: String): GeminiActionPlan {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching {
                val obj = org.json.JSONObject(cleaned.substring(start, end + 1))
                return GeminiActionPlan(
                    actionType = obj.optString("actionType", "ANSWER_ONLY").uppercase(),
                    target = obj.optString("target", ""),
                    codeOrText = obj.optString("codeOrText", ""),
                    spokenReply = obj.optString("spokenReply", "Done.")
                )
            }
        }
        return GeminiActionPlan(
            actionType = "ANSWER_ONLY",
            target = "",
            codeOrText = "",
            spokenReply = cleaned.ifBlank { "Completed." }
        )
    }

    suspend fun planMultiStepAutomation(
        apiKey: String,
        userCommand: String,
        screenContext: String,
        activePackage: String,
        imageBitmap: Bitmap? = null,
        language: AssistantLanguage = AssistantLanguage.AUTO,
        phoneticBanglaEnabled: Boolean = false
    ): MultiStepAutomationPlan {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return MultiStepAutomationPlan(
                steps = emptyList(),
                spokenReply = "Add your Gemini API key in Settings first."
            )
        }
        val discovery = discoveryEngine.getOrDiscoverModels(cleanKey, forceRefresh = false)
        if (discovery.chatModels.isEmpty()) {
            return MultiStepAutomationPlan(
                steps = emptyList(),
                spokenReply = discovery.errorMessage ?: "Unable to fetch Gemini models."
            )
        }

        val langNote = when {
            phoneticBanglaEnabled -> "Write spokenReply in natural Bangla script."
            language == AssistantLanguage.BENGALI -> "Write spokenReply in natural Bengali."
            language == AssistantLanguage.HINDI -> "Write spokenReply in natural Hindi."
            language == AssistantLanguage.ENGLISH -> "Write spokenReply in clear English."
            else -> "Match the user's language for spokenReply."
        }
        val sys = """
            You are JARVIS, an Android AI assistant.
            Plan multi-step phone navigation/app automation or helpful answer from the user command and visible UI state of "$activePackage".
            Safety policy: NEVER generate steps to bypass lock screens, guess PIN/passwords, tap Android permission dialogs, hack, or perform unauthorized transfers. If the user asks for something partially unsafe and partially helpful, refuse ONLY the unsafe part in "blockedSafetyNote" and include safe steps or answers in "steps".
            $langNote
            Respond ONLY with valid raw JSON:
            {
              "steps": [
                {
                  "actionType": "ONE_OF(OPEN_APP,OPEN_SYSTEM_SETTINGS,OPEN_GALLERY,OPEN_MAPS,OPEN_PLAY_STORE,OPEN_FILES,OPEN_CLOCK,OPEN_CALCULATOR,OPEN_CALENDAR,OPEN_EMAIL,OPEN_CAMERA,OPEN_CONTACTS,OPEN_YOUTUBE,SEARCH_YOUTUBE,OPEN_WEBSITE,WEB_SEARCH,MEDIA_PLAY_PAUSE,MEDIA_NEXT,MEDIA_PREVIOUS,CLICK_TEXT,INSERT_TEXT,PRESS_SEND,SCROLL_DOWN,SCROLL_UP,GO_HOME,GO_BACK,OPEN_RECENTS,READ_SCREEN,TOGGLE_FLASHLIGHT,SET_BRIGHTNESS,ADJUST_VOLUME,SET_ALARM,FIX_CODE_ON_SCREEN,ANSWER_ONLY)",
                  "target": "app name / settings page (SETTINGS,STORAGE,DEVELOPER_OPTIONS,SECURITY,PRIVACY,APPS,WIFI,BLUETOOTH,BATTERY_SAVER,etc.) / url / query / button text / number / on|off",
                  "codeOrText": "text or code to insert or paste when needed",
                  "sensitiveCategory": "NONE|MESSAGES|CALLS|PURCHASES|DELETIONS|PERMISSIONS|SHARE_PERSONAL"
                }
              ],
              "blockedSafetyNote": "empty string unless request involved lock screen / password / permission bypass / hacking",
              "spokenReply": "clear natural reply summarizing plan or answering the user"
            }
        """.trimIndent()

        val prompt = buildString {
            appendLine("Command: ${userCommand.ifBlank { "Summarize visible screen." }}")
            if (screenContext.isNotBlank()) {
                appendLine("Screen ($activePackage):")
                appendLine(screenContext.take(4000))
            }
        }

        return when (
            val res = directClient.generateUnaryWithModelFallback(
                apiKey = cleanKey,
                models = discovery.chatModels,
                systemInstruction = sys,
                userPrompt = prompt,
                imageBitmap = imageBitmap,
                temperature = 0.2f,
                maxTokens = 2200,
                timeoutMs = DEFAULT_GEMINI_TIMEOUT_MS
            )
        ) {
            is DirectRestAttempt.Success -> parseMultiStepJson(res.fullText)
            is DirectRestAttempt.Failure -> MultiStepAutomationPlan(
                steps = emptyList(),
                spokenReply = res.message
            )
        }
    }

    private fun parseMultiStepJson(raw: String): MultiStepAutomationPlan {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching {
                val obj = org.json.JSONObject(cleaned.substring(start, end + 1))
                val arr = obj.optJSONArray("steps")
                val steps = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val s = arr.optJSONObject(i) ?: continue
                            val type = s.optString("actionType", "ANSWER_ONLY").uppercase()
                            add(
                                AutomationStepSpec(
                                    actionType = type,
                                    target = s.optString("target", ""),
                                    codeOrText = s.optString("codeOrText", ""),
                                    sensitiveCategory = s.optString("sensitiveCategory", "NONE").uppercase()
                                )
                            )
                        }
                    }
                }
                return MultiStepAutomationPlan(
                    steps = steps,
                    blockedSafetyNote = obj.optString("blockedSafetyNote", "").trim(),
                    spokenReply = obj.optString("spokenReply", "Done.").trim().ifBlank { "Done." }
                )
            }
        }
        return MultiStepAutomationPlan(
            steps = emptyList(),
            spokenReply = cleaned.ifBlank { "Completed." }
        )
    }
}

data class GeminiActionPlan(
    val actionType: String,
    val target: String,
    val codeOrText: String,
    val spokenReply: String
)

data class AutomationStepSpec(
    val actionType: String,
    val target: String = "",
    val codeOrText: String = "",
    val sensitiveCategory: String = "NONE"
)

data class MultiStepAutomationPlan(
    val steps: List<AutomationStepSpec>,
    val blockedSafetyNote: String = "",
    val spokenReply: String = ""
)
