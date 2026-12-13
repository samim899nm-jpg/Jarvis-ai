package com.example.ai

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class AiProviderType(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val requiresApiKey: Boolean
) {
    GEMINI_DIRECT(
        id = "gemini_direct",
        label = "Google Gemini API",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/models",
        requiresApiKey = true
    ),
    OPENROUTER(
        id = "openrouter",
        label = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        requiresApiKey = true
    ),
    CUSTOM_OPENAI(
        id = "custom_openai",
        label = "Custom Endpoint",
        defaultBaseUrl = "https://api.openai.com/v1",
        requiresApiKey = true
    ),
    FIREBASE_AI(
        id = "firebase_ai",
        label = "Firebase AI Logic",
        defaultBaseUrl = "",
        requiresApiKey = false
    );

    companion object {
        fun fromId(id: String): AiProviderType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GEMINI_DIRECT

        fun detectFromApiKey(rawKey: String): AiProviderType? {
            val clean = rawKey.trim()
            return when {
                clean.startsWith("AIza") -> GEMINI_DIRECT
                clean.startsWith("sk-or-") -> OPENROUTER
                clean.startsWith("sk-") -> CUSTOM_OPENAI
                else -> null
            }
        }
    }
}

enum class AiProviderMode(val id: String, val label: String) {
    AUTO("auto", "Auto (Keys + Fallback)"),
    CUSTOM_KEYS_ONLY("custom", "API Key Only (No Firebase)"),
    FIREBASE_ONLY("firebase", "Firebase AI Logic Only");

    companion object {
        fun fromId(id: String): AiProviderMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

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

data class AiModelProfile(
    val id: String,
    val displayName: String,
    val modelSlug: String,
    val providerType: AiProviderType,
    val supportsVision: Boolean = true,
    val supportsStreaming: Boolean = true,
    val contextWindow: Int = 128_000,
    val customBaseUrl: String = "",
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false
)

data class StoredApiCredential(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val providerType: AiProviderType,
    val apiKey: String,
    val customBaseUrl: String = "",
    val enabled: Boolean = true,
    val lastTestSummary: String = "Untested",
    val lastTestHealthy: Boolean? = null
)

data class ApiKeyTestResult(
    val credentialId: String = "",
    val maskedKey: String,
    val isWorking: Boolean,
    val isQuotaExceeded: Boolean,
    val isInvalidKey: Boolean,
    val modelUsed: String,
    val latencyMs: Long = 0L,
    val detail: String
)

sealed interface AiStreamEvent {
    data class Delta(val textChunk: String) : AiStreamEvent
    data class Completed(val fullText: String, val latencyMs: Long, val modelUsed: String) : AiStreamEvent
    data class Error(val message: String, val isAuthOrAppCheckError: Boolean = false) : AiStreamEvent
}

data class ChatTurn(
    val role: String, // "user" | "assistant"
    val content: String
)

object AiModelCatalog {
    val builtInModels: List<AiModelProfile> = listOf(
        AiModelProfile(
            id = "gemini_2_5_flash",
            displayName = "Gemini 2.5 Flash",
            modelSlug = "gemini-2.5-flash",
            providerType = AiProviderType.GEMINI_DIRECT,
            supportsVision = true,
            supportsStreaming = true,
            contextWindow = 1_048_576,
            isBuiltIn = true
        ),
        AiModelProfile(
            id = "gemini_2_5_pro",
            displayName = "Gemini 2.5 Pro",
            modelSlug = "gemini-2.5-pro",
            providerType = AiProviderType.GEMINI_DIRECT,
            supportsVision = true,
            supportsStreaming = true,
            contextWindow = 1_048_576,
            isBuiltIn = true
        ),
        AiModelProfile(
            id = "gemini_2_5_flash_lite",
            displayName = "Gemini 2.5 Flash-Lite",
            modelSlug = "gemini-2.5-flash-lite",
            providerType = AiProviderType.GEMINI_DIRECT,
            supportsVision = true,
            supportsStreaming = true,
            contextWindow = 1_048_576,
            isBuiltIn = true
        ),
        AiModelProfile(
            id = "gemini_2_0_flash",
            displayName = "Gemini 2.0 Flash",
            modelSlug = "gemini-2.0-flash",
            providerType = AiProviderType.GEMINI_DIRECT,
            supportsVision = true,
            supportsStreaming = true,
            contextWindow = 1_048_576,
            isBuiltIn = true
        ),
        AiModelProfile(
            id = "or_gemini_2_5_flash",
            displayName = "Gemini 2.5 Flash (OpenRouter)",
            modelSlug = "google/gemini-2.5-flash",
            providerType = AiProviderType.OPENROUTER,
            supportsVision = true,
            supportsStreaming = true,
            contextWindow = 1_000_000,
            isBuiltIn = true
        ),
        AiModelProfile(
            id = "or_gpt4o_mini",
            displayName = "GPT-4o Mini (OpenRouter)",
            modelSlug = "openai/gpt-4o-mini",
            providerType = AiProviderType.OPENROUTER,
            supportsVision = true,
            supportsStreaming = true,
            contextWindow = 128_000,
            isBuiltIn = true
        ),
        AiModelProfile(
            id = "or_claude_35_sonnet",
            displayName = "Claude 3.5 Sonnet (OpenRouter)",
            modelSlug = "anthropic/claude-3.5-sonnet",
            providerType = AiProviderType.OPENROUTER,
            supportsVision = true,
            supportsStreaming = true,
            contextWindow = 200_000,
            isBuiltIn = true
        ),
        AiModelProfile(
            id = "or_llama_33_free",
            displayName = "Llama 3.3 70B Free (OpenRouter)",
            modelSlug = "meta-llama/llama-3.3-70b-instruct:free",
            providerType = AiProviderType.OPENROUTER,
            supportsVision = false,
            supportsStreaming = true,
            contextWindow = 131_072,
            isBuiltIn = true
        ),
        AiModelProfile(
            id = "firebase_gemini_4_hydrogen",
            displayName = "Firebase Gemini 4 Hydrogen",
            modelSlug = "gemini-4-hydrogen",
            providerType = AiProviderType.FIREBASE_AI,
            supportsVision = true,
            supportsStreaming = true,
            contextWindow = 1_048_576,
            isBuiltIn = true
        ),
        AiModelProfile(
            id = "firebase_gemini_35_lite",
            displayName = "Firebase Gemini 3.5 Flash-Lite",
            modelSlug = "gemini-3.5-flash-lite",
            providerType = AiProviderType.FIREBASE_AI,
            supportsVision = true,
            supportsStreaming = true,
            contextWindow = 1_048_576,
            isBuiltIn = true
        )
    )

    fun decodeModelsJson(json: String): List<AiModelProfile> {
        if (json.isBlank()) return builtInModels
        return runCatching {
            val arr = JSONArray(json)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val slug = o.optString("modelSlug").trim()
                    if (slug.isBlank()) continue
                    add(
                        AiModelProfile(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            displayName = o.optString("displayName").ifBlank { slug },
                            modelSlug = slug,
                            providerType = AiProviderType.fromId(o.optString("providerType")),
                            supportsVision = o.optBoolean("supportsVision", true),
                            supportsStreaming = o.optBoolean("supportsStreaming", true),
                            contextWindow = o.optInt("contextWindow", 128_000).coerceAtLeast(2048),
                            customBaseUrl = o.optString("customBaseUrl", ""),
                            enabled = o.optBoolean("enabled", true),
                            isBuiltIn = o.optBoolean("isBuiltIn", false)
                        )
                    )
                }
            }
            if (parsed.isEmpty()) {
                builtInModels
            } else {
                val existingIds = parsed.map { it.id }.toSet()
                val missingGemini = builtInModels.filter {
                    it.providerType == AiProviderType.GEMINI_DIRECT && it.id !in existingIds
                }
                parsed + missingGemini
            }
        }.getOrDefault(builtInModels)
    }

    fun encodeModelsJson(models: List<AiModelProfile>): String {
        val arr = JSONArray()
        models.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("displayName", m.displayName)
                    put("modelSlug", m.modelSlug)
                    put("providerType", m.providerType.id)
                    put("supportsVision", m.supportsVision)
                    put("supportsStreaming", m.supportsStreaming)
                    put("contextWindow", m.contextWindow)
                    put("customBaseUrl", m.customBaseUrl)
                    put("enabled", m.enabled)
                    put("isBuiltIn", m.isBuiltIn)
                }
            )
        }
        return arr.toString()
    }
}
