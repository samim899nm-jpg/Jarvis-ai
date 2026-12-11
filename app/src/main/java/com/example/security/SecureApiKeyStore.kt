package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.vaultDataStore by preferencesDataStore(name = "jarvis_secure_vault")

data class StoredApiKeySummary(
    val hasGeminiKey: Boolean = false,
    val geminiKeyMasked: String = "",
    val hasOpenRouterKey: Boolean = false,
    val openRouterKeyMasked: String = ""
)

class SecureApiKeyStore(private val context: Context) {

    private object Keys {
        val GEMINI_ENC = stringPreferencesKey("gemini_api_key_enc")
        val OPENROUTER_ENC = stringPreferencesKey("openrouter_api_key_enc")
    }

    val keySummary: Flow<StoredApiKeySummary> = context.vaultDataStore.data.map { prefs ->
        val gemRaw = prefs[Keys.GEMINI_ENC]?.let { decryptSafe(it) }.orEmpty()
        val orRaw = prefs[Keys.OPENROUTER_ENC]?.let { decryptSafe(it) }.orEmpty()
        StoredApiKeySummary(
            hasGeminiKey = gemRaw.isNotBlank(),
            geminiKeyMasked = maskApiKey(gemRaw),
            hasOpenRouterKey = orRaw.isNotBlank(),
            openRouterKeyMasked = maskApiKey(orRaw)
        )
    }

    suspend fun saveGeminiKey(apiKey: String) {
        val clean = apiKey.trim()
        context.vaultDataStore.edit { prefs ->
            if (clean.isEmpty()) prefs.remove(Keys.GEMINI_ENC)
            else prefs[Keys.GEMINI_ENC] = encryptSafe(clean)
        }
    }

    suspend fun saveOpenRouterKey(apiKey: String) {
        val clean = apiKey.trim()
        context.vaultDataStore.edit { prefs ->
            if (clean.isEmpty()) prefs.remove(Keys.OPENROUTER_ENC)
            else prefs[Keys.OPENROUTER_ENC] = encryptSafe(clean)
        }
    }

    suspend fun getGeminiKey(): String {
        val enc = context.vaultDataStore.data.first()[Keys.GEMINI_ENC] ?: return ""
        return decryptSafe(enc)
    }

    suspend fun getOpenRouterKey(): String {
        val enc = context.vaultDataStore.data.first()[Keys.OPENROUTER_ENC] ?: return ""
        return decryptSafe(enc)
    }

    suspend fun clearAllKeys() {
        context.vaultDataStore.edit { it.clear() }
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .apply { init(spec) }
            .generateKey()
    }

    private fun encryptSafe(plain: String): String {
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    private fun decryptSafe(encoded: String): String {
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 14) return ""
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size <= 1 + ivLen) return ""
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val ct = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "jarvis_api_vault_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        fun maskApiKey(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            if (trimmed.length <= 8) return "••••••••"
            val prefix = trimmed.take(4)
            val suffix = trimmed.takeLast(4)
            return "$prefix••••••••$suffix"
        }
    }
}
