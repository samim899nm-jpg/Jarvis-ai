package com.example.ai

import java.util.UUID

enum class AiProviderType(
    val id: String,
    val label: String,
    val shortName: String,
    val apiKeyPortalUrl: String,
    val apiBaseUrl: String,
    val keyPlaceholder: String,
    val requiresApiKey: Boolean = true,
    val isOpenAiCompatible: Boolean = false
) {
    GEMINI_DIRECT(
        id = "gemini_direct",
        label = "Google Gemini API",
        shortName = "Gemini",
        apiKeyPortalUrl = "https://aistudio.google.com/app/apikey",
        apiBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyPlaceholder = "AIza... or AQ....",
        isOpenAiCompatible = false
    ),
    OPENAI(
        id = "openai",
        label = "OpenAI API",
        shortName = "OpenAI",
        apiKeyPortalUrl = "https://platform.openai.com/api-keys",
        apiBaseUrl = "https://api.openai.com/v1",
        keyPlaceholder = "sk-proj-... or sk-...",
        isOpenAiCompatible = true
    ),
    GROQ(
        id = "groq",
        label = "Groq Cloud API",
        shortName = "Groq",
        apiKeyPortalUrl = "https://console.groq.com/keys",
        apiBaseUrl = "https://api.groq.com/openai/v1",
        keyPlaceholder = "gsk_...",
        isOpenAiCompatible = true
    ),
    OPENROUTER(
        id = "openrouter",
        label = "OpenRouter API",
        shortName = "OpenRouter",
        apiKeyPortalUrl = "https://openrouter.ai/keys",
        apiBaseUrl = "https://openrouter.ai/api/v1",
        keyPlaceholder = "sk-or-v1-...",
        isOpenAiCompatible = true
    ),
    ANTHROPIC(
        id = "anthropic",
        label = "Anthropic Claude API",
        shortName = "Claude",
        apiKeyPortalUrl = "https://console.anthropic.com/settings/keys",
        apiBaseUrl = "https://api.anthropic.com/v1",
        keyPlaceholder = "sk-ant-...",
        isOpenAiCompatible = false
    ),
    DEEPSEEK(
        id = "deepseek",
        label = "DeepSeek API",
        shortName = "DeepSeek",
        apiKeyPortalUrl = "https://platform.deepseek.com/api_keys",
        apiBaseUrl = "https://api.deepseek.com/v1",
        keyPlaceholder = "sk-...",
        isOpenAiCompatible = true
    ),
    MISTRAL(
        id = "mistral",
        label = "Mistral AI API",
        shortName = "Mistral",
        apiKeyPortalUrl = "https://console.mistral.ai/api-keys/",
        apiBaseUrl = "https://api.mistral.ai/v1",
        keyPlaceholder = "API key...",
        isOpenAiCompatible = true
    ),
    TOGETHER(
        id = "together",
        label = "Together AI API",
        shortName = "Together",
        apiKeyPortalUrl = "https://api.together.ai/settings/api-keys",
        apiBaseUrl = "https://api.together.xyz/v1",
        keyPlaceholder = "tgp_v1_... or key...",
        isOpenAiCompatible = true
    ),
    XAI(
        id = "xai",
        label = "xAI Grok API",
        shortName = "Grok",
        apiKeyPortalUrl = "https://console.x.ai/",
        apiBaseUrl = "https://api.x.ai/v1",
        keyPlaceholder = "xai-...",
        isOpenAiCompatible = true
    ),
    CEREBRAS(
        id = "cerebras",
        label = "Cerebras Cloud API",
        shortName = "Cerebras",
        apiKeyPortalUrl = "https://cloud.cerebras.ai/",
        apiBaseUrl = "https://api.cerebras.ai/v1",
        keyPlaceholder = "csk-...",
        isOpenAiCompatible = true
    ),
    PERPLEXITY(
        id = "perplexity",
        label = "Perplexity API",
        shortName = "Perplexity",
        apiKeyPortalUrl = "https://www.perplexity.ai/settings/api",
        apiBaseUrl = "https://api.perplexity.ai",
        keyPlaceholder = "pplx-...",
        isOpenAiCompatible = true
    ),
    HUGGINGFACE(
        id = "huggingface",
        label = "Hugging Face Token",
        shortName = "HuggingFace",
        apiKeyPortalUrl = "https://huggingface.co/settings/tokens",
        apiBaseUrl = "https://router.huggingface.co/v1",
        keyPlaceholder = "hf_...",
        isOpenAiCompatible = true
    ),
    COHERE(
        id = "cohere",
        label = "Cohere API",
        shortName = "Cohere",
        apiKeyPortalUrl = "https://dashboard.cohere.com/api-keys",
        apiBaseUrl = "https://api.cohere.com/compatibility/v1",
        keyPlaceholder = "API key...",
        isOpenAiCompatible = true
    );

    companion object {
        fun fromId(id: String): AiProviderType =
            entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) } ?: GEMINI_DIRECT

        fun detectFromApiKey(rawKey: String, hint: AiProviderType? = null): AiProviderType {
            val clean = rawKey.trim()
            return when {
                clean.startsWith("AIza") || clean.startsWith("AQ.") -> GEMINI_DIRECT
                clean.startsWith("sk-or-") -> OPENROUTER
                clean.startsWith("sk-ant-") -> ANTHROPIC
                clean.startsWith("gsk_") -> GROQ
                clean.startsWith("xai-") -> XAI
                clean.startsWith("csk-") -> CEREBRAS
                clean.startsWith("pplx-") -> PERPLEXITY
                clean.startsWith("hf_") -> HUGGINGFACE
                clean.startsWith("tgp_") -> TOGETHER
                clean.startsWith("sk-proj-") -> OPENAI
                clean.startsWith("sk-") -> {
                    if (hint != null && hint != GEMINI_DIRECT) hint else OPENAI
                }
                hint != null -> hint
                else -> GEMINI_DIRECT
            }
        }

        fun isLikelyGeminiApiKey(rawKey: String): Boolean {
            val clean = rawKey.trim()
            if (clean.length < 16 || clean.any { it.isWhitespace() }) return false
            return clean.startsWith("AIza") || clean.startsWith("AQ.") || clean.length >= 24
        }

        fun isLikelyAnyApiKey(rawKey: String): Boolean {
            val clean = rawKey.trim()
            if (clean.length < 16 || clean.any { it.isWhitespace() }) return false
            return true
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
