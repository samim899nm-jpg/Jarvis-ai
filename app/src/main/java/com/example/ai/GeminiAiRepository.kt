package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeout

private const val TAG = "UnifiedAiRouter"
private const val FIREBASE_PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FIREBASE_FALLBACK_MODEL = "gemini-3.5-flash-lite"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AiRoutingRequestConfig(
    val activeModel: AiModelProfile = AiModelCatalog.builtInModels.first(),
    val fallbackModels: List<AiModelProfile> = emptyList(),
    val credentials: List<StoredApiCredential> = emptyList(),
    val activeCredentialId: String = "",
    val providerMode: AiProviderMode = AiProviderMode.AUTO,
    val timeoutMs: Int = 25_000,
    val maxRetries: Int = 2,
    val onCredentialRotated: ((String) -> Unit)? = null
)

class GeminiAiRepository {

    private val directGeminiClient = DirectGeminiRestClient()
    private val openAiClient = OpenAiCompatibleClient()

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String,
        temperature: Float,
        maxTokens: Int
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                this.temperature = temperature.coerceIn(0f, 1.5f)
                this.maxOutputTokens = maxTokens.coerceIn(64, 8192)
                this.thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(systemInstructionText)
            }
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

    fun buildExecutionQueue(config: AiRoutingRequestConfig): List<AiModelProfile> {
        val providersWithKeys = config.credentials
            .filter { it.enabled && it.apiKey.isNotBlank() }
            .map { it.providerType }
            .toSet()

        val baseList = buildList {
            if (config.activeModel.enabled) add(config.activeModel)
            config.fallbackModels.forEach { m ->
                if (m.enabled && none { it.id == m.id }) add(m)
            }
            if (providersWithKeys.isNotEmpty()) {
                AiModelCatalog.builtInModels
                    .filter { it.providerType in providersWithKeys }
                    .forEach { matching ->
                        if (none { it.id == matching.id }) add(matching)
                    }
            }
            // Ensure Firebase fallback is present in AUTO mode
            if (config.providerMode == AiProviderMode.AUTO) {
                AiModelCatalog.builtInModels
                    .filter { it.providerType == AiProviderType.FIREBASE_AI }
                    .forEach { fb ->
                        if (none { it.id == fb.id }) add(fb)
                    }
            }
        }
        return when (config.providerMode) {
            AiProviderMode.FIREBASE_ONLY -> {
                val fb = baseList.filter { it.providerType == AiProviderType.FIREBASE_AI }
                fb.ifEmpty { AiModelCatalog.builtInModels.filter { it.providerType == AiProviderType.FIREBASE_AI } }
            }
            AiProviderMode.CUSTOM_KEYS_ONLY -> {
                val nonFirebase = baseList.filter { it.providerType != AiProviderType.FIREBASE_AI }
                if (providersWithKeys.isNotEmpty()) {
                    val ready = nonFirebase.filter { !it.providerType.requiresApiKey || it.providerType in providersWithKeys }
                    ready.ifEmpty {
                        AiModelCatalog.builtInModels.filter { it.providerType in providersWithKeys }
                    }
                } else {
                    nonFirebase
                }
            }
            AiProviderMode.AUTO -> {
                if (providersWithKeys.isNotEmpty()) {
                    val withKeyFirst = baseList.filter { it.providerType in providersWithKeys }
                    val remaining = baseList.filterNot { it.providerType in providersWithKeys }
                    withKeyFirst + remaining
                } else {
                    baseList
                }
            }
        }
    }

    fun orderedCredentialsForProvider(
        credentials: List<StoredApiCredential>,
        providerType: AiProviderType,
        activeCredentialId: String
    ): List<StoredApiCredential> {
        val matching = credentials.filter { it.enabled && it.providerType == providerType && it.apiKey.isNotBlank() }
        if (matching.isEmpty()) return emptyList()
        val active = matching.firstOrNull { it.id == activeCredentialId } ?: return matching
        return listOf(active) + matching.filterNot { it.id == active.id }
    }

    fun streamChat(
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.65f,
        maxTokens: Int = 2200,
        routingConfig: AiRoutingRequestConfig
    ): Flow<AiStreamEvent> = flow {
        val started = System.currentTimeMillis()
        val effectiveTokens = if (userPrompt.contains("code", true) || userPrompt.contains("html", true)) {
            maxOf(maxTokens, 3200)
        } else {
            maxTokens
        }

        val queue = buildExecutionQueue(routingConfig)
        if (queue.isEmpty()) {
            emit(
                AiStreamEvent.Error(
                    "No enabled AI model matches your current provider mode. Add an API key or enable a model in Settings.",
                    isAuthOrAppCheckError = true
                )
            )
            return@flow
        }

        var lastError = "Unable to connect to any configured AI provider."
        var sawAuthOrAppCheck = false

        val hasVisionModelInQueue = imageBitmap != null && queue.any { it.supportsVision }

        for (model in queue) {
            currentCoroutineContext().ensureActive()
            if (hasVisionModelInQueue && !model.supportsVision) continue
            val retryLimit = routingConfig.maxRetries.coerceIn(0, 3)

            when (model.providerType) {
                AiProviderType.GEMINI_DIRECT -> {
                    val creds = orderedCredentialsForProvider(
                        routingConfig.credentials,
                        AiProviderType.GEMINI_DIRECT,
                        routingConfig.activeCredentialId
                    )
                    if (creds.isEmpty()) {
                        lastError = "No Google Gemini API key configured for ${model.displayName}."
                        sawAuthOrAppCheck = true
                        continue
                    }
                    val keys = creds.map { it.apiKey }
                    for (attempt in 0..retryLimit) {
                        currentCoroutineContext().ensureActive()
                        var emittedAny = false
                        val res = directGeminiClient.streamWithKeyRotation(
                            apiKeys = keys,
                            startKeyIndex = 0,
                            preferredModel = model.modelSlug,
                            systemInstruction = systemInstruction,
                            history = history,
                            userPrompt = userPrompt,
                            imageBitmap = if (model.supportsVision) imageBitmap else null,
                            temperature = temperature,
                            maxTokens = effectiveTokens,
                            timeoutMs = routingConfig.timeoutMs,
                            onDelta = { d ->
                                emittedAny = true
                                emit(AiStreamEvent.Delta(d))
                            },
                            onKeyRotated = { newIdx ->
                                creds.getOrNull(newIdx)?.let { routingConfig.onCredentialRotated?.invoke(it.id) }
                            }
                        )
                        when (res) {
                            is DirectRestAttempt.Success -> {
                                emit(
                                    AiStreamEvent.Completed(
                                        fullText = res.fullText,
                                        latencyMs = System.currentTimeMillis() - started,
                                        modelUsed = res.modelUsed
                                    )
                                )
                                return@flow
                            }
                            is DirectRestAttempt.Failure -> {
                                lastError = res.message
                                val msgLow = res.message.lowercase()
                                if (res.allQuotaExhausted || "key" in msgLow || "401" in msgLow || "403" in msgLow) {
                                    sawAuthOrAppCheck = true
                                }
                                if (emittedAny || attempt == retryLimit) break
                            }
                        }
                    }
                }

                AiProviderType.OPENROUTER, AiProviderType.CUSTOM_OPENAI -> {
                    val creds = orderedCredentialsForProvider(
                        routingConfig.credentials,
                        model.providerType,
                        routingConfig.activeCredentialId
                    )
                    if (creds.isEmpty()) {
                        lastError = "No API key saved for ${model.providerType.label} (${model.displayName})."
                        sawAuthOrAppCheck = true
                        continue
                    }
                    for (cred in creds) {
                        currentCoroutineContext().ensureActive()
                        val baseUrl = model.customBaseUrl.ifBlank {
                            cred.customBaseUrl.ifBlank { model.providerType.defaultBaseUrl }
                        }
                        for (attempt in 0..retryLimit) {
                            currentCoroutineContext().ensureActive()
                            var emittedAny = false
                            val res = openAiClient.streamChatCompletion(
                                baseUrl = baseUrl,
                                apiKey = cred.apiKey,
                                modelSlug = model.modelSlug,
                                systemInstruction = systemInstruction,
                                history = history,
                                userPrompt = userPrompt,
                                imageBitmap = if (model.supportsVision) imageBitmap else null,
                                temperature = temperature,
                                maxTokens = effectiveTokens,
                                timeoutMs = routingConfig.timeoutMs,
                                isOpenRouter = model.providerType == AiProviderType.OPENROUTER,
                                onDelta = { d ->
                                    emittedAny = true
                                    emit(AiStreamEvent.Delta(d))
                                }
                            )
                            when (res) {
                                is OpenAiAttempt.Success -> {
                                    emit(
                                        AiStreamEvent.Completed(
                                            fullText = res.fullText,
                                            latencyMs = System.currentTimeMillis() - started,
                                            modelUsed = "${model.displayName} (${res.modelUsed})"
                                        )
                                    )
                                    return@flow
                                }
                                is OpenAiAttempt.Failure -> {
                                    lastError = res.message
                                    if (res.isInvalidKey || res.isQuota) sawAuthOrAppCheck = true
                                    if (emittedAny || res.isInvalidKey || attempt == retryLimit) break
                                }
                            }
                        }
                    }
                }

                AiProviderType.FIREBASE_AI -> {
                    val level = if (model.modelSlug == FIREBASE_FALLBACK_MODEL) {
                        ThinkingLevel.MINIMAL
                    } else {
                        ThinkingLevel.LOW
                    }
                    val fbModel = createFirebaseModel(
                        modelName = model.modelSlug,
                        level = level,
                        systemInstructionText = systemInstruction,
                        temperature = temperature,
                        maxTokens = effectiveTokens
                    )
                    val requestContents = buildList<Content> {
                        history.takeLast(12).forEach { turn ->
                            val roleName = if (turn.role == "assistant") "model" else "user"
                            if (turn.content.isNotBlank()) {
                                add(content(role = roleName) { text(turn.content) })
                            }
                        }
                        add(
                            content(role = "user") {
                                if (imageBitmap != null) image(imageBitmap)
                                text(userPrompt.ifBlank { "Describe and analyze this image clearly." })
                            }
                        )
                    }
                    try {
                        val fullText = withTimeout(routingConfig.timeoutMs.toLong()) {
                            val sb = StringBuilder()
                            fbModel.generateContentStream(requestContents).collect { chunk ->
                                currentCoroutineContext().ensureActive()
                                val delta = chunk.text
                                if (!delta.isNullOrEmpty()) {
                                    sb.append(delta)
                                    emit(AiStreamEvent.Delta(delta))
                                }
                            }
                            sb.toString()
                        }
                        if (fullText.isNotBlank()) {
                            emit(
                                AiStreamEvent.Completed(
                                    fullText = fullText,
                                    latencyMs = System.currentTimeMillis() - started,
                                    modelUsed = model.modelSlug
                                )
                            )
                            return@flow
                        } else {
                            lastError = "Firebase model returned an empty response."
                        }
                    } catch (e: CancellationException) {
                        if (e is TimeoutCancellationException) {
                            lastError = "Firebase AI timed out after ${routingConfig.timeoutMs / 1000}s."
                        } else {
                            throw e
                        }
                    } catch (e: Exception) {
                        val rawMsg = e.localizedMessage ?: "Firebase AI error"
                        if (isAppCheckFailureMessage(rawMsg)) {
                            sawAuthOrAppCheck = true
                            lastError = "Firebase App Check token rejected on this sideloaded APK. Add a Gemini API Key or OpenRouter key in Model Manager."
                        } else {
                            lastError = rawMsg
                        }
                        if (!isTransientAiFailure(e)) {
                            Log.w(TAG, "Firebase model ${model.modelSlug} failed non-transiently: $lastError")
                        }
                    }
                }
            }
        }

        emit(AiStreamEvent.Error(lastError, isAuthOrAppCheckError = sawAuthOrAppCheck))
    }.flowOn(Dispatchers.IO)

    suspend fun testCredential(
        credential: StoredApiCredential,
        models: List<AiModelProfile>
    ): ApiKeyTestResult {
        val modelForProvider = models.firstOrNull {
            it.enabled && it.providerType == credential.providerType
        }?.modelSlug ?: when (credential.providerType) {
            AiProviderType.GEMINI_DIRECT -> DIRECT_REST_MODELS.first()
            AiProviderType.OPENROUTER -> "openai/gpt-4o-mini"
            AiProviderType.CUSTOM_OPENAI -> "gpt-4o-mini"
            AiProviderType.FIREBASE_AI -> FIREBASE_PRIMARY_MODEL
        }

        return when (credential.providerType) {
            AiProviderType.GEMINI_DIRECT ->
                directGeminiClient.testSingleApiKey(
                    apiKey = credential.apiKey,
                    credentialId = credential.id,
                    preferredModel = modelForProvider
                )
            AiProviderType.OPENROUTER, AiProviderType.CUSTOM_OPENAI ->
                openAiClient.testCredential(credential, modelForProvider)
            AiProviderType.FIREBASE_AI -> {
                val (ok, msg) = pingFirebaseHealth()
                ApiKeyTestResult(
                    credentialId = credential.id,
                    maskedKey = "Firebase",
                    isWorking = ok,
                    isQuotaExceeded = false,
                    isInvalidKey = !ok,
                    modelUsed = FIREBASE_PRIMARY_MODEL,
                    detail = msg
                )
            }
        }
    }

    suspend fun pingHealth(routingConfig: AiRoutingRequestConfig): Pair<Boolean, String> {
        val queue = buildExecutionQueue(routingConfig)
        if (queue.isEmpty()) {
            return false to "No enabled model in current provider mode"
        }
        val first = queue.first()
        return when (first.providerType) {
            AiProviderType.GEMINI_DIRECT -> {
                val creds = orderedCredentialsForProvider(
                    routingConfig.credentials,
                    AiProviderType.GEMINI_DIRECT,
                    routingConfig.activeCredentialId
                )
                if (creds.isEmpty()) {
                    if (routingConfig.providerMode == AiProviderMode.AUTO) {
                        pingFirebaseHealth()
                    } else {
                        false to "No Gemini API key configured"
                    }
                } else {
                    val res = directGeminiClient.testSingleApiKey(
                        apiKey = creds.first().apiKey,
                        credentialId = creds.first().id,
                        preferredModel = first.modelSlug,
                        timeoutMs = routingConfig.timeoutMs
                    )
                    res.isWorking to res.detail
                }
            }
            AiProviderType.OPENROUTER, AiProviderType.CUSTOM_OPENAI -> {
                val creds = orderedCredentialsForProvider(
                    routingConfig.credentials,
                    first.providerType,
                    routingConfig.activeCredentialId
                )
                if (creds.isEmpty()) {
                    false to "No ${first.providerType.label} API key saved"
                } else {
                    val res = openAiClient.testCredential(
                        creds.first(),
                        first.modelSlug,
                        routingConfig.timeoutMs
                    )
                    res.isWorking to res.detail
                }
            }
            AiProviderType.FIREBASE_AI -> pingFirebaseHealth()
        }
    }

    private suspend fun pingFirebaseHealth(): Pair<Boolean, String> {
        return try {
            val start = System.currentTimeMillis()
            val probe = createFirebaseModel(
                modelName = FIREBASE_PRIMARY_MODEL,
                level = ThinkingLevel.LOW,
                systemInstructionText = "Reply concisely.",
                temperature = 0.2f,
                maxTokens = 64
            )
            val resp = withTimeout(18_000L) { probe.generateContent("Reply with OK.") }
            val elapsed = System.currentTimeMillis() - start
            val txt = resp.text.orEmpty()
            if (txt.isNotBlank()) true to "Firebase Gemini ($FIREBASE_PRIMARY_MODEL) • ${elapsed}ms"
            else false to "Empty response from Firebase Gemini"
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) false to "Firebase AI timed out"
            else throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Connection failed"
            if (isAppCheckFailureMessage(msg)) {
                false to "App Check rejected on sideloaded APK — add API Key in Model Manager"
            } else {
                false to msg
            }
        }
    }

    suspend fun planVisionOrTaskAction(
        userCommand: String,
        screenContext: String,
        activePackage: String,
        imageBitmap: Bitmap? = null,
        language: AssistantLanguage = AssistantLanguage.AUTO,
        routingConfig: AiRoutingRequestConfig = AiRoutingRequestConfig()
    ): GeminiActionPlan {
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

        val buffer = StringBuilder()
        var errMsg: String? = null
        streamChat(
            systemInstruction = sys,
            history = emptyList(),
            userPrompt = promptText,
            imageBitmap = imageBitmap,
            temperature = 0.25f,
            maxTokens = 2200,
            routingConfig = routingConfig
        ).collect { ev ->
            when (ev) {
                is AiStreamEvent.Delta -> buffer.append(ev.textChunk)
                is AiStreamEvent.Completed -> if (buffer.isEmpty()) buffer.append(ev.fullText)
                is AiStreamEvent.Error -> errMsg = ev.message
            }
        }

        return if (errMsg != null && buffer.isEmpty()) {
            GeminiActionPlan("ANSWER_ONLY", "", "", errMsg ?: "AI planner unavailable.")
        } else {
            parseActionPlanJson(buffer.toString())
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

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private fun isAppCheckFailureMessage(msg: String?): Boolean {
        val lower = msg.orEmpty().lowercase()
        return "app check" in lower || "appcheck" in lower || "403" in lower || "unauthenticated" in lower
    }
}

data class GeminiActionPlan(
    val actionType: String,
    val target: String,
    val codeOrText: String,
    val spokenReply: String
)
