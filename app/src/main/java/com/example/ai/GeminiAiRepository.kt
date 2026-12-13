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
    private val directClient: DirectGeminiRestClient = DirectGeminiRestClient(),
    modelsFetcher: ModelsEndpointFetcher = HttpModelsEndpointFetcher(),
    private val discoveryEngine: GeminiModelCatalogEngine = GeminiModelCatalogEngine(
        cacheStore = GeminiModelCacheStore(cacheBackend),
        fetcher = modelsFetcher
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
        val matchedModel = discovery.chatModels.firstOrNull { it.displayName == probe.modelUsed }
            ?: discovery.chatModels.firstOrNull()

        return KeyValidationOutcome(
            isValid = probe.isWorking,
            discoveredChatModels = discovery.chatModels,
            discoveredTtsModels = discovery.ttsModels,
            activeModel = matchedModel,
            testResult = probe
        )
    }

    fun buildSystemInstruction(
        personality: AssistantPersonality,
        language: AssistantLanguage,
        subject: String = "General",
        speedMode: SpeedMode = SpeedMode.MEDIUM,
        masterPrompt: String = "",
        extraContext: String = ""
    ): String {
        val langRule = when (language) {
            AssistantLanguage.BENGALI -> "Respond naturally in Bengali unless code or technical identifiers require English."
            AssistantLanguage.HINDI -> "Respond naturally in Hindi unless code or technical identifiers require English."
            AssistantLanguage.ENGLISH -> "Respond naturally in clear English."
            AssistantLanguage.AUTO -> "Match the user's language automatically (Bengali, Hindi, or English)."
        }
        return buildString {
            append(personality.systemPromptDirective)
            append("\n")
            append(langRule)
            append("\nActive mode: $subject. ${speedMode.brevityHint}")
            append("\nUse clean Markdown and fenced code blocks (e.g. ```kotlin, ```html, ```python) for code.")
            append("\nNever claim to change Android device settings unless confirmed by the Android controller.")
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
              "actionType": "ONE_OF(OPEN_APP,OPEN_WEBSITE,WEB_SEARCH,CLICK_TEXT,SCROLL_DOWN,SCROLL_UP,GO_HOME,GO_BACK,OPEN_RECENTS,TOGGLE_FLASHLIGHT,SET_BRIGHTNESS,ADJUST_VOLUME,SET_ALARM,FIX_CODE_ON_SCREEN,INSERT_TEXT,ANSWER_ONLY)",
              "target": "app name / url / search query / exact button text / brightness 5-100 / on|off / up|down",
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
}

data class GeminiActionPlan(
    val actionType: String,
    val target: String,
    val codeOrText: String,
    val spokenReply: String
)
