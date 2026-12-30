package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * Unified dynamic model discovery & streaming client for non-Gemini API providers
 * (OpenAI, Groq, OpenRouter, DeepSeek, Mistral, Together, xAI, Cerebras, Perplexity,
 * Hugging Face, Cohere, and Anthropic Claude).
 *
 * Automatically picks the fastest top 3 compatible chat models and cancels slow-thinking
 * models if no visible answer text arrives within [firstTokenTimeoutMs], seamlessly trying
 * the next model in the pool.
 */
class MultiProviderAiClient(
    private val connectivityProbe: ConnectivityProbe = AlwaysOnlineProbe,
    private val firstTokenTimeoutMs: Long = FIRST_TOKEN_THINKING_TIMEOUT_MS
) {
    private val cachedModelsByKeyHash = LinkedHashMap<String, List<DiscoveredGeminiModel>>()

    fun getCachedModels(provider: AiProviderType, apiKey: String): List<DiscoveredGeminiModel> =
        synchronized(cachedModelsByKeyHash) { cachedModelsByKeyHash[cacheKey(provider, apiKey)].orEmpty() }

    fun clearCache() {
        synchronized(cachedModelsByKeyHash) { cachedModelsByKeyHash.clear() }
    }

    suspend fun discoverModels(
        provider: AiProviderType,
        apiKey: String,
        forceRefresh: Boolean = false,
        timeoutMs: Int = 15_000
    ): ModelDiscoveryOutcome = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext ModelDiscoveryOutcome(
                chatModels = emptyList(),
                ttsModels = emptyList(),
                fromCache = false,
                errorCategory = AiErrorCategory.INVALID_KEY,
                errorMessage = "API key is empty."
            )
        }
        val key = cacheKey(provider, cleanKey)
        if (!forceRefresh) {
            val cached = synchronized(cachedModelsByKeyHash) { cachedModelsByKeyHash[key] }
            if (!cached.isNullOrEmpty()) {
                return@withContext ModelDiscoveryOutcome(
                    chatModels = cached,
                    ttsModels = emptyList(),
                    fromCache = true
                )
            }
        }
        if (!connectivityProbe.isOnlineValidated()) {
            return@withContext ModelDiscoveryOutcome(
                chatModels = emptyList(),
                ttsModels = emptyList(),
                fromCache = false,
                errorCategory = AiErrorCategory.NO_INTERNET,
                errorMessage = "No internet connection. Connect and tap Retry."
            )
        }

        val discovered = when (provider) {
            AiProviderType.ANTHROPIC -> fetchAnthropicModels(provider, cleanKey, timeoutMs)
            AiProviderType.PERPLEXITY -> Result.success(
                listOf(
                    DiscoveredGeminiModel("sonar", "Perplexity Sonar", 1, 0, 0),
                    DiscoveredGeminiModel("sonar-pro", "Perplexity Sonar Pro", 1, 1, 0),
                    DiscoveredGeminiModel("sonar-reasoning", "Perplexity Sonar Reasoning", 1, 2, 0)
                )
            )
            else -> fetchOpenAiCompatibleModels(provider, cleanKey, timeoutMs)
        }

        discovered.fold(
            onSuccess = { raw ->
                val topModels = rankAndTrimTopModels(provider, raw, limit = 6)
                if (topModels.isEmpty()) {
                    ModelDiscoveryOutcome(
                        chatModels = emptyList(),
                        ttsModels = emptyList(),
                        fromCache = false,
                        errorCategory = AiErrorCategory.MODEL_UNAVAILABLE,
                        errorMessage = "No chat models found for your ${provider.shortName} key."
                    )
                } else {
                    synchronized(cachedModelsByKeyHash) { cachedModelsByKeyHash[key] = topModels }
                    ModelDiscoveryOutcome(
                        chatModels = topModels,
                        ttsModels = emptyList(),
                        fromCache = false
                    )
                }
            },
            onFailure = { err ->
                val msg = err.message.orEmpty()
                val cat = when {
                    msg.contains("401") || msg.contains("403") || msg.contains("invalid", true) -> AiErrorCategory.INVALID_KEY
                    msg.contains("429") -> AiErrorCategory.RATE_LIMIT
                    else -> AiErrorCategory.NETWORK_OR_SERVER
                }
                ModelDiscoveryOutcome(
                    chatModels = emptyList(),
                    ttsModels = emptyList(),
                    fromCache = false,
                    errorCategory = cat,
                    errorMessage = msg.ifBlank { "Could not connect to ${provider.shortName} API." }
                )
            }
        )
    }

    suspend fun validateAndConnect(
        provider: AiProviderType,
        apiKey: String,
        timeoutMs: Int = 18_000
    ): KeyValidationOutcome {
        val started = System.currentTimeMillis()
        val masked = DirectGeminiRestClient.maskApiKey(apiKey)
        val discovery = discoverModels(provider, apiKey, forceRefresh = true, timeoutMs = timeoutMs)
        if (discovery.chatModels.isEmpty()) {
            val cat = discovery.errorCategory ?: AiErrorCategory.MODEL_UNAVAILABLE
            return KeyValidationOutcome(
                isValid = false,
                discoveredChatModels = emptyList(),
                discoveredTtsModels = emptyList(),
                activeModel = null,
                testResult = ApiKeyTestResult(
                    maskedKey = masked,
                    isWorking = false,
                    errorCategory = cat,
                    isInvalidKey = cat == AiErrorCategory.INVALID_KEY,
                    detail = discovery.errorMessage ?: "Could not verify ${provider.shortName} API key."
                )
            )
        }

        val topPool = discovery.chatModels.take(3)
        var connectedModel: DiscoveredGeminiModel? = null
        var lastError = ""
        var lastCat: AiErrorCategory? = null

        for (model in topPool) {
            val probeRes = runCatching {
                withTimeout(minOf(firstTokenTimeoutMs, 10_000L)) {
                    streamSingleModel(
                        provider = provider,
                        apiKey = apiKey,
                        modelSlug = model.slug,
                        systemInstruction = "Reply with only OK.",
                        history = emptyList(),
                        userPrompt = "ping",
                        imageBitmap = null,
                        temperature = 0f,
                        maxTokens = 16,
                        timeoutMs = 10_000,
                        onDelta = {}
                    )
                }
            }.getOrElse { ex ->
                if (ex is CancellationException && ex !is TimeoutCancellationException) throw ex
                SingleModelCallResult.Err(0, AiErrorCategory.TIMEOUT, "${model.displayName} responded too slowly.", true)
            }
            if (probeRes is SingleModelCallResult.Ok) {
                connectedModel = model
                break
            } else if (probeRes is SingleModelCallResult.Err) {
                lastError = probeRes.message
                lastCat = probeRes.category
                if (probeRes.category == AiErrorCategory.INVALID_KEY) {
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
                            detail = probeRes.message
                        )
                    )
                }
            }
        }

        val selected = connectedModel ?: if (lastCat == AiErrorCategory.RATE_LIMIT || lastCat == AiErrorCategory.TIMEOUT) {
            topPool.first()
        } else {
            null
        }
        val latency = System.currentTimeMillis() - started
        return if (selected != null) {
            val poolNames = topPool.joinToString(" → ") { it.displayName }
            KeyValidationOutcome(
                isValid = true,
                discoveredChatModels = discovery.chatModels,
                discoveredTtsModels = emptyList(),
                activeModel = selected,
                testResult = ApiKeyTestResult(
                    maskedKey = masked,
                    isWorking = true,
                    modelUsed = selected.displayName,
                    discoveredModelsCount = discovery.chatModels.size,
                    latencyMs = latency,
                    detail = "${provider.shortName} connected • Top 3: $poolNames"
                )
            )
        } else {
            KeyValidationOutcome(
                isValid = false,
                discoveredChatModels = discovery.chatModels,
                discoveredTtsModels = emptyList(),
                activeModel = null,
                testResult = ApiKeyTestResult(
                    maskedKey = masked,
                    isWorking = false,
                    errorCategory = lastCat ?: AiErrorCategory.MODEL_UNAVAILABLE,
                    detail = lastError.ifBlank { "${provider.shortName} models did not respond." }
                )
            )
        }
    }

    suspend fun streamWithFastFallback(
        provider: AiProviderType,
        apiKey: String,
        models: List<DiscoveredGeminiModel>,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.65f,
        maxTokens: Int = 2200,
        timeoutMs: Int = 45_000,
        onDelta: suspend (String) -> Unit
    ): DirectRestAttempt {
        val orderedPool = models.ifEmpty {
            return DirectRestAttempt.Failure(
                message = "No ${provider.shortName} models available for this key.",
                category = AiErrorCategory.MODEL_UNAVAILABLE,
                shouldRefreshModelsCache = true
            )
        }.take(6)

        val slowSlugs = mutableListOf<String>()
        var lastErr: SingleModelCallResult.Err? = null

        for (model in orderedPool) {
            currentCoroutineContext().ensureActive()
            var emittedVisible = false
            val res = try {
                val attemptTimeout = firstTokenTimeoutMs.coerceIn(3_000L, timeoutMs.toLong())
                val streamResult = runWithFirstTokenWatchdog(
                    firstTokenTimeoutMs = attemptTimeout,
                    totalTimeoutMs = timeoutMs.toLong().coerceAtLeast(attemptTimeout + 5_000L),
                    onDeltaForward = { chunk ->
                        emittedVisible = true
                        onDelta(chunk)
                    }
                ) { emitDelta ->
                    streamSingleModel(
                        provider = provider,
                        apiKey = apiKey,
                        modelSlug = model.slug,
                        systemInstruction = systemInstruction,
                        history = history,
                        userPrompt = userPrompt,
                        imageBitmap = imageBitmap,
                        temperature = temperature,
                        maxTokens = maxTokens,
                        timeoutMs = timeoutMs,
                        onDelta = { chunk ->
                            if (chunk.isNotEmpty()) {
                                emitDelta(chunk)
                            }
                        }
                    )
                }
                streamResult
            } catch (ce: CancellationException) {
                throw ce
            }

            when (res) {
                is SingleModelCallResult.Ok -> {
                    if (slowSlugs.isNotEmpty()) {
                        demoteModelsInCache(provider, apiKey, slowSlugs)
                    }
                    return DirectRestAttempt.Success(
                        fullText = res.text,
                        modelUsed = model.slug,
                        displayModelName = model.displayName,
                        quotaLimitedModelSlugs = slowSlugs.distinct()
                    )
                }
                is SingleModelCallResult.Err -> {
                    lastErr = res
                    if (res.category == AiErrorCategory.INVALID_KEY || res.category == AiErrorCategory.NO_INTERNET) {
                        return DirectRestAttempt.Failure(
                            message = res.message,
                            category = res.category,
                            quotaLimitedModelSlugs = slowSlugs.distinct()
                        )
                    }
                    if (!emittedVisible && res.canFallbackToNextModel) {
                        slowSlugs.add(model.slug)
                        continue
                    }
                    return DirectRestAttempt.Failure(
                        message = res.message,
                        category = res.category,
                        quotaLimitedModelSlugs = slowSlugs.distinct()
                    )
                }
            }
        }

        return DirectRestAttempt.Failure(
            message = lastErr?.message ?: "All ${provider.shortName} models timed out or failed.",
            category = lastErr?.category ?: AiErrorCategory.MODEL_UNAVAILABLE,
            shouldRefreshModelsCache = true,
            quotaLimitedModelSlugs = slowSlugs.distinct()
        )
    }

    private fun demoteModelsInCache(
        provider: AiProviderType,
        apiKey: String,
        slowSlugs: List<String>
    ) {
        val key = cacheKey(provider, apiKey)
        val blocked = slowSlugs.toSet()
        synchronized(cachedModelsByKeyHash) {
            val current = cachedModelsByKeyHash[key] ?: return
            val fast = current.filterNot { it.slug in blocked }
            val slow = current.filter { it.slug in blocked }
            if (fast.isNotEmpty()) {
                cachedModelsByKeyHash[key] = fast + slow
            }
        }
    }

    private suspend fun fetchAnthropicModels(
        provider: AiProviderType,
        apiKey: String,
        timeoutMs: Int
    ): Result<List<DiscoveredGeminiModel>> = runCatching {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("${provider.apiBaseUrl}/models")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = minOf(timeoutMs, 15_000)
                readTimeout = minOf(timeoutMs, 15_000)
                setRequestProperty("x-api-key", apiKey)
                setRequestProperty("anthropic-version", "2023-06-01")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream))
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("Anthropic HTTP $code: ${extractProviderError(body)}")
            }
            parseModelListJson(body)
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun fetchOpenAiCompatibleModels(
        provider: AiProviderType,
        apiKey: String,
        timeoutMs: Int
    ): Result<List<DiscoveredGeminiModel>> = runCatching {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("${provider.apiBaseUrl}/models")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = minOf(timeoutMs, 15_000)
                readTimeout = minOf(timeoutMs, 15_000)
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Accept", "application/json")
                if (provider == AiProviderType.OPENROUTER) {
                    setRequestProperty("HTTP-Referer", "https://github.com/samim899nm-jpg/Jarvis-ai")
                    setRequestProperty("X-Title", "Jarvis AI")
                }
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream))
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("${provider.shortName} HTTP $code: ${extractProviderError(body)}")
            }
            parseModelListJson(body)
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun streamSingleModel(
        provider: AiProviderType,
        apiKey: String,
        modelSlug: String,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap?,
        temperature: Float,
        maxTokens: Int,
        timeoutMs: Int,
        onDelta: suspend (String) -> Unit
    ): SingleModelCallResult = withContext(Dispatchers.IO) {
        if (provider == AiProviderType.ANTHROPIC) {
            return@withContext streamAnthropicModel(
                provider, apiKey, modelSlug, systemInstruction, history, userPrompt, temperature, maxTokens, timeoutMs, onDelta
            )
        }
        streamOpenAiCompatibleModel(
            provider, apiKey, modelSlug, systemInstruction, history, userPrompt, imageBitmap, temperature, maxTokens, timeoutMs, onDelta
        )
    }

    private suspend fun streamOpenAiCompatibleModel(
        provider: AiProviderType,
        apiKey: String,
        modelSlug: String,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap?,
        temperature: Float,
        maxTokens: Int,
        timeoutMs: Int,
        onDelta: suspend (String) -> Unit
    ): SingleModelCallResult {
        var conn: HttpURLConnection? = null
        return try {
            val endpoint = "${provider.apiBaseUrl}/chat/completions"
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = minOf(timeoutMs, 15_000)
                readTimeout = timeoutMs.coerceIn(10_000, 60_000)
                doOutput = true
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "text/event-stream")
                if (provider == AiProviderType.OPENROUTER) {
                    setRequestProperty("HTTP-Referer", "https://github.com/samim899nm-jpg/Jarvis-ai")
                    setRequestProperty("X-Title", "Jarvis AI")
                }
            }

            val payload = JSONObject().apply {
                put("model", modelSlug)
                put("stream", true)
                put("temperature", temperature.coerceIn(0f, 1.5f).toDouble())
                put("max_tokens", maxTokens.coerceIn(16, 4096))
                val msgs = JSONArray()
                if (systemInstruction.isNotBlank()) {
                    msgs.put(JSONObject().put("role", "system").put("content", systemInstruction))
                }
                history.takeLast(14).forEach { turn ->
                    if (turn.content.isNotBlank()) {
                        msgs.put(
                            JSONObject()
                                .put("role", if (turn.role == "assistant") "assistant" else "user")
                                .put("content", turn.content)
                        )
                    }
                }
                if (imageBitmap != null && provider in setOf(AiProviderType.OPENAI, AiProviderType.OPENROUTER, AiProviderType.XAI)) {
                    val b64 = encodeBitmapBase64(imageBitmap)
                    val contentParts = JSONArray()
                        .put(JSONObject().put("type", "text").put("text", userPrompt.ifBlank { "Analyze this image." }))
                        .put(
                            JSONObject()
                                .put("type", "image_url")
                                .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                        )
                    msgs.put(JSONObject().put("role", "user").put("content", contentParts))
                } else {
                    msgs.put(JSONObject().put("role", "user").put("content", userPrompt))
                }
                put("messages", msgs)
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = (conn.errorStream ?: conn.inputStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val msg = extractProviderError(errBody).ifBlank { "${provider.shortName} HTTP $code" }
                val cat = when (code) {
                    401, 403 -> AiErrorCategory.INVALID_KEY
                    429 -> AiErrorCategory.RATE_LIMIT
                    404 -> AiErrorCategory.MODEL_UNAVAILABLE
                    else -> if (code >= 500) AiErrorCategory.NETWORK_OR_SERVER else AiErrorCategory.MODEL_UNAVAILABLE
                }
                return SingleModelCallResult.Err(code, cat, msg, canFallbackToNextModel = cat != AiErrorCategory.INVALID_KEY)
            }

            val sb = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    currentCoroutineContext().ensureActive()
                    val trimmed = line.trim()
                    if (trimmed.startsWith("data:")) {
                        val jsonStr = trimmed.removePrefix("data:").trim()
                        if (jsonStr == "[DONE]") break
                        if (jsonStr.isNotEmpty()) {
                            val delta = extractOpenAiDelta(jsonStr)
                            if (delta.isNotEmpty()) {
                                sb.append(delta)
                                onDelta(delta)
                            }
                        }
                    }
                    line = reader.readLine()
                }
            }

            if (sb.isNotBlank()) {
                SingleModelCallResult.Ok(sb.toString())
            } else {
                SingleModelCallResult.Err(200, AiErrorCategory.EMPTY_RESPONSE, "${provider.shortName} returned an empty response.", true)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SocketTimeoutException) {
            SingleModelCallResult.Err(0, AiErrorCategory.TIMEOUT, "${provider.shortName} timed out.", true)
        } catch (e: Exception) {
            SingleModelCallResult.Err(0, AiErrorCategory.NETWORK_OR_SERVER, e.message ?: "Connection error.", true)
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun streamAnthropicModel(
        provider: AiProviderType,
        apiKey: String,
        modelSlug: String,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        temperature: Float,
        maxTokens: Int,
        timeoutMs: Int,
        onDelta: suspend (String) -> Unit
    ): SingleModelCallResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("${provider.apiBaseUrl}/messages").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = minOf(timeoutMs, 15_000)
                readTimeout = timeoutMs.coerceIn(10_000, 60_000)
                doOutput = true
                setRequestProperty("x-api-key", apiKey)
                setRequestProperty("anthropic-version", "2023-06-01")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "text/event-stream")
            }

            val payload = JSONObject().apply {
                put("model", modelSlug)
                put("stream", true)
                put("max_tokens", maxTokens.coerceIn(16, 4096))
                put("temperature", temperature.coerceIn(0f, 1.0f).toDouble())
                if (systemInstruction.isNotBlank()) put("system", systemInstruction)
                val msgs = JSONArray()
                history.takeLast(14).forEach { turn ->
                    if (turn.content.isNotBlank()) {
                        msgs.put(
                            JSONObject()
                                .put("role", if (turn.role == "assistant") "assistant" else "user")
                                .put("content", turn.content)
                        )
                    }
                }
                msgs.put(JSONObject().put("role", "user").put("content", userPrompt))
                put("messages", msgs)
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = (conn.errorStream ?: conn.inputStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val msg = extractProviderError(errBody).ifBlank { "Anthropic HTTP $code" }
                val cat = when (code) {
                    401, 403 -> AiErrorCategory.INVALID_KEY
                    429 -> AiErrorCategory.RATE_LIMIT
                    404 -> AiErrorCategory.MODEL_UNAVAILABLE
                    else -> AiErrorCategory.NETWORK_OR_SERVER
                }
                return SingleModelCallResult.Err(code, cat, msg, canFallbackToNextModel = cat != AiErrorCategory.INVALID_KEY)
            }

            val sb = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    currentCoroutineContext().ensureActive()
                    val trimmed = line.trim()
                    if (trimmed.startsWith("data:")) {
                        val jsonStr = trimmed.removePrefix("data:").trim()
                        if (jsonStr.isNotEmpty()) {
                            val delta = extractAnthropicDelta(jsonStr)
                            if (delta.isNotEmpty()) {
                                sb.append(delta)
                                onDelta(delta)
                            }
                        }
                    }
                    line = reader.readLine()
                }
            }

            if (sb.isNotBlank()) {
                SingleModelCallResult.Ok(sb.toString())
            } else {
                SingleModelCallResult.Err(200, AiErrorCategory.EMPTY_RESPONSE, "Anthropic returned an empty response.", true)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SocketTimeoutException) {
            SingleModelCallResult.Err(0, AiErrorCategory.TIMEOUT, "Anthropic timed out.", true)
        } catch (e: Exception) {
            SingleModelCallResult.Err(0, AiErrorCategory.NETWORK_OR_SERVER, e.message ?: "Connection error.", true)
        } finally {
            conn?.disconnect()
        }
    }

    private fun cacheKey(provider: AiProviderType, apiKey: String): String =
        "${provider.id}:${apiKey.trim().hashCode()}"

    private fun encodeBitmapBase64(bitmap: Bitmap): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    companion object {
        private val EXCLUDED_KEYWORDS = listOf(
            "embed", "whisper", "tts", "audio", "realtime", "moderation",
            "image", "dall-e", "sora", "transcribe", "rerank", "babbage", "davinci", "guard"
        )

        fun parseModelListJson(rawJson: String): List<DiscoveredGeminiModel> = runCatching {
            val root = JSONObject(rawJson)
            val data = root.optJSONArray("data") ?: JSONArray()
            buildList {
                for (i in 0 until data.length()) {
                    val obj = data.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isBlank()) continue
                    val lower = id.lowercase()
                    if (EXCLUDED_KEYWORDS.any { it in lower }) continue
                    val display = obj.optString("display_name")
                        .ifBlank { obj.optString("name") }
                        .ifBlank { id.substringAfterLast('/') }
                    add(
                        DiscoveredGeminiModel(
                            slug = id,
                            displayName = display,
                            versionMajor = 1,
                            versionMinor = 0,
                            versionPatch = 0
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

        /**
         * Scores discovered models so fast, non-stalling flagship chat models sit in the top 3
         * and slow deep-reasoning models are placed after them for faster first responses.
         */
        fun rankAndTrimTopModels(
            provider: AiProviderType,
            raw: List<DiscoveredGeminiModel>,
            limit: Int = 6
        ): List<DiscoveredGeminiModel> {
            return raw.distinctBy { it.slug }
                .sortedByDescending { model ->
                    val s = model.slug.lowercase()
                    var score = 0
                    if (s.contains("mini") || s.contains("flash") || s.contains("instant") || s.contains("fast") || s.contains("haiku")) score += 40
                    if (s.contains("chat") || s.contains("instruct") || s.contains("turbo") || s.contains("sonnet")) score += 30
                    if (s.contains("free")) score += 25
                    if (s.contains("gpt-4o") || s.contains("gpt-4.1") || s.contains("gpt-5")) score += 35
                    if (s.contains("llama-3.3") || s.contains("llama-4") || s.contains("deepseek-chat") || s.contains("qwen") || s.contains("grok")) score += 28
                    if (s.contains("mistral-small") || s.contains("mistral-large") || s.contains("command-r")) score += 22
                    // Deprioritize slow deep-thinking models slightly so snappy chat responds first
                    if (s.contains("o1") || s.contains("o3") || s.contains("reasoner") || s.contains("thinking") || s.contains("r1")) score -= 20
                    if (provider == AiProviderType.GROQ && s.contains("70b")) score += 10
                    score
                }
                .take(limit)
        }

        fun extractOpenAiDelta(rawJson: String): String = runCatching {
            val root = JSONObject(rawJson)
            val choices = root.optJSONArray("choices") ?: return ""
            val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return ""
            delta.optString("content").orEmpty()
        }.getOrDefault("")

        fun extractAnthropicDelta(rawJson: String): String = runCatching {
            val root = JSONObject(rawJson)
            if (root.optString("type") == "content_block_delta") {
                val delta = root.optJSONObject("delta") ?: return ""
                if (delta.optString("type") == "text_delta") {
                    return delta.optString("text").orEmpty()
                }
            }
            ""
        }.getOrDefault("")

        fun extractProviderError(rawBody: String): String = runCatching {
            val root = JSONObject(rawBody)
            root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: root.optString("message").takeIf { it.isNotBlank() }
                ?: ""
        }.getOrDefault("")
    }
}
