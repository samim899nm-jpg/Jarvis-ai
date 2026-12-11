package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisPrefsDataStore by preferencesDataStore(name = "jarvis_preferences")

data class JarvisUserPreferences(
    val voiceResponsesEnabled: Boolean = true,
    val confirmSensitiveActions: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val VOICE_RESPONSES_ENABLED = booleanPreferencesKey("voice_responses_enabled")
        val CONFIRM_SENSITIVE_ACTIONS = booleanPreferencesKey("confirm_sensitive_actions")
    }

    val preferences: Flow<JarvisUserPreferences> = context.jarvisPrefsDataStore.data.map { prefs ->
        JarvisUserPreferences(
            voiceResponsesEnabled = prefs[Keys.VOICE_RESPONSES_ENABLED] ?: true,
            confirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE_ACTIONS] ?: true
        )
    }

    suspend fun setVoiceResponsesEnabled(enabled: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.VOICE_RESPONSES_ENABLED] = enabled }
    }

    suspend fun setConfirmSensitiveActions(enabled: Boolean) {
        context.jarvisPrefsDataStore.edit { it[Keys.CONFIRM_SENSITIVE_ACTIONS] = enabled }
    }
}
