package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.AiModelCatalog
import com.example.ai.AiModelProfile
import com.example.ai.AiProviderMode
import com.example.ai.AiProviderType
import com.example.ai.SpeedMode
import com.example.ai.StoredApiCredential
import com.example.model.AccentPreset
import com.example.model.AnimationQuality
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.model.ThemeMode
import com.example.security.SecureCredentialStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.jarvisPrefsDataStore by preferencesDataStore(name = "jarvis_preferences")

data class JarvisUserPreferences(
    val voiceResponsesEnabled: Boolean = true,
    val confirmSensitiveActions: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val userName: String = "Commander",
    // V3.0 Appearance & Performance
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.EMERALD,
    val animationQuality: AnimationQuality = AnimationQuality.LOW,
    val compactChatMode: Boolean = false,
    val liteModeEnabled: Boolean = true,
    // Voice & Personality
    val personality: AssistantPersonality = AssistantPersonality.PROFESSIONAL,
    val language: AssistantLanguage = AssistantLanguage.AUTO,
    val voiceName: String = "",
    val voicePitch: Float = 1.08f,
    val voiceSpeed: Float = 1.0f,
    val voiceVolume: Float = 0.92f,
    val externalTtsUrl: String = "",
    val aiNaturalVoiceEnabled: Boolean = true,
    val geminiVoicePersona: String = "Aoede",
    // Multi-Provider AI Config (actual keys stored encrypted in SecureCredentialStore)
    val aiProviderMode: AiProviderMode = AiProviderMode.AUTO,
    val activeModelId: String = "gemini_2_5_flash",
    val activeCredentialId: String = "",
    val aiModels: List<AiModelProfile> = AiModelCatalog.builtInModels,
    val fallbackModelIds: List<String> = listOf("gemini_2_5_pro", "gemini_2_5_flash_lite", "gemini_2_0_flash"),
    val requestTimeoutSeconds: Int = 25,
    val maxRetries: Int = 2,
    val speedMode: SpeedMode = SpeedMode.MEDIUM,
    val masterPrompt: String = "",
    val aiTemperature: Float = 0.65f,
    val aiMaxTokens: Int = 2200,
    val totalRequests: Int = 0,
    // Privacy, Background & Overlay
    val saveChatHistory: Boolean = true,
    val privacyStrictMode: Boolean = false,
    val backgroundVoiceEnabled: Boolean = false,
    val overlayX: Int = 24,
    val overlayY: Int = 180
)

class UserPreferencesRepository(private val context: Context) {
    private val credentialStore = SecureCredentialStore(context)

    private object Keys {
        val VOICE_RESPONSES_ENABLED = booleanPreferencesKey("voice_responses_enabled")
        val CONFIRM_SENSITIVE_ACTIONS = booleanPreferencesKey("confirm_sensitive_actions")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val USER_NAME = stringPreferencesKey("user_name")

        val THEME_MODE = stringPreferencesKey("v3_theme_mode")
        val IS_DARK_LEGACY = booleanPreferencesKey("is_dark_theme")
        val ACCENT_PRESET = stringPreferencesKey("v3_accent_preset")
        val ANIMATION_QUALITY = stringPreferencesKey("v3_animation_quality")
        val COMPACT_CHAT_MODE = booleanPreferencesKey("v3_compact_chat")
        val LITE_MODE_ENABLED = booleanPreferencesKey("lite_mode_enabled")

        val PERSONALITY = stringPreferencesKey("personality_id")
        val LANGUAGE = stringPreferencesKey("language_id")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val EXTERNAL_TTS_URL = stringPreferencesKey("external_tts_url")
        val AI_NATURAL_VOICE_ENABLED = booleanPreferencesKey("ai_natural_voice_enabled")
        val GEMINI_VOICE_PERSONA = stringPreferencesKey("gemini_voice_persona")

        // Legacy plaintext key slot — kept only to migrate & erase securely
        val LEGACY_GEMINI_API_KEYS_JSON = stringPreferencesKey("gemini_api_keys_json")

        val AI_PROVIDER_MODE = stringPreferencesKey("ai_provider_mode")
        val ACTIVE_MODEL_ID = stringPreferencesKey("v3_active_model_id")
        val ACTIVE_CREDENTIAL_ID = stringPreferencesKey("v3_active_credential_id")
        val AI_MODELS_JSON = stringPreferencesKey("v3_ai_models_json")
        val FALLBACK_MODEL_IDS = stringPreferencesKey("v3_fallback_model_ids")
        val REQUEST_TIMEOUT_SEC = intPreferencesKey("v3_timeout_sec")
        val MAX_RETRIES = intPreferencesKey("v3_max_retries")
        val SPEED_MODE = stringPreferencesKey("speed_mode")
        val MASTER_PROMPT = stringPreferencesKey("master_prompt")
        val AI_TEMP = floatPreferencesKey("ai_temp")
        val AI_MAX_TOKENS = intPreferencesKey("ai_max_tokens")
        val TOTAL_REQUESTS = intPreferencesKey("total_requests")

        val SAVE_CHAT_HISTORY = booleanPreferencesKey("save_chat_history")
        val PRIVACY_STRICT = booleanPreferencesKey("privacy_strict")
        val BG_VOICE_ENABLED = booleanPreferencesKey("bg_voice_enabled")
        val OVERLAY_X = intPreferencesKey("v3_overlay_x")
        val OVERLAY_Y = intPreferencesKey("v3_overlay_y")
    }

    val preferences: Flow<JarvisUserPreferences> = context.jarvisPrefsDataStore.data.map { p ->
        val themeMode = p[Keys.THEME_MODE]?.let { ThemeMode.fromId(it) }
            ?: if (p[Keys.IS_DARK_LEGACY] == false) ThemeMode.LIGHT else ThemeMode.DARK
        val models = AiModelCatalog.decodeModelsJson(p[Keys.AI_MODELS_JSON].orEmpty())
        val activeModelId = p[Keys.ACTIVE_MODEL_ID]?.takeIf { id -> models.any { it.id == id } }
            ?: models.firstOrNull { it.enabled }?.id
            ?: "gemini_2_5_flash"

        val fallbackList = p[Keys.FALLBACK_MODEL_IDS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: listOf("gemini_2_5_pro", "gemini_2_5_flash_lite", "gemini_2_0_flash")

        val lite = p[Keys.LITE_MODE_ENABLED] ?: true
        val animQuality = p[Keys.ANIMATION_QUALITY]?.let { AnimationQuality.fromId(it) }
            ?: if (lite) AnimationQuality.LOW else AnimationQuality.BALANCED

        JarvisUserPreferences(
            voiceResponsesEnabled = p[Keys.VOICE_RESPONSES_ENABLED] ?: true,
            confirmSensitiveActions = p[Keys.CONFIRM_SENSITIVE_ACTIONS] ?: true,
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            userName = p[Keys.USER_NAME] ?: "Commander",
            themeMode = themeMode,
            accentPreset = AccentPreset.fromId(p[Keys.ACCENT_PRESET] ?: AccentPreset.EMERALD.id),
            animationQuality = animQuality,
            compactChatMode = p[Keys.COMPACT_CHAT_MODE] ?: false,
            liteModeEnabled = lite,
            personality = AssistantPersonality.fromId(p[Keys.PERSONALITY] ?: "professional"),
            language = AssistantLanguage.fromId(p[Keys.LANGUAGE] ?: "auto"),
            voiceName = p[Keys.VOICE_NAME] ?: "",
            voicePitch = p[Keys.VOICE_PITCH] ?: 1.08f,
            voiceSpeed = p[Keys.VOICE_SPEED] ?: 1.0f,
            voiceVolume = p[Keys.VOICE_VOLUME] ?: 0.92f,
            externalTtsUrl = p[Keys.EXTERNAL_TTS_URL] ?: "",
            aiNaturalVoiceEnabled = p[Keys.AI_NATURAL_VOICE_ENABLED] ?: true,
            geminiVoicePersona = p[Keys.GEMINI_VOICE_PERSONA] ?: "Aoede",
            aiProviderMode = AiProviderMode.fromId(p[Keys.AI_PROVIDER_MODE] ?: AiProviderMode.AUTO.id),
            activeModelId = activeModelId,
            activeCredentialId = p[Keys.ACTIVE_CREDENTIAL_ID].orEmpty(),
            aiModels = models,
            fallbackModelIds = fallbackList,
            requestTimeoutSeconds = (p[Keys.REQUEST_TIMEOUT_SEC] ?: 25).coerceIn(8, 120),
            maxRetries = (p[Keys.MAX_RETRIES] ?: 2).coerceIn(0, 5),
            speedMode = SpeedMode.fromId(p[Keys.SPEED_MODE] ?: "medium"),
            masterPrompt = p[Keys.MASTER_PROMPT] ?: "",
            aiTemperature = (p[Keys.AI_TEMP] ?: 0.65f).coerceIn(0f, 1.5f),
            aiMaxTokens = (p[Keys.AI_MAX_TOKENS] ?: 2200).coerceIn(256, 8192),
            totalRequests = p[Keys.TOTAL_REQUESTS] ?: 0,
            saveChatHistory = p[Keys.SAVE_CHAT_HISTORY] ?: true,
            privacyStrictMode = p[Keys.PRIVACY_STRICT] ?: false,
            backgroundVoiceEnabled = p[Keys.BG_VOICE_ENABLED] ?: false,
            overlayX = p[Keys.OVERLAY_X] ?: 24,
            overlayY = p[Keys.OVERLAY_Y] ?: 180
        )
    }

    /**
     * Migrates any legacy plaintext API keys from DataStore into Keystore-encrypted SecureCredentialStore
     * and deletes the plaintext DataStore preference.
     */
    suspend fun migrateLegacyPlaintextKeysIfPresent(): List<StoredApiCredential> {
        var migrated = false
        context.jarvisPrefsDataStore.edit { prefs ->
            val raw = prefs[Keys.LEGACY_GEMINI_API_KEYS_JSON].orEmpty()
            if (raw.isNotBlank()) {
                runCatching {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val k = arr.optString(i).trim()
                        if (k.isNotBlank()) {
                            credentialStore.upsertCredential(
                                StoredApiCredential(
                                    label = "Migrated Gemini Key #${i + 1}",
                                    providerType = AiProviderType.GEMINI_DIRECT,
                                    apiKey = k
                                )
                            )
                            migrated = true
                        }
                    }
                }
                prefs.remove(Keys.LEGACY_GEMINI_API_KEYS_JSON)
            }
        }
        val list = credentialStore.loadCredentials()
        if (migrated && list.isNotEmpty()) {
            setActiveCredentialId(list.first().id)
        }
        return list
    }

    fun getEncryptedCredentials(): List<StoredApiCredential> = credentialStore.loadCredentials()

    fun saveEncryptedCredential(entry: StoredApiCredential): List<StoredApiCredential> =
        credentialStore.upsertCredential(entry)

    fun saveAllEncryptedCredentials(list: List<StoredApiCredential>) =
        credentialStore.saveCredentials(list)

    fun removeEncryptedCredential(credentialId: String): List<StoredApiCredential> =
        credentialStore.removeCredential(credentialId)

    suspend fun setActiveCredentialId(id: String) {
        context.jarvisPrefsDataStore.edit { it[Keys.ACTIVE_CREDENTIAL_ID] = id }
    }

    suspend fun setActiveModelId(id: String) {
        context.jarvisPrefsDataStore.edit { it[Keys.ACTIVE_MODEL_ID] = id }
    }

    suspend fun saveAiModels(models: List<AiModelProfile>) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.AI_MODELS_JSON] = AiModelCatalog.encodeModelsJson(models)
        }
    }

    suspend fun setFallbackModelIds(ids: List<String>) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.FALLBACK_MODEL_IDS] = ids.joinToString(",")
        }
    }

    suspend fun setTimeoutAndRetries(timeoutSeconds: Int, retries: Int) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.REQUEST_TIMEOUT_SEC] = timeoutSeconds.coerceIn(8, 120)
            it[Keys.MAX_RETRIES] = retries.coerceIn(0, 5)
        }
    }

    suspend fun setAiProviderMode(mode: AiProviderMode) {
        context.jarvisPrefsDataStore.edit { it[Keys.AI_PROVIDER_MODE] = mode.id }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.THEME_MODE] = mode.id
            it[Keys.IS_DARK_LEGACY] = mode != ThemeMode.LIGHT
        }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.jarvisPrefsDataStore.edit { it[Keys.ACCENT_PRESET] = preset.id }
    }

    suspend fun setAnimationQuality(quality: AnimationQuality) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.ANIMATION_QUALITY] = quality.id
            it[Keys.LITE_MODE_ENABLED] = quality == AnimationQuality.LOW
        }
    }

    suspend fun setCompactChatMode(compact: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.COMPACT_CHAT_MODE] = compact }
    }

    suspend fun setLiteModeEnabled(enabled: Boolean) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.LITE_MODE_ENABLED] = enabled
            it[Keys.ANIMATION_QUALITY] = if (enabled) AnimationQuality.LOW.id else AnimationQuality.BALANCED.id
        }
    }

    suspend fun setVoiceResponsesEnabled(enabled: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.VOICE_RESPONSES_ENABLED] = enabled }
    }

    suspend fun setConfirmSensitiveActions(enabled: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.CONFIRM_SENSITIVE_ACTIONS] = enabled }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = done }
    }

    suspend fun setUserName(name: String) {
        context.jarvisPrefsDataStore.edit { it[Keys.USER_NAME] = name.trim().ifBlank { "Commander" } }
    }

    suspend fun setSpeedMode(mode: SpeedMode) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.SPEED_MODE] = mode.id
            it[Keys.AI_MAX_TOKENS] = mode.maxTokens
        }
    }

    suspend fun setMasterPrompt(prompt: String) {
        context.jarvisPrefsDataStore.edit { it[Keys.MASTER_PROMPT] = prompt.trim() }
    }

    suspend fun setTemperatureAndMaxTokens(temperature: Float, maxTokens: Int) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.AI_TEMP] = temperature.coerceIn(0f, 1.5f)
            it[Keys.AI_MAX_TOKENS] = maxTokens.coerceIn(256, 8192)
        }
    }

    suspend fun incrementRequestCount() {
        context.jarvisPrefsDataStore.edit {
            it[Keys.TOTAL_REQUESTS] = (it[Keys.TOTAL_REQUESTS] ?: 0) + 1
        }
    }

    suspend fun setPersonality(personality: AssistantPersonality) {
        context.jarvisPrefsDataStore.edit { it[Keys.PERSONALITY] = personality.id }
    }

    suspend fun setVoicePreferences(
        language: AssistantLanguage,
        voiceName: String,
        pitch: Float,
        speed: Float,
        volume: Float,
        externalUrl: String
    ) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.LANGUAGE] = language.id
            it[Keys.VOICE_NAME] = voiceName
            it[Keys.VOICE_PITCH] = pitch.coerceIn(0.6f, 1.6f)
            it[Keys.VOICE_SPEED] = speed.coerceIn(0.6f, 1.8f)
            it[Keys.VOICE_VOLUME] = volume.coerceIn(0f, 1f)
            it[Keys.EXTERNAL_TTS_URL] = externalUrl.trim()
        }
    }

    suspend fun setAiNaturalVoice(enabled: Boolean, persona: String) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.AI_NATURAL_VOICE_ENABLED] = enabled
            it[Keys.GEMINI_VOICE_PERSONA] = persona.trim().ifBlank { "Aoede" }
        }
    }

    suspend fun setPrivacyAndBackground(
        saveHistory: Boolean? = null,
        strictMode: Boolean? = null,
        bgVoice: Boolean? = null
    ) {
        context.jarvisPrefsDataStore.edit {
            if (saveHistory != null) it[Keys.SAVE_CHAT_HISTORY] = saveHistory
            if (strictMode != null) it[Keys.PRIVACY_STRICT] = strictMode
            if (bgVoice != null) it[Keys.BG_VOICE_ENABLED] = bgVoice
        }
    }

    suspend fun saveOverlayPosition(x: Int, y: Int) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.OVERLAY_X] = x
            it[Keys.OVERLAY_Y] = y
        }
    }

    suspend fun resetAllPreferences() {
        credentialStore.clearAll()
        context.jarvisPrefsDataStore.edit { it.clear() }
    }
}
