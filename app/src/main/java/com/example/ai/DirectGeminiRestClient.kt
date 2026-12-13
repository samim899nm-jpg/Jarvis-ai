package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.security.SecureCredentialStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

sealed interface DirectRestAttempt {
    data class Success(
        val fullText: String,
        val modelUsed: String,
        val keyIndexUsed: Int
    ) : DirectRestAttempt

    data class Failure(
        val message: String,
        val allQuotaExhausted: Boolean,
        val lastKeyIndex: Int
    ) : DirectRestAttempt
}

private const val REST_TAG = "DirectGeminiRest"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

val DIRECT_REST_MODELS = listOf(
    "gemini-2.5-flash",
    "gemini-2.5-pro",
    "gemini-2.5-flash-lite",
    "gemini-2.0-flash"
)

class DirectGeminiRestClient {

    fun buildKeyRotationOrder(totalKeys: Int, startIndex: Int): List<Int> {
        if (totalKeys <= 0) return emptyList()
        val safeStart = startIndex.coerceIn(0, totalKeys - 1)
        return (0 until totalKeys).map { offset -> (safeStart + offset) % totalKeys }
    }

    suspend fun streamWithKeyRotation(
        apiKeys: List<String>,
        startKeyIndex: Int,
        preferredModel: String = DIRECT_REST_MODELS.first(),
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.65f,
        maxTokens: Int = 2200,
        timeoutMs: Int = 25_000,
        onDelta: suspend (String) -> Unit,
        onKeyRotated: ((Int) -> Unit)? = null
    ): DirectRestAttempt {
        val cleanKeys = apiKeys.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanKeys.isEmpty()) {
            return DirectRestAttempt.Failure("No Gemini API key configured.", false, 0)
        }

        val modelsToTry = buildList {
            if (preferredModel.isNotBlank()) add(preferredModel)
            DIRECT_REST_MODELS.forEach { if (it !in this) add(it) }
        }
        val order = buildKeyRotationOrder(cleanKeys.size, startKeyIndex)
        val payloadJson = buildRequestPayload(
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            imageBitmap = imageBitmap,
            temperature = temperature,
            maxTokens = maxTokens
        )

        var lastError = "Unable to reach Gemini API."
        var quotaHits = 0

        for (keyIdx in order) {
            currentCoroutineContext().ensureActive()
            val apiKey = cleanKeys[keyIdx]
            var keyInvalid = false

            for (model in modelsToTry) {
                currentCoroutineContext().ensureActive()
                val res = executeSseStreamCall(apiKey, model, payloadJson, timeoutMs, onDelta)
                when (res) {
                    is SingleCallResult.Ok -> {
                        if (keyIdx != startKeyIndex) {
                            onKeyRotated?.invoke(keyIdx)
                        }
                        return DirectRestAttempt.Success(
                            fullText = res.text,
                            modelUsed = "$model (Key #${keyIdx + 1})",
                            keyIndexUsed = keyIdx
                        )
                    }
                    is SingleCallResult.HttpErr -> {
                        lastError = res.message
                        if (res.isQuota) {
                            quotaHits++
                            Log.w(REST_TAG, "Key #${keyIdx + 1} quota hit on $model")
                            continue
                        }
                        if (res.isInvalidKey) {
                            keyInvalid = true
                            break
                        }
                        if (res.isModelNotFound || res.code >= 500 || res.code == 0) continue
                        break
                    }
                }
            }
            if (keyInvalid) continue
        }

        val allQuota = quotaHits > 0
        return DirectRestAttempt.Failure(
            message = if (allQuota) {
                "Quota limit reached across ${cleanKeys.size} Gemini key(s)."
            } else {
                lastError
            },
            allQuotaExhausted = allQuota,
            lastKeyIndex = order.lastOrNull() ?: 0
        )
    }

    suspend fun generateUnaryWithKeyRotation(
        apiKeys: List<String>,
        startKeyIndex: Int,
        preferredModel: String = DIRECT_REST_MODELS.first(),
        systemInstruction: String,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.25f,
        maxTokens: Int = 2048,
        timeoutMs: Int = 22_000,
        onKeyRotated: ((Int) -> Unit)? = null
    ): DirectRestAttempt {
        val cleanKeys = apiKeys.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanKeys.isEmpty()) {
            return DirectRestAttempt.Failure("No Gemini API key configured.", false, 0)
        }
        val modelsToTry = buildList {
            if (preferredModel.isNotBlank()) add(preferredModel)
            DIRECT_REST_MODELS.forEach { if (it !in this) add(it) }
        }
        val order = buildKeyRotationOrder(cleanKeys.size, startKeyIndex)
        val payloadJson = buildRequestPayload(
            systemInstruction = systemInstruction,
            history = emptyList(),
            userPrompt = userPrompt,
            imageBitmap = imageBitmap,
            temperature = temperature,
            maxTokens = maxTokens
        )

        var lastError = "Gemini API request failed."
        var quotaHits = 0

        for (keyIdx in order) {
            currentCoroutineContext().ensureActive()
            val apiKey = cleanKeys[keyIdx]
            for (model in modelsToTry) {
                currentCoroutineContext().ensureActive()
                val res = executeUnaryCall(apiKey, model, payloadJson, timeoutMs)
                when (res) {
                    is SingleCallResult.Ok -> {
                        if (keyIdx != startKeyIndex) {
                            onKeyRotated?.invoke(keyIdx)
                        }
                        return DirectRestAttempt.Success(
                            fullText = res.text,
                            modelUsed = "$model (Key #${keyIdx + 1})",
                            keyIndexUsed = keyIdx
                        )
                    }
                    is SingleCallResult.HttpErr -> {
                        lastError = res.message
                        if (res.isQuota) {
                            quotaHits++
                            continue
                        }
                        if (res.isInvalidKey) break
                        if (res.isModelNotFound || res.code >= 500 || res.code == 0) continue
                        break
                    }
                }
            }
        }

        return DirectRestAttempt.Failure(
            message = if (quotaHits > 0) "All configured keys reached quota limit." else lastError,
            allQuotaExhausted = quotaHits > 0,
            lastKeyIndex = order.lastOrNull() ?: 0
        )
    }

    suspend fun testSingleApiKey(
        apiKey: String,
        credentialId: String = "",
        preferredModel: String = DIRECT_REST_MODELS.first(),
        timeoutMs: Int = 18_000
    ): ApiKeyTestResult {
        val clean = apiKey.trim()
        val masked = maskApiKey(clean)
        if (clean.length < 20) {
            return ApiKeyTestResult(
                credentialId = credentialId,
                maskedKey = masked,
                isWorking = false,
                isQuotaExceeded = false,
                isInvalidKey = true,
                modelUsed = "",
                detail = "Key appears incomplete (must be at least 20 characters)."
            )
        }

        val payload = buildRequestPayload(
            systemInstruction = "You are JARVIS.",
            history = emptyList(),
            userPrompt = "Reply with OK.",
            imageBitmap = null,
            temperature = 0.2f,
            maxTokens = 64
        )
        val models = buildList {
            if (preferredModel.isNotBlank()) add(preferredModel)
            DIRECT_REST_MODELS.forEach { if (it !in this) add(it) }
        }

        var lastErr = "Connection failed"
        var sawQuota = false
        var sawInvalid = false
        val started = System.currentTimeMillis()

        for (model in models) {
            when (val res = executeUnaryCall(clean, model, payload, timeoutMs)) {
                is SingleCallResult.Ok -> {
                    val elapsed = System.currentTimeMillis() - started
                    return ApiKeyTestResult(
                        credentialId = credentialId,
                        maskedKey = masked,
                        isWorking = true,
                        isQuotaExceeded = false,
                        isInvalidKey = false,
                        modelUsed = model,
                        latencyMs = elapsed,
                        detail = "Verified on $model (${elapsed}ms)"
                    )
                }
                is SingleCallResult.HttpErr -> {
                    lastErr = res.message
                    if (res.isQuota) {
                        sawQuota = true
                        continue
                    }
                    if (res.isInvalidKey) {
                        sawInvalid = true
                        break
                    }
                    if (res.isModelNotFound || res.code >= 500 || res.code == 0) continue
                }
            }
        }

        return ApiKeyTestResult(
            credentialId = credentialId,
            maskedKey = masked,
            isWorking = false,
            isQuotaExceeded = sawQuota,
            isInvalidKey = sawInvalid,
            modelUsed = "",
            latencyMs = System.currentTimeMillis() - started,
            detail = lastErr
        )
    }

    private sealed interface SingleCallResult {
        data class Ok(val text: String) : SingleCallResult
        data class HttpErr(
            val code: Int,
            val message: String,
            val isQuota: Boolean,
            val isInvalidKey: Boolean,
            val isModelNotFound: Boolean
        ) : SingleCallResult
    }

    private fun executeUnaryCall(
        apiKey: String,
        model: String,
        payloadJson: String,
        timeoutMs: Int
    ): SingleCallResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$GEMINI_API_BASE/$model:generateContent?key=$apiKey")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs.coerceIn(5_000, 120_000)
                readTimeout = timeoutMs.coerceIn(5_000, 120_000)
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payloadJson)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                val extracted = extractTextFromResponseJson(body)
                if (extracted.isNotBlank()) SingleCallResult.Ok(extracted)
                else SingleCallResult.HttpErr(code, "Empty response from $model", false, false, false)
            } else {
                classifyHttpError(code, body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SingleCallResult.HttpErr(0, e.localizedMessage ?: "Network error", false, false, false)
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun executeSseStreamCall(
        apiKey: String,
        model: String,
        payloadJson: String,
        timeoutMs: Int,
        onDelta: suspend (String) -> Unit
    ): SingleCallResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$GEMINI_API_BASE/$model:streamGenerateContent?alt=sse&key=$apiKey")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs.coerceIn(5_000, 120_000)
                readTimeout = (timeoutMs + 10_000).coerceIn(8_000, 140_000)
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
                val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                return classifyHttpError(code, errBody)
            }

            val sb = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                var line: String? = reader.readLine()
                while (line != null) {
                    currentCoroutineContext().ensureActive()
                    val trimmed = line.trim()
                    if (trimmed.startsWith("data:")) {
                        val jsonPart = trimmed.removePrefix("data:").trim()
                        if (jsonPart.isNotEmpty() && jsonPart != "[DONE]") {
                            val chunkText = extractTextFromResponseJson(jsonPart)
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
            if (full.isNotBlank()) SingleCallResult.Ok(full)
            else SingleCallResult.HttpErr(200, "Gemini $model returned an empty stream.", false, false, false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SingleCallResult.HttpErr(0, e.localizedMessage ?: "Network error", false, false, false)
        } finally {
            conn?.disconnect()
        }
    }

    private fun classifyHttpError(code: Int, rawBody: String): SingleCallResult.HttpErr {
        val parsedMsg = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        val combined = parsedMsg.ifBlank { rawBody }.trim()
        val lower = combined.lowercase()

        val isQuota = code == 429 || "resource_exhausted" in lower || "quota" in lower || "rate limit" in lower
        val isInvalid = !isQuota && (
            code == 401 ||
                (code == 400 && ("api key" in lower || "api_key" in lower || "invalid key" in lower)) ||
                (code == 403 && ("api key" in lower || "api_key" in lower || "permission" in lower || "denied" in lower || "disabled" in lower))
            )
        val isNotFound = code == 404 || "not found" in lower
        return SingleCallResult.HttpErr(
            code = code,
            message = combined.ifBlank { "HTTP $code error from Gemini API." },
            isQuota = isQuota,
            isInvalidKey = isInvalid,
            isModelNotFound = isNotFound
        )
    }

    private fun extractTextFromResponseJson(rawJson: String): String = runCatching {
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

    private fun buildRequestPayload(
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
        history.takeLast(12).forEach { turn ->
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
                .put("maxOutputTokens", maxTokens.coerceIn(64, 8192))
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

    companion object {
        fun maskApiKey(raw: String): String = SecureCredentialStore.maskSecret(raw)
    }
}
