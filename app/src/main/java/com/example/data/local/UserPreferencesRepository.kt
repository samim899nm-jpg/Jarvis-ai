package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.SpeedMode
import com.example.ai.StoredApiCredential
import com.example.model.AccentPreset
import com.example.model.AnimationQuality
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.model.RecentLaunchedApp
import com.example.model.ThemeMode
import com.example.model.VoiceGenderProfile
import com.example.security.SecureCredentialStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.jarvisPrefsDataStore by preferencesDataStore(name = "jarvis_preferences")

data class JarvisUserPreferences(
    val voiceResponsesEnabled: Boolean = true,
    val confirmSensitiveActions: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val userName: String = "Commander",
    // Appearance & Performance
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.HOLO_PURPLE,
    val animationQuality: AnimationQuality = AnimationQuality.BALANCED,
    val compactChatMode: Boolean = false,
    val liteModeEnabled: Boolean = false,
    val splashEnabled: Boolean = true,
    // Voice & Personality
    val personality: AssistantPersonality = AssistantPersonality.PROFESSIONAL,
    val language: AssistantLanguage = AssistantLanguage.AUTO,
    val voiceGender: VoiceGenderProfile = VoiceGenderProfile.FEMALE,
    val voiceName: String = "",
    val voicePitch: Float = 1.06f,
    val voiceSpeed: Float = 1.0f,
    val voiceVolume: Float = 0.94f,
    val externalTtsUrl: String = "",
    val aiNaturalVoiceEnabled: Boolean = true,
    val geminiVoicePersona: String = "Aoede",
    // Automatic AI Config (API key is stored exclusively encrypted in SecureCredentialStore)
    val activeCredentialId: String = "",
    val activeDiscoveredModelName: String = "",
    val requestTimeoutSeconds: Int = 60,
    val speedMode: SpeedMode = SpeedMode.MEDIUM,
    val masterPrompt: String = "",
    val aiTemperature: Float = 0.65f,
    val aiMaxTokens: Int = 2200,
    val totalRequests: Int = 0,
    // Privacy, Background & Overlay
    val saveChatHistory: Boolean = true,
    val privacyStrictMode: Boolean = false,
    val backgroundVoiceEnabled: Boolean = false,
    val alwaysListenEnabled: Boolean = false,
    val autoVoiceSpeechEnabled: Boolean = false,
    val phoneticBanglaModeEnabled: Boolean = false,
    val confirmMessagesActions: Boolean = true,
    val confirmCallActions: Boolean = true,
    val confirmPurchaseActions: Boolean = true,
    val confirmDeleteActions: Boolean = true,
    val confirmPermissionActions: Boolean = true,
    val confirmPersonalShareActions: Boolean = true,
    val overlayX: Int = 24,
    val overlayY: Int = 180,
    val recentLaunchedApps: List<RecentLaunchedApp> = emptyList()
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
        val ACCENT_PRESET = stringPreferencesKey("v5_accent_preset")
        val ANIMATION_QUALITY = stringPreferencesKey("v3_animation_quality")
        val COMPACT_CHAT_MODE = booleanPreferencesKey("v3_compact_chat")
        val LITE_MODE_ENABLED = booleanPreferencesKey("lite_mode_enabled")
        val SPLASH_ENABLED = booleanPreferencesKey("v5_splash_enabled")

        val PERSONALITY = stringPreferencesKey("personality_id")
        val LANGUAGE = stringPreferencesKey("language_id")
        val VOICE_GENDER = stringPreferencesKey("v5_voice_gender")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val EXTERNAL_TTS_URL = stringPreferencesKey("external_tts_url")
        val AI_NATURAL_VOICE_ENABLED = booleanPreferencesKey("ai_natural_voice_enabled")
        val GEMINI_VOICE_PERSONA = stringPreferencesKey("gemini_voice_persona")

        // Legacy preference keys — removed cleanly on migration
        val LEGACY_GEMINI_API_KEYS_JSON = stringPreferencesKey("gemini_api_keys_json")
        val LEGACY_AI_PROVIDER_MODE = stringPreferencesKey("ai_provider_mode")
        val LEGACY_ACTIVE_MODEL_ID = stringPreferencesKey("v3_active_model_id")
        val LEGACY_AI_MODELS_JSON = stringPreferencesKey("v3_ai_models_json")
        val LEGACY_FALLBACK_MODEL_IDS = stringPreferencesKey("v3_fallback_model_ids")

        val ACTIVE_CREDENTIAL_ID = stringPreferencesKey("v3_active_credential_id")
        val ACTIVE_DISCOVERED_MODEL_NAME = stringPreferencesKey("v4_active_discovered_model_name")
        val REQUEST_TIMEOUT_SEC = intPreferencesKey("v3_timeout_sec")
        val SPEED_MODE = stringPreferencesKey("speed_mode")
        val MASTER_PROMPT = stringPreferencesKey("master_prompt")
        val AI_TEMP = floatPreferencesKey("ai_temp")
        val AI_MAX_TOKENS = intPreferencesKey("ai_max_tokens")
        val TOTAL_REQUESTS = intPreferencesKey("total_requests")

        val SAVE_CHAT_HISTORY = booleanPreferencesKey("save_chat_history")
        val PRIVACY_STRICT = booleanPreferencesKey("privacy_strict")
        val BG_VOICE_ENABLED = booleanPreferencesKey("bg_voice_enabled")
        val ALWAYS_LISTEN_ENABLED = booleanPreferencesKey("rev8_always_listen_enabled")
        val AUTO_VOICE_SPEECH_ENABLED = booleanPreferencesKey("rev8_auto_voice_speech_enabled")
        val PHONETIC_BANGLA_MODE_ENABLED = booleanPreferencesKey("rev8_phonetic_bangla_mode_enabled")
        val CONFIRM_MESSAGES_ACTIONS = booleanPreferencesKey("rev8_confirm_messages_actions")
        val CONFIRM_CALL_ACTIONS = booleanPreferencesKey("rev8_confirm_call_actions")
        val CONFIRM_PURCHASE_ACTIONS = booleanPreferencesKey("rev8_confirm_purchase_actions")
        val CONFIRM_DELETE_ACTIONS = booleanPreferencesKey("rev8_confirm_delete_actions")
        val CONFIRM_PERMISSION_ACTIONS = booleanPreferencesKey("rev8_confirm_permission_actions")
        val CONFIRM_PERSONAL_SHARE_ACTIONS = booleanPreferencesKey("rev8_confirm_personal_share_actions")
        val OVERLAY_X = intPreferencesKey("v3_overlay_x")
        val OVERLAY_Y = intPreferencesKey("v3_overlay_y")
        val LAST_ACTIVE_SESSION_ID = longPreferencesKey("v4_last_active_session_id")
        val RECENT_LAUNCHED_APPS_JSON = stringPreferencesKey("v5_recent_launched_apps_json")
    }

    val preferences: Flow<JarvisUserPreferences> = context.jarvisPrefsDataStore.data.map { p ->
        val themeMode = p[Keys.THEME_MODE]?.let { ThemeMode.fromId(it) }
            ?: if (p[Keys.IS_DARK_LEGACY] == false) ThemeMode.LIGHT else ThemeMode.DARK
        val lite = p[Keys.LITE_MODE_ENABLED] ?: false
        val animQuality = p[Keys.ANIMATION_QUALITY]?.let { AnimationQuality.fromId(it) }
            ?: if (lite) AnimationQuality.LOW else AnimationQuality.BALANCED
        val gender = VoiceGenderProfile.fromId(p[Keys.VOICE_GENDER] ?: VoiceGenderProfile.FEMALE.id)
        val defaultPersona = if (gender == VoiceGenderProfile.MALE) "Charon" else "Aoede"

        JarvisUserPreferences(
            voiceResponsesEnabled = p[Keys.VOICE_RESPONSES_ENABLED] ?: true,
            confirmSensitiveActions = p[Keys.CONFIRM_SENSITIVE_ACTIONS] ?: true,
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            userName = p[Keys.USER_NAME] ?: "Commander",
            themeMode = themeMode,
            accentPreset = AccentPreset.fromId(p[Keys.ACCENT_PRESET] ?: AccentPreset.HOLO_PURPLE.id),
            animationQuality = animQuality,
            compactChatMode = p[Keys.COMPACT_CHAT_MODE] ?: false,
            liteModeEnabled = lite,
            splashEnabled = p[Keys.SPLASH_ENABLED] ?: true,
            personality = AssistantPersonality.fromId(p[Keys.PERSONALITY] ?: "professional"),
            language = AssistantLanguage.fromId(p[Keys.LANGUAGE] ?: "auto"),
            voiceGender = gender,
            voiceName = p[Keys.VOICE_NAME] ?: "",
            voicePitch = p[Keys.VOICE_PITCH] ?: if (gender == VoiceGenderProfile.MALE) 0.94f else 1.06f,
            voiceSpeed = p[Keys.VOICE_SPEED] ?: 1.0f,
            voiceVolume = p[Keys.VOICE_VOLUME] ?: 0.94f,
            externalTtsUrl = p[Keys.EXTERNAL_TTS_URL] ?: "",
            aiNaturalVoiceEnabled = p[Keys.AI_NATURAL_VOICE_ENABLED] ?: true,
            geminiVoicePersona = p[Keys.GEMINI_VOICE_PERSONA] ?: defaultPersona,
            activeCredentialId = p[Keys.ACTIVE_CREDENTIAL_ID].orEmpty(),
            activeDiscoveredModelName = p[Keys.ACTIVE_DISCOVERED_MODEL_NAME].orEmpty(),
            requestTimeoutSeconds = (p[Keys.REQUEST_TIMEOUT_SEC] ?: 60).coerceIn(15, 120),
            speedMode = SpeedMode.fromId(p[Keys.SPEED_MODE] ?: "medium"),
            masterPrompt = p[Keys.MASTER_PROMPT] ?: "",
            aiTemperature = (p[Keys.AI_TEMP] ?: 0.65f).coerceIn(0f, 1.5f),
            aiMaxTokens = (p[Keys.AI_MAX_TOKENS] ?: 2200).coerceIn(256, 8192),
            totalRequests = p[Keys.TOTAL_REQUESTS] ?: 0,
            saveChatHistory = p[Keys.SAVE_CHAT_HISTORY] ?: true,
            privacyStrictMode = p[Keys.PRIVACY_STRICT] ?: false,
            backgroundVoiceEnabled = p[Keys.BG_VOICE_ENABLED] ?: false,
            alwaysListenEnabled = p[Keys.ALWAYS_LISTEN_ENABLED] ?: (p[Keys.BG_VOICE_ENABLED] ?: false),
            autoVoiceSpeechEnabled = p[Keys.AUTO_VOICE_SPEECH_ENABLED] ?: false,
            phoneticBanglaModeEnabled = p[Keys.PHONETIC_BANGLA_MODE_ENABLED] ?: false,
            confirmMessagesActions = p[Keys.CONFIRM_MESSAGES_ACTIONS] ?: true,
            confirmCallActions = p[Keys.CONFIRM_CALL_ACTIONS] ?: true,
            confirmPurchaseActions = p[Keys.CONFIRM_PURCHASE_ACTIONS] ?: true,
            confirmDeleteActions = p[Keys.CONFIRM_DELETE_ACTIONS] ?: true,
            confirmPermissionActions = p[Keys.CONFIRM_PERMISSION_ACTIONS] ?: true,
            confirmPersonalShareActions = p[Keys.CONFIRM_PERSONAL_SHARE_ACTIONS] ?: true,
            overlayX = p[Keys.OVERLAY_X] ?: 24,
            overlayY = p[Keys.OVERLAY_Y] ?: 180,
            recentLaunchedApps = parseRecentLaunchedApps(p[Keys.RECENT_LAUNCHED_APPS_JSON])
        )
    }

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
                            credentialStore.saveSingleGeminiKey(k)
                            migrated = true
                            break
                        }
                    }
                }
                prefs.remove(Keys.LEGACY_GEMINI_API_KEYS_JSON)
            }
            prefs.remove(Keys.LEGACY_AI_PROVIDER_MODE)
            prefs.remove(Keys.LEGACY_ACTIVE_MODEL_ID)
            prefs.remove(Keys.LEGACY_AI_MODELS_JSON)
            prefs.remove(Keys.LEGACY_FALLBACK_MODEL_IDS)
        }
        val list = credentialStore.loadCredentials()
        if (migrated && list.isNotEmpty()) {
            setActiveCredentialId(list.first().id)
        }
        return list
    }

    fun getPrimaryGeminiKey(): String? = credentialStore.getPrimaryGeminiKey()

    fun getPrimaryCredential(): StoredApiCredential? = credentialStore.getPrimaryCredential()

    fun getEncryptedCredentials(): List<StoredApiCredential> = credentialStore.loadCredentials()

    fun saveSingleGeminiKey(
        rawKey: String,
        summary: String = "Pending verification",
        healthy: Boolean? = null
    ): List<StoredApiCredential> = credentialStore.saveSingleGeminiKey(rawKey, summary, healthy)

    fun saveSingleProviderKey(
        rawKey: String,
        providerType: com.example.ai.AiProviderType,
        summary: String = "Pending verification",
        healthy: Boolean? = null
    ): List<StoredApiCredential> = credentialStore.saveSingleProviderKey(rawKey, providerType, summary, healthy)

    fun saveAllEncryptedCredentials(list: List<StoredApiCredential>) =
        credentialStore.saveCredentials(list)

    fun clearEncryptedCredentials() {
        credentialStore.clearAll()
    }

    suspend fun setActiveCredentialId(id: String) {
        context.jarvisPrefsDataStore.edit { it[Keys.ACTIVE_CREDENTIAL_ID] = id }
    }

    suspend fun setActiveDiscoveredModelName(displayName: String) {
        context.jarvisPrefsDataStore.edit { it[Keys.ACTIVE_DISCOVERED_MODEL_NAME] = displayName.trim() }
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

    suspend fun setSplashEnabled(enabled: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.SPLASH_ENABLED] = enabled }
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

    suspend fun setVoiceGender(gender: VoiceGenderProfile, defaultPersona: String? = null) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.VOICE_GENDER] = gender.id
            it[Keys.VOICE_NAME] = ""
            it[Keys.VOICE_PITCH] = if (gender == VoiceGenderProfile.MALE) 0.94f else 1.06f
            if (!defaultPersona.isNullOrBlank()) {
                it[Keys.GEMINI_VOICE_PERSONA] = defaultPersona
            }
        }
    }

    suspend fun setVoicePreferences(
        language: AssistantLanguage,
        voiceName: String,
        pitch: Float,
        speed: Float,
        volume: Float,
        externalUrl: String,
        gender: VoiceGenderProfile? = null
    ) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.LANGUAGE] = language.id
            it[Keys.VOICE_NAME] = voiceName
            it[Keys.VOICE_PITCH] = pitch.coerceIn(0.6f, 1.6f)
            it[Keys.VOICE_SPEED] = speed.coerceIn(0.6f, 1.8f)
            it[Keys.VOICE_VOLUME] = volume.coerceIn(0f, 1f)
            it[Keys.EXTERNAL_TTS_URL] = externalUrl.trim()
            if (gender != null) it[Keys.VOICE_GENDER] = gender.id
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
            if (bgVoice != null) {
                it[Keys.BG_VOICE_ENABLED] = bgVoice
                it[Keys.ALWAYS_LISTEN_ENABLED] = bgVoice
            }
        }
    }

    suspend fun setAlwaysListenEnabled(enabled: Boolean) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.ALWAYS_LISTEN_ENABLED] = enabled
            it[Keys.BG_VOICE_ENABLED] = enabled
        }
    }

    suspend fun setAutoVoiceSpeechEnabled(enabled: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.AUTO_VOICE_SPEECH_ENABLED] = enabled }
    }

    suspend fun setPhoneticBanglaModeEnabled(enabled: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.PHONETIC_BANGLA_MODE_ENABLED] = enabled }
    }

    suspend fun setActionConfirmationRules(
        messages: Boolean? = null,
        calls: Boolean? = null,
        purchases: Boolean? = null,
        deletions: Boolean? = null,
        permissions: Boolean? = null,
        personalShare: Boolean? = null
    ) {
        context.jarvisPrefsDataStore.edit {
            if (messages != null) it[Keys.CONFIRM_MESSAGES_ACTIONS] = messages
            if (calls != null) it[Keys.CONFIRM_CALL_ACTIONS] = calls
            if (purchases != null) it[Keys.CONFIRM_PURCHASE_ACTIONS] = purchases
            if (deletions != null) it[Keys.CONFIRM_DELETE_ACTIONS] = deletions
            if (permissions != null) it[Keys.CONFIRM_PERMISSION_ACTIONS] = permissions
            if (personalShare != null) it[Keys.CONFIRM_PERSONAL_SHARE_ACTIONS] = personalShare
        }
    }

    suspend fun recordLaunchedApp(packageName: String, appName: String) {
        if (packageName.isBlank() || packageName == context.packageName) return
        context.jarvisPrefsDataStore.edit { prefs ->
            val current = parseRecentLaunchedApps(prefs[Keys.RECENT_LAUNCHED_APPS_JSON])
                .filterNot { it.packageName.equals(packageName, ignoreCase = true) }
            val updated = listOf(RecentLaunchedApp(packageName, appName, System.currentTimeMillis())) + current.take(9)
            prefs[Keys.RECENT_LAUNCHED_APPS_JSON] = encodeRecentLaunchedApps(updated)
        }
    }

    suspend fun getRecentLaunchedAppsSnapshot(): List<RecentLaunchedApp> {
        return runCatching {
            parseRecentLaunchedApps(context.jarvisPrefsDataStore.data.first()[Keys.RECENT_LAUNCHED_APPS_JSON])
        }.getOrDefault(emptyList())
    }

    fun isPermissionOnboardingCompleted(): Boolean = credentialStore.isPermissionOnboardingCompleted()

    fun setPermissionOnboardingCompleted(completed: Boolean) {
        credentialStore.setPermissionOnboardingCompleted(completed)
    }

    fun isFileAccessAcknowledged(): Boolean = credentialStore.isFileAccessAcknowledged()

    fun setFileAccessAcknowledged(acknowledged: Boolean) {
        credentialStore.setFileAccessAcknowledged(acknowledged)
    }

    suspend fun getLastActiveSessionId(): Long {
        return runCatching {
            context.jarvisPrefsDataStore.data.first()[Keys.LAST_ACTIVE_SESSION_ID] ?: 0L
        }.getOrDefault(0L)
    }

    suspend fun setLastActiveSessionId(sessionId: Long) {
        runCatching {
            context.jarvisPrefsDataStore.edit { it[Keys.LAST_ACTIVE_SESSION_ID] = sessionId }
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

    private fun parseRecentLaunchedApps(raw: String?): List<RecentLaunchedApp> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pkg = obj.optString("pkg").trim()
                    val name = obj.optString("name").trim()
                    val ts = obj.optLong("ts", 0L)
                    if (pkg.isNotBlank() && name.isNotBlank()) {
                        add(RecentLaunchedApp(pkg, name, ts))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeRecentLaunchedApps(list: List<RecentLaunchedApp>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("pkg", item.packageName)
                    put("name", item.appName)
                    put("ts", item.launchedAtMs)
                }
            )
        }
        return arr.toString()
    }
}
