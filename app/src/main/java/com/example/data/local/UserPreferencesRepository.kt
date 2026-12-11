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
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarEyeColor
import com.example.model.AvatarHairStyleTint
import com.example.model.AvatarOutfitStyle
import com.example.model.AvatarQualityMode
import com.example.ui.components.ParticlePreset
import com.example.ui.components.ParticleQualityTier
import com.example.ui.theme.ThemeScheduleMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisPrefsDataStore by preferencesDataStore(name = "jarvis_preferences")

data class JarvisUserPreferences(
    val voiceResponsesEnabled: Boolean = true,
    val confirmSensitiveActions: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val isDarkTheme: Boolean = true,
    val userName: String = "Commander",
    // Theme & Particle Engine
    val themeId: String = "neon_obsidian",
    val themeScheduleMode: ThemeScheduleMode = ThemeScheduleMode.MANUAL,
    val particlePresetId: String = ParticlePreset.NEURAL_WEB.id,
    val particleEnabled: Boolean = true,
    val particleQuality: ParticleQualityTier = ParticleQualityTier.MEDIUM,
    val particleDensity: Float = 1.0f,
    val particleSpeed: Float = 1.0f,
    val customThemePrimary: Long = 0xFF39FF14,
    val customThemeSecondary: Long = 0xFF00FFA3,
    val customThemeBg: Long = 0xFF000000,
    val customThemeBorderAlpha: Float = 0.65f,
    val customThemeGlow: Float = 0.9f,
    // Voice & Personality
    val personality: AssistantPersonality = AssistantPersonality.PROFESSIONAL,
    val language: AssistantLanguage = AssistantLanguage.AUTO,
    val voiceName: String = "",
    val voicePitch: Float = 1.08f,
    val voiceSpeed: Float = 1.0f,
    val voiceVolume: Float = 0.92f,
    val externalTtsUrl: String = "",
    // Avatar
    val avatarConfig: AvatarAppearanceConfig = AvatarAppearanceConfig(),
    // Gemini Parameters & Usage Stats
    val speedMode: SpeedMode = SpeedMode.MEDIUM,
    val masterPrompt: String = "",
    val aiTemperature: Float = 0.65f,
    val aiMaxTokens: Int = 2200,
    val totalRequests: Int = 0,
    val saveChatHistory: Boolean = true,
    val privacyStrictMode: Boolean = false,
    val backgroundVoiceEnabled: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val VOICE_RESPONSES_ENABLED = booleanPreferencesKey("voice_responses_enabled")
        val CONFIRM_SENSITIVE_ACTIONS = booleanPreferencesKey("confirm_sensitive_actions")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val USER_NAME = stringPreferencesKey("user_name")
        val THEME_ID = stringPreferencesKey("theme_id")
        val THEME_SCHEDULE = stringPreferencesKey("theme_schedule")
        val PARTICLE_PRESET = stringPreferencesKey("particle_preset")
        val PARTICLE_ENABLED = booleanPreferencesKey("particle_enabled")
        val PARTICLE_QUALITY = stringPreferencesKey("particle_quality")
        val PARTICLE_DENSITY = floatPreferencesKey("particle_density")
        val PARTICLE_SPEED = floatPreferencesKey("particle_speed")
        val CUSTOM_PRIMARY = longPreferencesKey("custom_primary")
        val CUSTOM_SECONDARY = longPreferencesKey("custom_secondary")
        val CUSTOM_BG = longPreferencesKey("custom_bg")
        val CUSTOM_BORDER = floatPreferencesKey("custom_border")
        val CUSTOM_GLOW = floatPreferencesKey("custom_glow")
        val PERSONALITY = stringPreferencesKey("personality_id")
        val LANGUAGE = stringPreferencesKey("language_id")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val EXTERNAL_TTS_URL = stringPreferencesKey("external_tts_url")
        val AVATAR_QUALITY = stringPreferencesKey("avatar_quality")
        val AVATAR_OUTFIT = stringPreferencesKey("avatar_outfit")
        val AVATAR_EYE = stringPreferencesKey("avatar_eye")
        val AVATAR_HAIR = stringPreferencesKey("avatar_hair")
        val AVATAR_HOLO = floatPreferencesKey("avatar_holo")
        val AVATAR_AURA = booleanPreferencesKey("avatar_aura")
        val SPEED_MODE = stringPreferencesKey("speed_mode")
        val MASTER_PROMPT = stringPreferencesKey("master_prompt")
        val AI_TEMP = floatPreferencesKey("ai_temp")
        val AI_MAX_TOKENS = intPreferencesKey("ai_max_tokens")
        val TOTAL_REQUESTS = intPreferencesKey("total_requests")
        val SAVE_CHAT_HISTORY = booleanPreferencesKey("save_chat_history")
        val PRIVACY_STRICT = booleanPreferencesKey("privacy_strict")
        val BG_VOICE_ENABLED = booleanPreferencesKey("bg_voice_enabled")
    }

    val preferences: Flow<JarvisUserPreferences> = context.jarvisPrefsDataStore.data.map { p ->
        JarvisUserPreferences(
            voiceResponsesEnabled = p[Keys.VOICE_RESPONSES_ENABLED] ?: true,
            confirmSensitiveActions = p[Keys.CONFIRM_SENSITIVE_ACTIONS] ?: true,
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            isDarkTheme = p[Keys.IS_DARK_THEME] ?: true,
            userName = p[Keys.USER_NAME] ?: "Commander",
            themeId = p[Keys.THEME_ID] ?: "neon_obsidian",
            themeScheduleMode = runCatching {
                ThemeScheduleMode.valueOf(p[Keys.THEME_SCHEDULE] ?: ThemeScheduleMode.MANUAL.name)
            }.getOrDefault(ThemeScheduleMode.MANUAL),
            particlePresetId = p[Keys.PARTICLE_PRESET] ?: ParticlePreset.NEURAL_WEB.id,
            particleEnabled = p[Keys.PARTICLE_ENABLED] ?: true,
            particleQuality = runCatching {
                ParticleQualityTier.valueOf(p[Keys.PARTICLE_QUALITY] ?: ParticleQualityTier.MEDIUM.name)
            }.getOrDefault(ParticleQualityTier.MEDIUM),
            particleDensity = p[Keys.PARTICLE_DENSITY] ?: 1.0f,
            particleSpeed = p[Keys.PARTICLE_SPEED] ?: 1.0f,
            customThemePrimary = p[Keys.CUSTOM_PRIMARY] ?: 0xFF39FF14,
            customThemeSecondary = p[Keys.CUSTOM_SECONDARY] ?: 0xFF00FFA3,
            customThemeBg = p[Keys.CUSTOM_BG] ?: 0xFF000000,
            customThemeBorderAlpha = p[Keys.CUSTOM_BORDER] ?: 0.65f,
            customThemeGlow = p[Keys.CUSTOM_GLOW] ?: 0.9f,
            personality = AssistantPersonality.fromId(p[Keys.PERSONALITY] ?: "professional"),
            language = AssistantLanguage.fromId(p[Keys.LANGUAGE] ?: "auto"),
            voiceName = p[Keys.VOICE_NAME] ?: "",
            voicePitch = p[Keys.VOICE_PITCH] ?: 1.08f,
            voiceSpeed = p[Keys.VOICE_SPEED] ?: 1.0f,
            voiceVolume = p[Keys.VOICE_VOLUME] ?: 0.92f,
            externalTtsUrl = p[Keys.EXTERNAL_TTS_URL] ?: "",
            avatarConfig = AvatarAppearanceConfig(
                qualityMode = AvatarQualityMode.fromId(p[Keys.AVATAR_QUALITY] ?: "medium"),
                outfitStyle = AvatarOutfitStyle.fromId(p[Keys.AVATAR_OUTFIT] ?: "cyber_cyan"),
                eyeColor = AvatarEyeColor.fromId(p[Keys.AVATAR_EYE] ?: "cyan"),
                hairTint = AvatarHairStyleTint.fromId(p[Keys.AVATAR_HAIR] ?: "midnight"),
                hologramIntensity = p[Keys.AVATAR_HOLO] ?: 0.72f,
                showBackdropAura = p[Keys.AVATAR_AURA] ?: true
            ),
            speedMode = SpeedMode.fromId(p[Keys.SPEED_MODE] ?: "medium"),
            masterPrompt = p[Keys.MASTER_PROMPT] ?: "",
            aiTemperature = p[Keys.AI_TEMP] ?: 0.65f,
            aiMaxTokens = p[Keys.AI_MAX_TOKENS] ?: 2200,
            totalRequests = p[Keys.TOTAL_REQUESTS] ?: 0,
            saveChatHistory = p[Keys.SAVE_CHAT_HISTORY] ?: true,
            privacyStrictMode = p[Keys.PRIVACY_STRICT] ?: false,
            backgroundVoiceEnabled = p[Keys.BG_VOICE_ENABLED] ?: false
        )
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

    suspend fun setDarkTheme(isDark: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.IS_DARK_THEME] = isDark }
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

    suspend fun incrementRequestCount() {
        context.jarvisPrefsDataStore.edit {
            it[Keys.TOTAL_REQUESTS] = (it[Keys.TOTAL_REQUESTS] ?: 0) + 1
        }
    }

    suspend fun setTheme(themeId: String, syncParticlePreset: String? = null) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.THEME_ID] = themeId
            if (syncParticlePreset != null) it[Keys.PARTICLE_PRESET] = syncParticlePreset
        }
    }

    suspend fun setThemeScheduleMode(mode: ThemeScheduleMode) {
        context.jarvisPrefsDataStore.edit { it[Keys.THEME_SCHEDULE] = mode.name }
    }

    suspend fun setParticleSettings(
        presetId: String? = null,
        enabled: Boolean? = null,
        quality: ParticleQualityTier? = null,
        density: Float? = null,
        speed: Float? = null
    ) {
        context.jarvisPrefsDataStore.edit {
            if (presetId != null) it[Keys.PARTICLE_PRESET] = presetId
            if (enabled != null) it[Keys.PARTICLE_ENABLED] = enabled
            if (quality != null) it[Keys.PARTICLE_QUALITY] = quality.name
            if (density != null) it[Keys.PARTICLE_DENSITY] = density
            if (speed != null) it[Keys.PARTICLE_SPEED] = speed
        }
    }

    suspend fun saveCustomTheme(primary: Long, secondary: Long, bg: Long, border: Float, glow: Float) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.THEME_ID] = "custom"
            it[Keys.CUSTOM_PRIMARY] = primary
            it[Keys.CUSTOM_SECONDARY] = secondary
            it[Keys.CUSTOM_BG] = bg
            it[Keys.CUSTOM_BORDER] = border
            it[Keys.CUSTOM_GLOW] = glow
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
            it[Keys.VOICE_PITCH] = pitch
            it[Keys.VOICE_SPEED] = speed
            it[Keys.VOICE_VOLUME] = volume
            it[Keys.EXTERNAL_TTS_URL] = externalUrl
        }
    }

    suspend fun setAvatarAppearance(config: AvatarAppearanceConfig) {
        context.jarvisPrefsDataStore.edit {
            it[Keys.AVATAR_QUALITY] = config.qualityMode.id
            it[Keys.AVATAR_OUTFIT] = config.outfitStyle.id
            it[Keys.AVATAR_EYE] = config.eyeColor.id
            it[Keys.AVATAR_HAIR] = config.hairTint.id
            it[Keys.AVATAR_HOLO] = config.hologramIntensity
            it[Keys.AVATAR_AURA] = config.showBackdropAura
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

    suspend fun resetAllPreferences() {
        context.jarvisPrefsDataStore.edit { it.clear() }
    }
}
