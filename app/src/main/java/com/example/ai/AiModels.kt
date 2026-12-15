package com.example.ai

import java.util.UUID

enum class AiProviderType(
    val id: String,
    val label: String,
    val requiresApiKey: Boolean = true
) {
    GEMINI_DIRECT(
        id = "gemini_direct",
        label = "Google Gemini API",
        requiresApiKey = true
    );

    companion object {
        fun fromId(@Suppress("UNUSED_PARAMETER") id: String): AiProviderType = GEMINI_DIRECT

        fun isLikelyGeminiApiKey(rawKey: String): Boolean {
            val clean = rawKey.trim()
            if (clean.length < 16 || clean.any { it.isWhitespace() }) return false
            // Accept Google AI Studio / Cloud API keys (AIza...) and newer Google Gemini keys (AQ....)
            return clean.startsWith("AIza") || clean.startsWith("AQ.") || clean.length >= 24
        }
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

enum class AiErrorCategory(val userTitle: String) {
    NO_INTERNET("No internet connection"),
    INVALID_KEY("Invalid API key"),
    RATE_LIMIT("Rate limit reached"),
    QUOTA_EXCEEDED("Quota exceeded"),
    MODEL_UNAVAILABLE("Model unavailable"),
    EMPTY_RESPONSE("Empty response"),
    TIMEOUT("Server timed out"),
    SAFETY_BLOCKED("Blocked by safety filters"),
    NETWORK_OR_SERVER("Connection error")
}

data class DiscoveredGeminiModel(
    val slug: String,
    val displayName: String,
    val versionMajor: Int,
    val versionMinor: Int,
    val versionPatch: Int,
    val isPreview: Boolean = false,
    val inputTokenLimit: Int = 1_048_576,
    val outputTokenLimit: Int = 8192,
    val isTtsCapable: Boolean = false
) {
    val versionTag: String
        get() = if (versionPatch > 0) "$versionMajor.$versionMinor.$versionPatch" else "$versionMajor.$versionMinor"
}

data class StoredApiCredential(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "Google Gemini API Key",
    val providerType: AiProviderType = AiProviderType.GEMINI_DIRECT,
    val apiKey: String,
    val customBaseUrl: String = "",
    val enabled: Boolean = true,
    val lastTestSummary: String = "Not tested",
    val lastTestHealthy: Boolean? = null
)

data class ApiKeyTestResult(
    val credentialId: String = "",
    val maskedKey: String,
    val isWorking: Boolean,
    val errorCategory: AiErrorCategory? = null,
    val isQuotaExceeded: Boolean = false,
    val isInvalidKey: Boolean = false,
    val modelUsed: String = "",
    val discoveredModelsCount: Int = 0,
    val latencyMs: Long = 0L,
    val detail: String,
    val quotaLimitedSlugs: List<String> = emptyList(),
    val rateLimitedSlugs: List<String> = emptyList()
)

sealed interface AiStreamEvent {
    data class Delta(val textChunk: String) : AiStreamEvent
    data class Completed(val fullText: String, val latencyMs: Long, val modelUsed: String) : AiStreamEvent
    data class Error(
        val message: String,
        val category: AiErrorCategory = AiErrorCategory.NETWORK_OR_SERVER,
        val isRetryable: Boolean = category != AiErrorCategory.INVALID_KEY
    ) : AiStreamEvent
}

data class ChatTurn(
    val role: String, // "user" | "assistant"
    val content: String
)
