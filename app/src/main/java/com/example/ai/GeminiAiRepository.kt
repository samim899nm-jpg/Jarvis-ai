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

enum class SpeedMode(val id: String, val label: String, val maxTokens: Int, val brevityHint: String) {
    FAST("fast", "Fast", 3600, "Give a thorough, clear explanation immediately."),
    MEDIUM("medium", "Medium", 2200, "Be clear, balanced, and step-by-step."),
    EXTREME("extreme", "Extreme", 1024, "Answer quickly and concisely; get straight to the point.");

    fun next(): SpeedMode = when (this) {
        FAST -> MEDIUM
        MEDIUM -> EXTREME
        EXTREME -> FAST
    }

    companion object {
        fun fromId(id: String): SpeedMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MEDIUM
    }
}

sealed interface AiStreamEvent {
    data class Delta(val textChunk: String) : AiStreamEvent
    data class Completed(val fullText: String, val latencyMs: Long, val modelUsed: String) : AiStreamEvent
    data class Error(val message: String) : AiStreamEvent
}

data class ChatTurn(
    val role: String, // "user" | "assistant"
    val content: String
)

private const val TAG = "GeminiAiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class GeminiAiRepository {

    // Lazily initialized on first inference so Firebase.ai never runs eagerly during construction
    private val defaultPrimaryProbe by lazy {
        createModel(
            modelName = PRIMARY_MODEL,
            level = ThinkingLevel.LOW,
            systemInstructionText = "You are JARVIS, a helpful female AI assistant.",
            temperature = 0.6f,
            maxTokens = 1024
        )
    }

    private val defaultFallbackProbe by lazy {
        createModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemInstructionText = "You are JARVIS, a helpful female AI assistant.",
            temperature = 0.6f,
            maxTokens = 1024
        )
    }

    private fun createModel(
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
                this.maxOutputTokens = maxTokens.coerceIn(256, 8192)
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
            AssistantLanguage.BENGALI -> "Respond naturally in Bengali (বাংলা) unless code or technical identifiers require English."
            AssistantLanguage.HINDI -> "Respond naturally in Hindi (हिन्दी) unless code or technical identifiers require English."
            AssistantLanguage.ENGLISH -> "Respond naturally in clear English."
            AssistantLanguage.AUTO -> "Match the user's language automatically (Bengali, Hindi, or English)."
        }
        return buildString {
            append(personality.systemPromptDirective)
            append("\n")
            append(langRule)
            append("\nActive mode/subject: $subject. ${speedMode.brevityHint}")
            append("\nPut all programming code inside fenced markdown code blocks (e.g. ```html, ```kotlin, ```python) so the user can copy or preview it directly.")
            append("\nNever claim to execute Android device settings unless confirmed by the Android controller.")
            if (masterPrompt.isNotBlank()) {
                append("\nUser Master Prompt:\n")
                append(masterPrompt.take(1500))
            }
            if (extraContext.isNotBlank()) {
                append("\nContext:\n")
                append(extraContext.take(3000))
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
    }

    fun streamChat(
        systemInstruction: String,
        history: List<ChatTurn>,
        userPrompt: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.65f,
        maxTokens: Int = 2200
    ): Flow<AiStreamEvent> = flow {
        val start = System.currentTimeMillis()
        val effectiveTokens = if (userPrompt.contains("code", ignoreCase = true) ||
            userPrompt.contains("html", ignoreCase = true)
        ) {
            maxOf(maxTokens, 3600)
        } else {
            maxTokens
        }

        val primary = createModel(
            modelName = PRIMARY_MODEL,
            level = ThinkingLevel.LOW, // gemini-4-hydrogen requires LOW/MEDIUM/HIGH (never MINIMAL)
            systemInstructionText = systemInstruction,
            temperature = temperature,
            maxTokens = effectiveTokens
        )
        val fallback = createModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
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
                    if (imageBitmap != null) {
                        image(imageBitmap)
                    }
                    text(userPrompt.ifBlank { "Describe and explain this image clearly." })
                }
            )
        }

        try {
            val (fullText, modelUsed) = runWithFallback(primary, fallback) { model, modelId ->
                val sb = StringBuilder()
                model.generateContentStream(requestContents).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        emit(AiStreamEvent.Delta(delta))
                    }
                }
                sb.toString() to modelId
            }

            val elapsed = System.currentTimeMillis() - start
            if (fullText.isNotBlank()) {
                emit(AiStreamEvent.Completed(fullText, elapsed, modelUsed))
            } else {
                emit(AiStreamEvent.Error("Gemini returned an empty response."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini streaming timed out after fallback", e)
            emit(AiStreamEvent.Error("Gemini request timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini streaming failed", e)
            emit(AiStreamEvent.Error(e.localizedMessage ?: "Gemini request failed."))
        }
    }.flowOn(Dispatchers.IO)

    suspend fun pingGeminiHealth(): Pair<Boolean, String> {
        return try {
            val start = System.currentTimeMillis()
            val (respText, usedModel) = runWithFallback(defaultPrimaryProbe, defaultFallbackProbe) { model, id ->
                val r = model.generateContent("Reply with OK.")
                (r.text ?: "") to id
            }
            val elapsed = System.currentTimeMillis() - start
            if (respText.isNotBlank()) {
                true to "Gemini Live ($usedModel) responded in ${elapsed}ms"
            } else {
                false to "Empty response from Gemini"
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Health check timed out", e)
            false to "Timed out reaching Gemini"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Health check failed", e)
            false to (e.localizedMessage ?: "Connection failed")
        }
    }

    /**
     * Plans an executable Android/Coding/Vision action from natural language (Bengali, Hindi, English)
     * plus visible screen context (from Accessibility or Vision).
     */
    suspend fun planVisionOrTaskAction(
        userCommand: String,
        screenContext: String,
        activePackage: String,
        imageBitmap: Bitmap? = null,
        language: AssistantLanguage = AssistantLanguage.AUTO
    ): GeminiActionPlan {
        val langNote = when (language) {
            AssistantLanguage.BENGALI -> "Write spokenReply in natural Bengali."
            AssistantLanguage.HINDI -> "Write spokenReply in natural Hindi."
            AssistantLanguage.ENGLISH -> "Write spokenReply in clear English."
            AssistantLanguage.AUTO -> "Match the user's language (Bengali, Hindi, or English) for spokenReply."
        }
        val sys = """
            You are JARVIS, an autonomous Android AI controller and coding assistant running in background Vision mode.
            Analyze the user's request and visible screen context from active app "$activePackage".
            $langNote
            Respond ONLY with valid raw JSON (no markdown fences) containing these exact keys:
            {
              "actionType": "ONE_OF(OPEN_APP,OPEN_WEBSITE,WEB_SEARCH,CLICK_TEXT,SCROLL_DOWN,SCROLL_UP,GO_HOME,GO_BACK,OPEN_RECENTS,TOGGLE_FLASHLIGHT,SET_BRIGHTNESS,ADJUST_VOLUME,SET_ALARM,FIX_CODE_ON_SCREEN,INSERT_TEXT,ANSWER_ONLY)",
              "target": "app name / url / search query / exact button text / brightness 5-100 / on|off / up|down",
              "codeOrText": "if actionType is FIX_CODE_ON_SCREEN or INSERT_TEXT, put complete corrected runnable code or text here; otherwise empty string",
              "spokenReply": "concise natural spoken reply explaining what was fixed, seen, or done"
            }
            Rules:
            - If the user asks to fix an error on screen or write/complete code in another app, choose FIX_CODE_ON_SCREEN or INSERT_TEXT and put complete clean code in codeOrText.
            - If user wants to tap/click something visible in screenContext, choose CLICK_TEXT with exact visible label in target.
            - If user asks to open a site or search internet, choose OPEN_WEBSITE (full URL) or WEB_SEARCH (query).
            - Never invent shell commands.
        """.trimIndent()

        val plannerPrimary = createModel(PRIMARY_MODEL, ThinkingLevel.LOW, sys, 0.25f, 2400)
        val plannerFallback = createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, sys, 0.25f, 2400)

        val promptText = buildString {
            appendLine("User Request: ${userCommand.ifBlank { "Analyze what is on my screen and fix any error if present." }}")
            if (screenContext.isNotBlank()) {
                appendLine("\nVisible Screen Context ($activePackage):")
                appendLine(screenContext.take(4000))
            }
        }

        val req = content(role = "user") {
            if (imageBitmap != null) image(imageBitmap)
            text(promptText)
        }

        return try {
            val (rawText, _) = runWithFallback(plannerPrimary, plannerFallback) { model, id ->
                val res = model.generateContent(req)
                (res.text ?: "") to id
            }
            parseActionPlanJson(rawText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "planVisionOrTaskAction failed", e)
            GeminiActionPlan(
                actionType = "ANSWER_ONLY",
                target = "",
                codeOrText = "",
                spokenReply = "Gemini planner error: ${e.localizedMessage ?: "Network unavailable"}"
            )
        }
    }

    private fun parseActionPlanJson(raw: String): GeminiActionPlan {
        val cleaned = raw
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            val jsonSlice = cleaned.substring(start, end + 1)
            runCatching {
                val obj = org.json.JSONObject(jsonSlice)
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

