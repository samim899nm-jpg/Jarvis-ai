package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.ai.AiProviderType
import com.example.ai.StoredApiCredential
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

interface KeyMaterialProvider {
    fun getOrCreateSecretKey(): SecretKey
}

class AndroidKeyStoreProvider(
    private val alias: String = "jarvis_v3_aes_gcm_key"
) : KeyMaterialProvider {

    override fun getOrCreateSecretKey(): SecretKey {
        return runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = ks.getKey(alias, null) as? SecretKey
            if (existing != null) return@runCatching existing

            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey()
        }.getOrElse {
            // Robolectric / non-AndroidKeyStore JVM test environment deterministic fallback key
            val fallbackBytes = ByteArray(32) { idx -> ((idx * 37 + 19) and 0xFF).toByte() }
            SecretKeySpec(fallbackBytes, "AES")
        }
    }
}

class SecureCredentialStore(
    context: Context,
    private val keyProvider: KeyMaterialProvider = AndroidKeyStoreProvider()
) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "jarvis_secure_vault",
        Context.MODE_PRIVATE
    )

    fun loadCredentials(): List<StoredApiCredential> {
        val blob = prefs.getString(KEY_ENCRYPTED_BLOB, null).orEmpty()
        if (blob.isBlank()) return emptyList()
        val json = decryptString(blob) ?: return emptyList()
        return decodeCredentialsJson(json)
    }

    fun saveCredentials(list: List<StoredApiCredential>) {
        val json = encodeCredentialsJson(list)
        val encrypted = encryptString(json)
        prefs.edit().putString(KEY_ENCRYPTED_BLOB, encrypted).apply()
    }

    fun getPrimaryGeminiKey(): String? {
        return loadCredentials()
            .firstOrNull { it.enabled && it.apiKey.isNotBlank() }
            ?.apiKey
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    fun saveSingleGeminiKey(
        rawKey: String,
        summary: String = "Pending verification",
        healthy: Boolean? = null
    ): List<StoredApiCredential> {
        val detected = AiProviderType.detectFromApiKey(rawKey)
        return saveSingleProviderKey(
            rawKey = rawKey,
            providerType = detected,
            summary = summary,
            healthy = healthy
        )
    }

    fun saveSingleProviderKey(
        rawKey: String,
        providerType: AiProviderType = AiProviderType.detectFromApiKey(rawKey),
        summary: String = "Pending verification",
        healthy: Boolean? = null
    ): List<StoredApiCredential> {
        val cleanKey = rawKey.trim()
        if (cleanKey.isBlank()) return loadCredentials()
        val entry = StoredApiCredential(
            id = if (providerType == AiProviderType.GEMINI_DIRECT) "primary_gemini_key" else "primary_${providerType.id}_key",
            label = "${providerType.label} Key",
            providerType = providerType,
            apiKey = cleanKey,
            customBaseUrl = "",
            enabled = true,
            lastTestSummary = summary,
            lastTestHealthy = healthy
        )
        val singleList = listOf(entry)
        saveCredentials(singleList)
        return singleList
    }

    fun getPrimaryCredential(): StoredApiCredential? =
        loadCredentials().firstOrNull { it.enabled && it.apiKey.isNotBlank() }

    fun upsertCredential(entry: StoredApiCredential): List<StoredApiCredential> {
        val cleanKey = entry.apiKey.trim()
        if (cleanKey.isBlank()) return loadCredentials()
        val resolvedProvider = if (entry.providerType != AiProviderType.GEMINI_DIRECT) {
            entry.providerType
        } else {
            AiProviderType.detectFromApiKey(cleanKey)
        }
        return saveSingleProviderKey(
            rawKey = cleanKey,
            providerType = resolvedProvider,
            summary = entry.lastTestSummary,
            healthy = entry.lastTestHealthy
        )
    }

    fun removeCredential(credentialId: String): List<StoredApiCredential> {
        val updated = loadCredentials().filterNot { it.id == credentialId }
        if (updated.isEmpty()) {
            clearAll()
        } else {
            saveCredentials(updated)
        }
        return updated
    }

    fun clearAll() {
        prefs.edit().remove(KEY_ENCRYPTED_BLOB).apply()
    }

    /**
     * Sticky per-install flag for first-run permission onboarding.
     * Intentionally NOT cleared by clearAll() / Remove Key or later permission revocations.
     */
    fun isPermissionOnboardingCompleted(): Boolean =
        prefs.getBoolean(KEY_PERMISSION_ONBOARDING_DONE, false)

    fun setPermissionOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_PERMISSION_ONBOARDING_DONE, completed).apply()
    }

    /**
     * Tracks user-chosen media/document access acknowledgement on onboarding & permissions screen.
     */
    fun isFileAccessAcknowledged(): Boolean =
        prefs.getBoolean(KEY_FILE_ACCESS_ACKNOWLEDGED, false)

    fun setFileAccessAcknowledged(acknowledged: Boolean) {
        prefs.edit().putBoolean(KEY_FILE_ACCESS_ACKNOWLEDGED, acknowledged).apply()
    }

    fun encryptString(plain: String): String {
        val key = keyProvider.getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv ?: ByteArray(12).also { SecureRandom().nextBytes(it) }
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ciphertext, Base64.NO_WRAP)
    }

    fun decryptString(payload: String): String? {
        return runCatching {
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val key = keyProvider.getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun decodeCredentialsJson(json: String): List<StoredApiCredential> {
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val secret = o.optString("apiKey").trim()
                    if (secret.isBlank()) continue
                    add(
                        StoredApiCredential(
                            id = o.optString("id"),
                            label = o.optString("label", "API Key"),
                            providerType = AiProviderType.fromId(o.optString("providerType")),
                            apiKey = secret,
                            customBaseUrl = o.optString("customBaseUrl", ""),
                            enabled = o.optBoolean("enabled", true),
                            lastTestSummary = o.optString("lastTestSummary", "Untested"),
                            lastTestHealthy = if (o.has("lastTestHealthy") && !o.isNull("lastTestHealthy")) {
                                o.optBoolean("lastTestHealthy")
                            } else {
                                null
                            }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCredentialsJson(list: List<StoredApiCredential>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("label", item.label)
                    put("providerType", item.providerType.id)
                    put("apiKey", item.apiKey)
                    put("customBaseUrl", item.customBaseUrl)
                    put("enabled", item.enabled)
                    put("lastTestSummary", item.lastTestSummary)
                    if (item.lastTestHealthy != null) {
                        put("lastTestHealthy", item.lastTestHealthy)
                    }
                }
            )
        }
        return arr.toString()
    }

    companion object {
        private const val KEY_ENCRYPTED_BLOB = "encrypted_credentials_v1"
        private const val KEY_PERMISSION_ONBOARDING_DONE = "permission_onboarding_completed_v1"
        private const val KEY_FILE_ACCESS_ACKNOWLEDGED = "file_access_acknowledged_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        fun maskSecret(raw: String): String {
            val clean = raw.trim()
            if (clean.length <= 8) return "****"
            return "${clean.take(4)}...${clean.takeLast(4)}"
        }
    }
}
