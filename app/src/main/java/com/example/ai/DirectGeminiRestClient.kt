package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.security.SecureCredentialStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.InterruptedIOException
import java.io.OutputStreamWriter
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

sealed interface DirectRestAttempt {
    data class Success(
        val fullText: String,
        val modelUsed: String,
        val displayModelName: String
    ) : DirectRestAttempt

    data class Failure(
        val message: String,
        val category: AiErrorCategory,
        val shouldRefreshModelsCache: Boolean = false
    ) : DirectRestAttempt
}

sealed interface SingleModelCallResult {
    data class Ok(val text: String) : SingleModelCallResult
    data class Err(
        val httpCode: Int,
        val category: AiErrorCategory,
        val message: String,
        val canFallbackToNextModel: Boolean
    ) : SingleModelCallResult
}

fun interface GeminiStreamExecutor {
    suspend fun executeStream(
        apiKey: String,
        modelSlug: String,
        payloadJson: String,
        timeoutMs: Int,
        onDelta: suspend (String) -> Unit
    ): SingleModelCallResult
}

fun interface GeminiUnaryExecutor {
    suspend fun executeUnary(
        apiKey: String,
        modelSlug: String,
        payloadJson: String,
        timeoutMs: Int
    ): SingleModelCallResult
}

private const val REST_TAG = "DirectGeminiRest"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
const val DEFAULT_GEMINI_TIMEOUT_MS = 60_000

class DirectGeminiRestClient(
    private val streamExecutor: GeminiStreamExecutor? = null,
    private val unaryExecutor: GeminiUnaryExecutor? = null,
    private val connectivityProbe: ConnectivityProbe = AlwaysOnlineProbe,
    private val delayFn: suspend (Long) -> Unit = { delay(it) }
) {
    private val resolvedStreamExecutor: GeminiStreamExecutor =
        streamExecutor ?: HttpGeminiStreamExecutor(connectivityProbe)
    private val resolvedUnaryExecutor: GeminiUnaryExecutor =
        unaryExecutor ?: HttpGeminiUnaryExecutor(connectivityProbe)

    suspend fun streamWithModelFallback(
        apiKey: String,
        models: List<DiscoveredGeminiModel>,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.65f,
        maxTokens: Int = 2200,
        timeoutMs: Int = DEFAULT_GEMINI_TIMEOUT_MS,
        onDelta: suspend (String) -> Unit
    ): DirectRestAttempt {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return DirectRestAttempt.Failure(
                message = "No Google Gemini API key configured. Add your key in Settings.",
                category = AiErrorCategory.INVALID_KEY
            )
        }
        if (models.isEmpty()) {
            return DirectRestAttempt.Failure(
                message = "No eligible Gemini models discovered for this API key.",
                category = AiErrorCategory.MODEL_UNAVAILABLE,
                shouldRefreshModelsCache = true
            )
        }

        val payloadJson = buildRequestPayload(
            systemInstruction = systemInstruction,
            history = trimHistorySafely(history),
            userPrompt = userPrompt,
            imageBitmap = imageBitmap,
            temperature = temperature,
            maxTokens = maxTokens
        )

        if (!connectivityProbe.isOnlineValidated()) {
            return DirectRestAttempt.Failure(
                message = "No validated internet connection. Connect to Wi-Fi or mobile data and tap Retry.",
                category = AiErrorCategory.NO_INTERNET
            )
        }

        var lastFailure: SingleModelCallResult.Err? = null
        var fallbackTriggerCount = 0

        for (model in models) {
            currentCoroutineContext().ensureActive()
            var emittedAny = false
            val res = OnlineBackoffPolicy.runWithBackoff(
                connectivityProbe = connectivityProbe,
                delayFn = delayFn,
                isTransientFailure = { candidate ->
                    candidate is SingleModelCallResult.Err &&
                        !emittedAny &&
                        (candidate.category == AiErrorCategory.TIMEOUT ||
                            candidate.category == AiErrorCategory.NETWORK_OR_SERVER ||
                            (candidate.category == AiErrorCategory.NO_INTERNET && connectivityProbe.isOnlineValidated()))
                },
                isConnectionError = { candidate ->
                    candidate is SingleModelCallResult.Err &&
                        (candidate.category == AiErrorCategory.NO_INTERNET ||
                            candidate.category == AiErrorCategory.NETWORK_OR_SERVER)
                },
                onOfflineFastFail = {
                    SingleModelCallResult.Err(
                        httpCode = 0,
                        category = AiErrorCategory.NO_INTERNET,
                        message = "Internet connection dropped. Reconnect and tap Retry.",
                        canFallbackToNextModel = false
                    )
                }
            ) {
                emittedAny = false
                try {
                    withTimeout(timeoutMs.toLong().coerceAtLeast(10_000L)) {
                        resolvedStreamExecutor.executeStream(
                            apiKey = cleanKey,
                            modelSlug = model.slug,
                            payloadJson = payloadJson,
                            timeoutMs = timeoutMs,
                            onDelta = { delta ->
                                emittedAny = true
                                onDelta(delta)
                            }
                        )
                    }
                } catch (_: TimeoutCancellationException) {
                    SingleModelCallResult.Err(
                        httpCode = 0,
                        category = AiErrorCategory.TIMEOUT,
                        message = "Request timed out after ${timeoutMs / 1000} seconds. Check your connection and retry.",
                        canFallbackToNextModel = !emittedAny
                    )
                }
            }

            when (res) {
                is SingleModelCallResult.Ok -> {
                    return DirectRestAttempt.Success(
                        fullText = res.text,
                        modelUsed = model.slug,
                        displayModelName = model.displayName
                    )
                }
                is SingleModelCallResult.Err -> {
                    val normalizedErr = if (res.category == AiErrorCategory.NO_INTERNET && connectivityProbe.isOnlineValidated()) {
                        res.copy(
                            category = AiErrorCategory.NETWORK_OR_SERVER,
                            message = "Temporary network hiccup while online. Tap Retry.",
                            canFallbackToNextModel = true
                        )
                    } else {
                        res
                    }
                    lastFailure = normalizedErr
                    Log.w(REST_TAG, "Model ${model.slug} failed (${normalizedErr.category})")
                    if (normalizedErr.category == AiErrorCategory.INVALID_KEY ||
                        normalizedErr.category == AiErrorCategory.NO_INTERNET ||
                        normalizedErr.category == AiErrorCategory.SAFETY_BLOCKED
                    ) {
                        return DirectRestAttempt.Failure(
                            message = normalizedErr.message,
                            category = normalizedErr.category,
                            shouldRefreshModelsCache = false
                        )
                    }
                    if (!emittedAny && normalizedErr.canFallbackToNextModel) {
                        fallbackTriggerCount++
                        continue
                    }
                    return DirectRestAttempt.Failure(
                        message = normalizedErr.message,
                        category = normalizedErr.category,
                        shouldRefreshModelsCache = normalizedErr.category == AiErrorCategory.MODEL_UNAVAILABLE
                    )
                }
            }
        }

        val finalErr = lastFailure
        return DirectRestAttempt.Failure(
            message = finalErr?.message ?: "All available Gemini models failed to respond.",
            category = finalErr?.category ?: AiErrorCategory.MODEL_UNAVAILABLE,
            shouldRefreshModelsCache = fallbackTriggerCount > 0
        )
    }

    suspend fun generateUnaryWithModelFallback(
        apiKey: String,
        models: List<DiscoveredGeminiModel>,
        systemInstruction: String,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.25f,
        maxTokens: Int = 2048,
        timeoutMs: Int = DEFAULT_GEMINI_TIMEOUT_MS
    ): DirectRestAttempt {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return DirectRestAttempt.Failure(
                message = "No Google Gemini API key configured.",
                category = AiErrorCategory.INVALID_KEY
            )
        }
        if (models.isEmpty()) {
            return DirectRestAttempt.Failure(
                message = "No eligible Gemini models available.",
                category = AiErrorCategory.MODEL_UNAVAILABLE,
                shouldRefreshModelsCache = true
            )
        }

        val payloadJson = buildRequestPayload(
            systemInstruction = systemInstruction,
            history = emptyList(),
            userPrompt = userPrompt,
            imageBitmap = imageBitmap,
            temperature = temperature,
            maxTokens = maxTokens
        )

        if (!connectivityProbe.isOnlineValidated()) {
            return DirectRestAttempt.Failure(
                message = "No validated internet connection. Connect to Wi-Fi or mobile data and tap Retry.",
                category = AiErrorCategory.NO_INTERNET
            )
        }

        var lastFailure: SingleModelCallResult.Err? = null
        var fallbackHits = 0

        for (model in models) {
            currentCoroutineContext().ensureActive()
            val res = OnlineBackoffPolicy.runWithBackoff(
                connectivityProbe = connectivityProbe,
                delayFn = delayFn,
                isTransientFailure = { candidate ->
                    candidate is SingleModelCallResult.Err &&
                        (candidate.category == AiErrorCategory.TIMEOUT ||
                            candidate.category == AiErrorCategory.NETWORK_OR_SERVER ||
                            (candidate.category == AiErrorCategory.NO_INTERNET && connectivityProbe.isOnlineValidated()))
                },
                isConnectionError = { candidate ->
                    candidate is SingleModelCallResult.Err &&
                        (candidate.category == AiErrorCategory.NO_INTERNET ||
                            candidate.category == AiErrorCategory.NETWORK_OR_SERVER)
                },
                onOfflineFastFail = {
                    SingleModelCallResult.Err(
                        httpCode = 0,
                        category = AiErrorCategory.NO_INTERNET,
                        message = "Internet connection unavailable. Reconnect and tap Retry.",
                        canFallbackToNextModel = false
                    )
                }
            ) {
                try {
                    withTimeout(timeoutMs.toLong().coerceAtLeast(10_000L)) {
                        resolvedUnaryExecutor.executeUnary(cleanKey, model.slug, payloadJson, timeoutMs)
                    }
                } catch (_: TimeoutCancellationException) {
                    SingleModelCallResult.Err(
                        httpCode = 0,
                        category = AiErrorCategory.TIMEOUT,
                        message = "Server timed out after ${timeoutMs / 1000} seconds.",
                        canFallbackToNextModel = true
                    )
                }
            }

            when (res) {
                is SingleModelCallResult.Ok -> {
                    return DirectRestAttempt.Success(
                        fullText = res.text,
                        modelUsed = model.slug,
                        displayModelName = model.displayName
                    )
                }
                is SingleModelCallResult.Err -> {
                    val normalizedErr = if (res.category == AiErrorCategory.NO_INTERNET && connectivityProbe.isOnlineValidated()) {
                        res.copy(
                            category = AiErrorCategory.NETWORK_OR_SERVER,
                            message = "Temporary network hiccup while online. Tap Retry.",
                            canFallbackToNextModel = true
                        )
                    } else {
                        res
                    }
                    lastFailure = normalizedErr
                    if (normalizedErr.category == AiErrorCategory.INVALID_KEY ||
                        normalizedErr.category == AiErrorCategory.NO_INTERNET ||
                        normalizedErr.category == AiErrorCategory.SAFETY_BLOCKED
                    ) {
                        return DirectRestAttempt.Failure(normalizedErr.message, normalizedErr.category, false)
                    }
                    if (normalizedErr.canFallbackToNextModel) {
                        fallbackHits++
                        continue
                    }
                    return DirectRestAttempt.Failure(normalizedErr.message, normalizedErr.category, false)
                }
            }
        }

        val err = lastFailure
        return DirectRestAttempt.Failure(
            message = err?.message ?: "All available Gemini models failed to respond.",
            category = err?.category ?: AiErrorCategory.MODEL_UNAVAILABLE,
            shouldRefreshModelsCache = fallbackHits > 0
        )
    }

    suspend fun verifyKeyOnDiscoveredModels(
        apiKey: String,
        discoveredModels: List<DiscoveredGeminiModel>,
        timeoutMs: Int = 20_000
    ): ApiKeyTestResult {
        val clean = apiKey.trim()
        val masked = maskApiKey(clean)
        if (!AiProviderType.isLikelyGeminiApiKey(clean)) {
            return ApiKeyTestResult(
                maskedKey = masked,
                isWorking = false,
                errorCategory = AiErrorCategory.INVALID_KEY,
                isInvalidKey = true,
                detail = "API key looks incomplete. Paste the full Gemini API key (e.g. AIza... or AQ....)."
            )
        }

        val started = System.currentTimeMillis()
        val pingPayload = buildRequestPayload(
            systemInstruction = "Reply briefly.",
            history = emptyList(),
            userPrompt = "Reply with OK.",
            imageBitmap = null,
            temperature = 0.1f,
            maxTokens = 32
        )
        val probeRes = generateUnaryWithModelFallback(
            apiKey = clean,
            models = discoveredModels.take(4),
            systemInstruction = "Reply briefly.",
            userPrompt = "Reply with OK.",
            temperature = 0.1f,
            maxTokens = 32,
            timeoutMs = timeoutMs
        )
        val elapsed = System.currentTimeMillis() - started
        return when (probeRes) {
            is DirectRestAttempt.Success -> ApiKeyTestResult(
                maskedKey = masked,
                isWorking = true,
                modelUsed = probeRes.displayModelName,
                discoveredModelsCount = discoveredModels.size,
                latencyMs = elapsed,
                detail = "Connected • ${probeRes.displayModelName} (${elapsed}ms)"
            )
            is DirectRestAttempt.Failure -> ApiKeyTestResult(
                maskedKey = masked,
                isWorking = false,
                errorCategory = probeRes.category,
                isQuotaExceeded = probeRes.category == AiErrorCategory.QUOTA_EXCEEDED || probeRes.category == AiErrorCategory.RATE_LIMIT,
                isInvalidKey = probeRes.category == AiErrorCategory.INVALID_KEY,
                discoveredModelsCount = discoveredModels.size,
                latencyMs = elapsed,
                detail = probeRes.message
            )
        }
    }

    companion object {
        private const val MAX_HISTORY_TURNS = 14
        private const val MAX_HISTORY_CHARS = 24_000

        fun maskApiKey(raw: String): String = SecureCredentialStore.maskSecret(raw)

        fun trimHistorySafely(history: List<ChatTurn>): List<ChatTurn> {
            val recent = history.filter { it.content.isNotBlank() }.takeLast(MAX_HISTORY_TURNS)
            if (recent.isEmpty()) return emptyList()
            var runningChars = 0
            val keptReversed = mutableListOf<ChatTurn>()
            for (turn in recent.asReversed()) {
                val truncatedContent = turn.content.take(6_000)
                if (runningChars + truncatedContent.length > MAX_HISTORY_CHARS && keptReversed.isNotEmpty()) {
                    break
                }
                runningChars += truncatedContent.length
                keptReversed.add(turn.copy(content = truncatedContent))
            }
            return keptReversed.asReversed()
        }

        fun classifyHttpStatus(code: Int, rawBody: String): Pair<AiErrorCategory, String> {
            val parsedMsg = runCatching {
                JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
            }.getOrDefault("")
            val statusStr = runCatching {
                JSONObject(rawBody).optJSONObject("error")?.optString("status").orEmpty()
            }.getOrDefault("").lowercase()

            val combined = parsedMsg.ifBlank { rawBody }.trim()
            val lower = "$combined $statusStr".lowercase()

            val isQuotaWord = "resource_exhausted" in lower || "quota" in lower || "billing" in lower
            val isRateLimit = code == 429 && ("rate limit" in lower || "too many requests" in lower || "per minute" in lower || !isQuotaWord)

            if (isRateLimit) {
                return AiErrorCategory.RATE_LIMIT to "Rate limit reached. Tap Retry in a moment."
            }
            if (code == 429 || isQuotaWord) {
                return AiErrorCategory.QUOTA_EXCEEDED to "Free-tier quota reached for available models. Try again later or check your Google AI Studio quota."
            }
            val isInvalidKey = code == 401 ||
                (code == 400 && ("api key" in lower || "api_key" in lower || "invalid key" in lower)) ||
                (code == 403 && ("api key" in lower || "api_key" in lower || "permission" in lower || "denied" in lower || "disabled" in lower))
            if (isInvalidKey) {
                return AiErrorCategory.INVALID_KEY to "Your Gemini API key was rejected or is invalid. Verify your key in Settings."
            }
            val isModelUnavailable = code == 404 ||
                "not found" in lower ||
                "no longer available" in lower ||
                "not supported" in lower ||
                "model_not_found" in lower
            if (isModelUnavailable) {
                return AiErrorCategory.MODEL_UNAVAILABLE to "Current Gemini model is temporarily unavailable."
            }
            if (code in 500..599) {
                return AiErrorCategory.NETWORK_OR_SERVER to "Google Gemini servers are temporarily busy (HTTP $code). Tap Retry."
            }
            return AiErrorCategory.NETWORK_OR_SERVER to (combined.ifBlank { "Gemini API error (HTTP $code)." })
        }

        fun inspectSafetyBlock(rawJson: String): String? {
            return runCatching {
                val root = JSONObject(rawJson)
                val promptFeedback = root.optJSONObject("promptFeedback")
                val blockReason = promptFeedback?.optString("blockReason").orEmpty()
                if (blockReason.isNotBlank() && blockReason != "BLOCK_REASON_UNSPECIFIED") {
                    return@runCatching "This request was blocked by Gemini safety filters ($blockReason)."
                }
                val candidates = root.optJSONArray("candidates") ?: return@runCatching null
                if (candidates.length() == 0) return@runCatching null
                val finishReason = candidates.optJSONObject(0)?.optString("finishReason").orEmpty()
                when (finishReason) {
                    "SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII" ->
                        "Response stopped by Gemini safety filters ($finishReason). Rephrase your prompt and retry."
                    "RECITATION" ->
                        "Response blocked due to recitation policy. Ask in your own words."
                    else -> null
                }
            }.getOrNull()
        }

        fun extractTextFromResponseJson(rawJson: String): String = runCatching {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            buildString {
                for (i in 0 until parts.length()) {
                    val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                    if (t.isNotEmpty()) append(t)
                }
            }
        }.getOrDefault("")

        fun buildRequestPayload(
            systemInstruction: String,
            history: List<ChatTurn>,
            userPrompt: String,
            imageBitmap: Bitmap?,
            temperature: Float,
            maxTokens: Int
        ): String {
            val root = JSONObject()
            if (systemInstruction.isNotBlank()) {
                root.put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                )
            }
            val contents = JSONArray()
            history.forEach { turn ->
                if (turn.content.isNotBlank()) {
                    val roleName = if (turn.role == "assistant") "model" else "user"
                    contents.put(
                        JSONObject()
                            .put("role", roleName)
                            .put("parts", JSONArray().put(JSONObject().put("text", turn.content)))
                    )
                }
            }

            val userParts = JSONArray()
            if (imageBitmap != null) {
                val scaled = scaleForUpload(imageBitmap, 1024)
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                userParts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject().put("mimeType", "image/jpeg").put("data", b64)
                    )
                )
            }
            userParts.put(JSONObject().put("text", userPrompt.ifBlank { "Describe and explain this image clearly." }))
            contents.put(JSONObject().put("role", "user").put("parts", userParts))
            root.put("contents", contents)
            root.put(
                "generationConfig",
                JSONObject()
                    .put("temperature", temperature.coerceIn(0f, 1.5f).toDouble())
                    .put("maxOutputTokens", maxTokens.coerceIn(32, 8192))
            )
            return root.toString()
        }

        private fun scaleForUpload(src: Bitmap, maxDim: Int): Bitmap {
            val w = src.width
            val h = src.height
            if (w <= maxDim && h <= maxDim) return src
            val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
            return Bitmap.createScaledBitmap(
                src,
                (w * ratio).toInt().coerceAtLeast(1),
                (h * ratio).toInt().coerceAtLeast(1),
                true
            )
        }
    }
}

class HttpGeminiUnaryExecutor(
    private val connectivityProbe: ConnectivityProbe = AlwaysOnlineProbe
) : GeminiUnaryExecutor {
    override suspend fun executeUnary(
        apiKey: String,
        modelSlug: String,
        payloadJson: String,
        timeoutMs: Int
    ): SingleModelCallResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$GEMINI_API_BASE/$modelSlug:generateContent?key=$apiKey")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = minOf(timeoutMs, 20_000).coerceAtLeast(5_000)
                readTimeout = timeoutMs.coerceIn(5_000, 90_000)
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payloadJson)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                val safetyMsg = DirectGeminiRestClient.inspectSafetyBlock(body)
                if (safetyMsg != null) {
                    return SingleModelCallResult.Err(code, AiErrorCategory.SAFETY_BLOCKED, safetyMsg, false)
                }
                val extracted = DirectGeminiRestClient.extractTextFromResponseJson(body)
                if (extracted.isNotBlank()) {
                    SingleModelCallResult.Ok(extracted)
                } else {
                    SingleModelCallResult.Err(
                        code,
                        AiErrorCategory.EMPTY_RESPONSE,
                        "Gemini returned an empty response. Tap Retry.",
                        canFallbackToNextModel = true
                    )
                }
            } else {
                val (cat, msg) = DirectGeminiRestClient.classifyHttpStatus(code, body)
                SingleModelCallResult.Err(
                    httpCode = code,
                    category = cat,
                    message = msg,
                    canFallbackToNextModel = cat == AiErrorCategory.RATE_LIMIT ||
                        cat == AiErrorCategory.QUOTA_EXCEEDED ||
                        cat == AiErrorCategory.MODEL_UNAVAILABLE ||
                        code >= 500
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SocketTimeoutException) {
            SingleModelCallResult.Err(0, AiErrorCategory.TIMEOUT, "Server timed out after ${timeoutMs / 1000}s.", true)
        } catch (_: InterruptedIOException) {
            SingleModelCallResult.Err(0, AiErrorCategory.TIMEOUT, "Server timed out after ${timeoutMs / 1000}s.", true)
        } catch (_: UnknownHostException) {
            if (connectivityProbe.isOnlineValidated()) {
                SingleModelCallResult.Err(0, AiErrorCategory.NETWORK_OR_SERVER, "Temporary DNS or route hiccup while online.", true)
            } else {
                SingleModelCallResult.Err(0, AiErrorCategory.NO_INTERNET, "No internet connection. Connect to Wi-Fi or mobile data.", false)
            }
        } catch (_: ConnectException) {
            if (connectivityProbe.isOnlineValidated()) {
                SingleModelCallResult.Err(0, AiErrorCategory.NETWORK_OR_SERVER, "Temporary server connection reset while online.", true)
            } else {
                SingleModelCallResult.Err(0, AiErrorCategory.NO_INTERNET, "Cannot reach Gemini servers. Check internet connection.", false)
            }
        } catch (_: NoRouteToHostException) {
            if (connectivityProbe.isOnlineValidated()) {
                SingleModelCallResult.Err(0, AiErrorCategory.NETWORK_OR_SERVER, "Temporary routing error while online.", true)
            } else {
                SingleModelCallResult.Err(0, AiErrorCategory.NO_INTERNET, "No internet route available.", false)
            }
        } catch (e: Exception) {
            SingleModelCallResult.Err(
                httpCode = 0,
                category = AiErrorCategory.NETWORK_OR_SERVER,
                message = "Connection error (${e.javaClass.simpleName}). Tap Retry.",
                canFallbackToNextModel = true
            )
        } finally {
            conn?.disconnect()
        }
    }
}

class HttpGeminiStreamExecutor(
    private val connectivityProbe: ConnectivityProbe = AlwaysOnlineProbe
) : GeminiStreamExecutor {
    override suspend fun executeStream(
        apiKey: String,
        modelSlug: String,
        payloadJson: String,
        timeoutMs: Int,
        onDelta: suspend (String) -> Unit
    ): SingleModelCallResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$GEMINI_API_BASE/$modelSlug:streamGenerateContent?alt=sse&key=$apiKey")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = minOf(timeoutMs, 20_000).coerceAtLeast(5_000)
                readTimeout = timeoutMs.coerceIn(5_000, 90_000)
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "text/event-stream")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payloadJson)
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = (conn.errorStream ?: conn.inputStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val (cat, msg) = DirectGeminiRestClient.classifyHttpStatus(code, errBody)
                return SingleModelCallResult.Err(
                    httpCode = code,
                    category = cat,
                    message = msg,
                    canFallbackToNextModel = cat == AiErrorCategory.RATE_LIMIT ||
                        cat == AiErrorCategory.QUOTA_EXCEEDED ||
                        cat == AiErrorCategory.MODEL_UNAVAILABLE ||
                        code >= 500
                )
            }

            val sb = StringBuilder()
            var safetyBlockMsg: String? = null
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                var line: String? = reader.readLine()
                while (line != null) {
                    currentCoroutineContext().ensureActive()
                    val trimmed = line.trim()
                    if (trimmed.startsWith("data:")) {
                        val jsonPart = trimmed.removePrefix("data:").trim()
                        if (jsonPart.isNotEmpty() && jsonPart != "[DONE]") {
                            val block = DirectGeminiRestClient.inspectSafetyBlock(jsonPart)
                            if (block != null) {
                                safetyBlockMsg = block
                            }
                            val chunkText = DirectGeminiRestClient.extractTextFromResponseJson(jsonPart)
                            if (chunkText.isNotEmpty()) {
                                sb.append(chunkText)
                                onDelta(chunkText)
                            }
                        }
                    }
                    line = reader.readLine()
                }
            }

            val full = sb.toString()
            if (safetyBlockMsg != null && full.isBlank()) {
                return SingleModelCallResult.Err(200, AiErrorCategory.SAFETY_BLOCKED, safetyBlockMsg, false)
            }
            if (full.isNotBlank()) {
                SingleModelCallResult.Ok(full)
            } else {
                SingleModelCallResult.Err(
                    httpCode = 200,
                    category = AiErrorCategory.EMPTY_RESPONSE,
                    message = "Gemini returned an empty response. Tap Retry.",
                    canFallbackToNextModel = true
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SocketTimeoutException) {
            SingleModelCallResult.Err(0, AiErrorCategory.TIMEOUT, "Server timed out after ${timeoutMs / 1000}s.", true)
        } catch (_: InterruptedIOException) {
            SingleModelCallResult.Err(0, AiErrorCategory.TIMEOUT, "Server timed out after ${timeoutMs / 1000}s.", true)
        } catch (_: UnknownHostException) {
            if (connectivityProbe.isOnlineValidated()) {
                SingleModelCallResult.Err(0, AiErrorCategory.NETWORK_OR_SERVER, "Temporary DNS hiccup while online.", true)
            } else {
                SingleModelCallResult.Err(0, AiErrorCategory.NO_INTERNET, "No internet connection. Connect to Wi-Fi or mobile data.", false)
            }
        } catch (_: ConnectException) {
            if (connectivityProbe.isOnlineValidated()) {
                SingleModelCallResult.Err(0, AiErrorCategory.NETWORK_OR_SERVER, "Temporary connection reset while online.", true)
            } else {
                SingleModelCallResult.Err(0, AiErrorCategory.NO_INTERNET, "Cannot reach Gemini servers. Check internet connection.", false)
            }
        } catch (_: NoRouteToHostException) {
            if (connectivityProbe.isOnlineValidated()) {
                SingleModelCallResult.Err(0, AiErrorCategory.NETWORK_OR_SERVER, "Temporary routing error while online.", true)
            } else {
                SingleModelCallResult.Err(0, AiErrorCategory.NO_INTERNET, "No internet route available.", false)
            }
        } catch (e: Exception) {
            SingleModelCallResult.Err(
                httpCode = 0,
                category = AiErrorCategory.NETWORK_OR_SERVER,
                message = "Connection error (${e.javaClass.simpleName}). Tap Retry.",
                canFallbackToNextModel = true
            )
        } finally {
            conn?.disconnect()
        }
    }
}
