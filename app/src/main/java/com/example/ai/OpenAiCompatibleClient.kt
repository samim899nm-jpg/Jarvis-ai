package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import com.example.security.SecureCredentialStore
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

sealed interface OpenAiAttempt {
    data class Success(val fullText: String, val modelUsed: String) : OpenAiAttempt
    data class Failure(
        val message: String,
        val isQuota: Boolean,
        val isInvalidKey: Boolean,
        val isModelNotFound: Boolean
    ) : OpenAiAttempt
}

class OpenAiCompatibleClient {

    suspend fun streamChatCompletion(
        baseUrl: String,
        apiKey: String,
        modelSlug: String,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.65f,
        maxTokens: Int = 2200,
        timeoutMs: Int = 25_000,
        isOpenRouter: Boolean = false,
        onDelta: suspend (String) -> Unit
    ): OpenAiAttempt {
        val cleanBase = normalizeBaseUrl(baseUrl)
        if (cleanBase.isBlank()) {
            return OpenAiAttempt.Failure("Endpoint base URL is empty.", false, false, false)
        }
        val payload = buildChatPayload(
            modelSlug = modelSlug,
            systemInstruction = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            imageBitmap = imageBitmap,
            temperature = temperature,
            maxTokens = maxTokens,
            stream = true
        )
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$cleanBase/chat/completions")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs.coerceIn(5_000, 120_000)
                readTimeout = (timeoutMs + 10_000).coerceIn(8_000, 140_000)
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "text/event-stream")
                if (apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                }
                if (isOpenRouter) {
                    setRequestProperty("HTTP-Referer", "https://jarvis-v3.local")
                    setRequestProperty("X-Title", "JARVIS AI V3.0")
                }
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                return classifyError(code, errBody)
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
                            val chunk = extractDeltaText(jsonPart)
                            if (chunk.isNotEmpty()) {
                                sb.append(chunk)
                                onDelta(chunk)
                            }
                        }
                    } else if (trimmed.startsWith("{") && sb.isEmpty()) {
                        // Some non-streaming OpenAI-compatible servers ignore stream=true and return single JSON
                        val unary = extractUnaryText(trimmed)
                        if (unary.isNotEmpty()) {
                            sb.append(unary)
                            onDelta(unary)
                        }
                    }
                    line = reader.readLine()
                }
            }
            val out = sb.toString()
            if (out.isNotBlank()) {
                OpenAiAttempt.Success(out, modelSlug)
            } else {
                OpenAiAttempt.Failure("Endpoint returned an empty stream for $modelSlug.", false, false, false)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            OpenAiAttempt.Failure(e.localizedMessage ?: "Network error reaching endpoint", false, false, false)
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun unaryChatCompletion(
        baseUrl: String,
        apiKey: String,
        modelSlug: String,
        systemInstruction: String,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.25f,
        maxTokens: Int = 1800,
        timeoutMs: Int = 25_000,
        isOpenRouter: Boolean = false
    ): OpenAiAttempt {
        val cleanBase = normalizeBaseUrl(baseUrl)
        if (cleanBase.isBlank()) {
            return OpenAiAttempt.Failure("Endpoint base URL is empty.", false, false, false)
        }
        val payload = buildChatPayload(
            modelSlug = modelSlug,
            systemInstruction = systemInstruction,
            history = emptyList(),
            userPrompt = userPrompt,
            imageBitmap = imageBitmap,
            temperature = temperature,
            maxTokens = maxTokens,
            stream = false
        )
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$cleanBase/chat/completions")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs.coerceIn(5_000, 120_000)
                readTimeout = timeoutMs.coerceIn(5_000, 120_000)
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                }
                if (isOpenRouter) {
                    setRequestProperty("HTTP-Referer", "https://jarvis-v3.local")
                    setRequestProperty("X-Title", "JARVIS AI V3.0")
                }
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                val text = extractUnaryText(body)
                if (text.isNotBlank()) {
                    OpenAiAttempt.Success(text, modelSlug)
                } else {
                    OpenAiAttempt.Failure("Empty response from $modelSlug", false, false, false)
                }
            } else {
                classifyError(code, body)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            OpenAiAttempt.Failure(e.localizedMessage ?: "Network error", false, false, false)
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun testCredential(
        credential: StoredApiCredential,
        modelSlug: String,
        timeoutMs: Int = 18_000
    ): ApiKeyTestResult {
        val masked = SecureCredentialStore.maskSecret(credential.apiKey)
        val baseUrl = credential.customBaseUrl.ifBlank { credential.providerType.defaultBaseUrl }
        val started = System.currentTimeMillis()
        val res = unaryChatCompletion(
            baseUrl = baseUrl,
            apiKey = credential.apiKey,
            modelSlug = modelSlug,
            systemInstruction = "Reply concisely.",
            userPrompt = "Reply with OK.",
            temperature = 0.1f,
            maxTokens = 32,
            timeoutMs = timeoutMs,
            isOpenRouter = credential.providerType == AiProviderType.OPENROUTER
        )
        val elapsed = System.currentTimeMillis() - started
        return when (res) {
            is OpenAiAttempt.Success -> ApiKeyTestResult(
                credentialId = credential.id,
                maskedKey = masked,
                isWorking = true,
                isQuotaExceeded = false,
                isInvalidKey = false,
                modelUsed = res.modelUsed,
                latencyMs = elapsed,
                detail = "Verified on ${res.modelUsed} (${elapsed}ms)"
            )
            is OpenAiAttempt.Failure -> ApiKeyTestResult(
                credentialId = credential.id,
                maskedKey = masked,
                isWorking = false,
                isQuotaExceeded = res.isQuota,
                isInvalidKey = res.isInvalidKey,
                modelUsed = modelSlug,
                latencyMs = elapsed,
                detail = res.message
            )
        }
    }

    private fun buildChatPayload(
        modelSlug: String,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap?,
        temperature: Float,
        maxTokens: Int,
        stream: Boolean
    ): String {
        val root = JSONObject()
        root.put("model", modelSlug)
        root.put("stream", stream)
        root.put("temperature", temperature.coerceIn(0f, 1.5f).toDouble())
        root.put("max_tokens", maxTokens.coerceIn(32, 8192))

        val messages = JSONArray()
        if (systemInstruction.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemInstruction))
        }
        history.takeLast(12).forEach { turn ->
            if (turn.content.isNotBlank()) {
                val role = if (turn.role == "assistant") "assistant" else "user"
                messages.put(JSONObject().put("role", role).put("content", turn.content))
            }
        }
        if (imageBitmap != null) {
            val contentParts = JSONArray()
            contentParts.put(
                JSONObject()
                    .put("type", "text")
                    .put("text", userPrompt.ifBlank { "Describe and analyze this image." })
            )
            val dataUrl = "data:image/jpeg;base64,${encodeBitmapJpeg(imageBitmap)}"
            contentParts.put(
                JSONObject()
                    .put("type", "image_url")
                    .put("image_url", JSONObject().put("url", dataUrl))
            )
            messages.put(JSONObject().put("role", "user").put("content", contentParts))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", userPrompt))
        }
        root.put("messages", messages)
        return root.toString()
    }

    private fun encodeBitmapJpeg(src: Bitmap): String {
        val maxDim = 1024
        val w = src.width
        val h = src.height
        val scaled = if (w <= maxDim && h <= maxDim) {
            src
        } else {
            val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
            Bitmap.createScaledBitmap(
                src,
                (w * ratio).toInt().coerceAtLeast(1),
                (h * ratio).toInt().coerceAtLeast(1),
                true
            )
        }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun extractDeltaText(jsonStr: String): String = runCatching {
        val root = JSONObject(jsonStr)
        val choices = root.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        val first = choices.optJSONObject(0) ?: return ""
        val delta = first.optJSONObject("delta")
        delta?.optString("content").orEmpty().ifEmpty {
            first.optJSONObject("message")?.optString("content").orEmpty()
        }
    }.getOrDefault("")

    private fun extractUnaryText(jsonStr: String): String = runCatching {
        val root = JSONObject(jsonStr)
        val choices = root.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        choices.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
    }.getOrDefault("")

    private fun classifyError(code: Int, rawBody: String): OpenAiAttempt.Failure {
        val parsed = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        val msg = parsed.ifBlank { rawBody }.trim().ifBlank { "HTTP $code from provider endpoint." }
        val lower = msg.lowercase()
        val isQuota = code == 429 || code == 402 || "quota" in lower || "rate limit" in lower || "credits" in lower
        val isInvalid = !isQuota && (code == 401 || code == 403 || "invalid api key" in lower || "unauthorized" in lower)
        val isNotFound = code == 404 || "not found" in lower || "no endpoints" in lower
        return OpenAiAttempt.Failure(msg, isQuota, isInvalid, isNotFound)
    }

    companion object {
        fun normalizeBaseUrl(url: String): String =
            url.trim().trimEnd('/')
    }
}
