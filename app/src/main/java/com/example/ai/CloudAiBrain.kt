package com.example.ai

import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

enum class AiProviderType(val id: String, val label: String) {
    GEMINI("gemini", "Google Gemini API"),
    OPENROUTER("openrouter", "OpenRouter Multi-Model"),
    LOCAL_HYBRID("local", "Local Allowlist (Offline)");

    companion object {
        fun fromId(id: String): AiProviderType =
            entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

data class AiModelOption(
    val id: String,
    val label: String,
    val supportsVision: Boolean
)

sealed interface AiStreamEvent {
    data class Delta(val textChunk: String) : AiStreamEvent
    data class Completed(val fullText: String, val latencyMs: Long) : AiStreamEvent
    data class Error(val message: String) : AiStreamEvent
}

data class KeyValidationResult(
    val isValid: Boolean,
    val message: String,
    val latencyMs: Long
)

data class ChatTurn(
    val role: String, // "user" or "assistant"
    val content: String
)

object AiModelCatalog {
    val geminiModels = listOf(
        AiModelOption("gemini-2.5-flash", "Gemini 2.5 Flash (Fast & Multimodal)", true),
        AiModelOption("gemini-2.5-pro", "Gemini 2.5 Pro (Deep Reasoning)", true),
        AiModelOption("gemini-2.0-flash", "Gemini 2.0 Flash", true)
    )

    val openRouterModels = listOf(
        AiModelOption("google/gemini-2.5-flash", "Gemini 2.5 Flash (OpenRouter)", true),
        AiModelOption("openai/gpt-4o-mini", "GPT-4o Mini (Vision & Fast)", true),
        AiModelOption("anthropic/claude-3.5-sonnet", "Claude 3.5 Sonnet (Coding & Vision)", true),
        AiModelOption("qwen/qwen-2.5-coder-32b-instruct", "Qwen 2.5 Coder 32B", false),
        AiModelOption("meta-llama/llama-3.3-70b-instruct:free", "Llama 3.3 70B Instruct", false)
    )
}

class CloudAiBrain {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun buildSystemInstruction(
        personality: AssistantPersonality,
        language: AssistantLanguage,
        extraContext: String = ""
    ): String {
        val langRule = when (language) {
            AssistantLanguage.BENGALI -> "Respond naturally in Bengali (বাংলা) unless code or technical identifiers require English."
            AssistantLanguage.HINDI -> "Respond naturally in Hindi (हिन्दी) unless code or technical identifiers require English."
            AssistantLanguage.ENGLISH -> "Respond naturally in clear English."
            AssistantLanguage.AUTO -> "Match the user's language automatically (Bengali, Hindi, or English)."
        }
        return buildString {
            append(personality.systemPromptDirective)
            append("\n")
            append(langRule)
            append("\nNever claim to execute system settings or read private user data unless confirmed by Android controller results.")
            if (extraContext.isNotBlank()) {
                append("\nContext:\n")
                append(extraContext.take(3500))
            }
        }
    }

    suspend fun testGeminiKey(apiKey: String, modelId: String = "gemini-2.5-flash"): KeyValidationResult =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) return@withContext KeyValidationResult(false, "API key is empty.", 0L)
            val start = System.currentTimeMillis()
            val bodyJson = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK.")))
                }))
                put("generationConfig", JSONObject().put("maxOutputTokens", 12))
            }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
            val req = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", cleanKey)
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    val elapsed = System.currentTimeMillis() - start
                    if (resp.isSuccessful) {
                        KeyValidationResult(true, "Gemini key verified (${resp.code}) in ${elapsed}ms.", elapsed)
                    } else {
                        val errBody = resp.body?.string().orEmpty()
                        val msg = parseErrorMessage(errBody, "HTTP ${resp.code}")
                        KeyValidationResult(false, "Gemini rejected key: $msg", elapsed)
                    }
                }
            }.getOrElse { e ->
                KeyValidationResult(false, "Connection failed: ${e.message ?: "Network error"}", System.currentTimeMillis() - start)
            }
        }

    suspend fun testOpenRouterKey(apiKey: String): KeyValidationResult =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) return@withContext KeyValidationResult(false, "API key is empty.", 0L)
            val start = System.currentTimeMillis()
            val req = Request.Builder()
                .url("https://openrouter.ai/api/v1/auth/key")
                .addHeader("Authorization", "Bearer $cleanKey")
                .get()
                .build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    val elapsed = System.currentTimeMillis() - start
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val label = runCatching {
                            JSONObject(body).optJSONObject("data")?.optString("label").orEmpty()
                        }.getOrDefault("")
                        val suffix = if (label.isNotBlank()) " ($label)" else ""
                        KeyValidationResult(true, "OpenRouter key verified$suffix in ${elapsed}ms.", elapsed)
                    } else {
                        KeyValidationResult(false, "OpenRouter rejected key: ${parseErrorMessage(body, "HTTP ${resp.code}")}", elapsed)
                    }
                }
            }.getOrElse { e ->
                KeyValidationResult(false, "Connection failed: ${e.message ?: "Network error"}", System.currentTimeMillis() - start)
            }
        }

    fun streamChat(
        provider: AiProviderType,
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBase64Jpeg: String? = null,
        temperature: Float = 0.65f,
        maxTokens: Int = 1536
    ): Flow<AiStreamEvent> = flow {
        val cleanKey = apiKey.trim()
        if (provider == AiProviderType.LOCAL_HYBRID || cleanKey.isBlank()) {
            emit(AiStreamEvent.Error("No active cloud API key configured for ${provider.label}."))
            return@flow
        }
        val start = System.currentTimeMillis()
        when (provider) {
            AiProviderType.GEMINI -> streamGemini(
                apiKey = cleanKey,
                modelId = modelId,
                systemInstruction = systemInstruction,
                history = history,
                userPrompt = userPrompt,
                imageBase64Jpeg = imageBase64Jpeg,
                temperature = temperature,
                maxTokens = maxTokens,
                startMs = start,
                emitEvent = { emit(it) }
            )
            AiProviderType.OPENROUTER -> streamOpenRouter(
                apiKey = cleanKey,
                modelId = modelId,
                systemInstruction = systemInstruction,
                history = history,
                userPrompt = userPrompt,
                imageBase64Jpeg = imageBase64Jpeg,
                temperature = temperature,
                maxTokens = maxTokens,
                startMs = start,
                emitEvent = { emit(it) }
            )
            AiProviderType.LOCAL_HYBRID -> Unit
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun streamGemini(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBase64Jpeg: String?,
        temperature: Float,
        maxTokens: Int,
        startMs: Long,
        emitEvent: suspend (AiStreamEvent) -> Unit
    ) {
        val contents = JSONArray()
        history.takeLast(12).forEach { turn ->
            contents.put(JSONObject().apply {
                put("role", if (turn.role == "assistant") "model" else "user")
                put("parts", JSONArray().put(JSONObject().put("text", turn.content)))
            })
        }
        val userParts = JSONArray().apply {
            if (!imageBase64Jpeg.isNullOrBlank()) {
                put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", imageBase64Jpeg)
                    })
                })
            }
            put(JSONObject().put("text", userPrompt))
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", userParts)
        })

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("temperature", temperature.toDouble())
                put("maxOutputTokens", maxTokens)
            })
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse")
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = parseErrorMessage(resp.body?.string().orEmpty(), "Gemini HTTP ${resp.code}")
                    emitEvent(AiStreamEvent.Error(err))
                    return
                }
                val body = resp.body ?: run {
                    emitEvent(AiStreamEvent.Error("Empty response stream."))
                    return
                }
                val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                val full = StringBuilder()
                reader.useLines { lines ->
                    for (line in lines) {
                        if (!line.startsWith("data:")) continue
                        val jsonStr = line.removePrefix("data:").trim()
                        if (jsonStr.isEmpty() || jsonStr == "[DONE]") continue
                        val chunk = extractGeminiDelta(jsonStr)
                        if (chunk.isNotEmpty()) {
                            full.append(chunk)
                            emitEvent(AiStreamEvent.Delta(chunk))
                        }
                    }
                }
                emitEvent(AiStreamEvent.Completed(full.toString(), System.currentTimeMillis() - startMs))
            }
        }.onFailure { e ->
            emitEvent(AiStreamEvent.Error(e.message ?: "Gemini network error"))
        }
    }

    private suspend fun streamOpenRouter(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBase64Jpeg: String?,
        temperature: Float,
        maxTokens: Int,
        startMs: Long,
        emitEvent: suspend (AiStreamEvent) -> Unit
    ) {
        val messages = JSONArray()
        messages.put(JSONObject().apply {
            put("role", "system")
            put("content", systemInstruction)
        })
        history.takeLast(12).forEach { turn ->
            messages.put(JSONObject().apply {
                put("role", if (turn.role == "assistant") "assistant" else "user")
                put("content", turn.content)
            })
        }
        val currentContent: Any = if (!imageBase64Jpeg.isNullOrBlank()) {
            JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", userPrompt))
                put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64Jpeg"))
                })
            }
        } else {
            userPrompt
        }
        messages.put(JSONObject().apply {
            put("role", "user")
            put("content", currentContent)
        })

        val payload = JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            put("temperature", temperature.toDouble())
            put("max_tokens", maxTokens)
            put("stream", true)
        }

        val req = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("HTTP-Referer", "https://jarvis-ai.local")
            .addHeader("X-Title", "Jarvis AI Ultimate")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = parseErrorMessage(resp.body?.string().orEmpty(), "OpenRouter HTTP ${resp.code}")
                    emitEvent(AiStreamEvent.Error(err))
                    return
                }
                val body = resp.body ?: run {
                    emitEvent(AiStreamEvent.Error("Empty response stream."))
                    return
                }
                val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                val full = StringBuilder()
                reader.useLines { lines ->
                    for (line in lines) {
                        if (!line.startsWith("data:")) continue
                        val jsonStr = line.removePrefix("data:").trim()
                        if (jsonStr.isEmpty() || jsonStr == "[DONE]") continue
                        val chunk = extractOpenRouterDelta(jsonStr)
                        if (chunk.isNotEmpty()) {
                            full.append(chunk)
                            emitEvent(AiStreamEvent.Delta(chunk))
                        }
                    }
                }
                emitEvent(AiStreamEvent.Completed(full.toString(), System.currentTimeMillis() - startMs))
            }
        }.onFailure { e ->
            emitEvent(AiStreamEvent.Error(e.message ?: "OpenRouter network error"))
        }
    }

    private fun extractGeminiDelta(jsonStr: String): String {
        return runCatching {
            val root = JSONObject(jsonStr)
            val candidates = root.optJSONArray("candidates") ?: return ""
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts") ?: return ""
            buildString {
                for (i in 0 until parts.length()) {
                    append(parts.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
        }.getOrDefault("")
    }

    private fun extractOpenRouterDelta(jsonStr: String): String {
        return runCatching {
            val root = JSONObject(jsonStr)
            val choices = root.optJSONArray("choices") ?: return ""
            choices.optJSONObject(0)
                ?.optJSONObject("delta")
                ?.optString("content")
                .orEmpty()
        }.getOrDefault("")
    }

    private fun parseErrorMessage(body: String, fallback: String): String {
        return runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: fallback
        }.getOrDefault(fallback)
    }
}
