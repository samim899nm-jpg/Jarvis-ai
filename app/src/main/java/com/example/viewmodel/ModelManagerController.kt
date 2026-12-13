package com.example.viewmodel

import com.example.ai.AiModelCatalog
import com.example.ai.AiModelProfile
import com.example.ai.AiProviderMode
import com.example.ai.AiProviderType
import com.example.ai.AiRoutingRequestConfig
import com.example.ai.ApiKeyTestResult
import com.example.ai.GeminiAiRepository
import com.example.ai.StoredApiCredential
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ModelManagerUiState(
    val credentials: List<StoredApiCredential> = emptyList(),
    val testResults: Map<String, ApiKeyTestResult> = emptyMap(),
    val isTestingHealth: Boolean = false,
    val isTestingAllCredentials: Boolean = false,
    val healthOk: Boolean? = null,
    val healthSummary: String = "Tap Run Health Check to verify live AI connection"
)

class ModelManagerController(
    private val prefsRepo: UserPreferencesRepository,
    private val aiRepo: GeminiAiRepository,
    private val scope: CoroutineScope,
    private val currentPrefs: () -> JarvisUserPreferences
) {
    private val _state = MutableStateFlow(ModelManagerUiState())
    val state: StateFlow<ModelManagerUiState> = _state.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            val migrated = prefsRepo.migrateLegacyPlaintextKeysIfPresent()
            _state.value = _state.value.copy(credentials = migrated)
        }
    }

    fun reloadCredentials() {
        scope.launch(Dispatchers.IO) {
            val list = prefsRepo.getEncryptedCredentials()
            _state.value = _state.value.copy(credentials = list)
        }
    }

    fun buildRoutingConfig(prefs: JarvisUserPreferences = currentPrefs()): AiRoutingRequestConfig {
        val models = prefs.aiModels.ifEmpty { AiModelCatalog.builtInModels }
        val active = models.firstOrNull { it.id == prefs.activeModelId }
            ?: models.firstOrNull { it.enabled }
            ?: models.first()
        val fallbacks = prefs.fallbackModelIds.mapNotNull { id ->
            models.firstOrNull { it.id == id && it.id != active.id }
        }
        return AiRoutingRequestConfig(
            activeModel = active,
            fallbackModels = fallbacks,
            credentials = _state.value.credentials,
            activeCredentialId = prefs.activeCredentialId,
            providerMode = prefs.aiProviderMode,
            timeoutMs = prefs.requestTimeoutSeconds * 1000,
            maxRetries = prefs.maxRetries,
            onCredentialRotated = { newId ->
                scope.launch { prefsRepo.setActiveCredentialId(newId) }
            }
        )
    }

    fun saveQuickGeminiKey(apiKey: String) {
        val clean = apiKey.trim()
        if (clean.isBlank()) return
        val detected = AiProviderType.detectFromApiKey(clean) ?: AiProviderType.GEMINI_DIRECT
        val existing = _state.value.credentials.firstOrNull {
            it.apiKey == clean || (it.providerType == detected && _state.value.credentials.size == 1)
        }
        addOrUpdateCredential(
            label = existing?.label ?: if (detected == AiProviderType.GEMINI_DIRECT) "Gemini API Key" else "${detected.label} Key",
            providerType = detected,
            apiKey = clean,
            existingId = existing?.id
        )
    }

    fun addOrUpdateCredential(
        label: String,
        providerType: AiProviderType,
        apiKey: String,
        customBaseUrl: String = "",
        existingId: String? = null
    ) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return
        val resolvedProvider = AiProviderType.detectFromApiKey(cleanKey)
            ?.takeIf { existingId == null && customBaseUrl.isBlank() }
            ?: providerType
        scope.launch {
            val entry = StoredApiCredential(
                id = existingId ?: UUID.randomUUID().toString(),
                label = label.trim().ifBlank { "${resolvedProvider.label} Key" },
                providerType = resolvedProvider,
                apiKey = cleanKey,
                customBaseUrl = customBaseUrl.trim(),
                enabled = true
            )
            val updated = withContext(Dispatchers.IO) { prefsRepo.saveEncryptedCredential(entry) }
            _state.value = _state.value.copy(credentials = updated)
            prefsRepo.setActiveCredentialId(entry.id)
            prefsRepo.setAiProviderMode(AiProviderMode.CUSTOM_KEYS_ONLY)
            // Ensure built-in models for this provider are active without any manual model setup
            val models = currentPrefs().aiModels
            val curModel = models.firstOrNull { it.id == currentPrefs().activeModelId }
            if (curModel == null || !curModel.enabled || curModel.providerType != resolvedProvider) {
                val targetModel = models.firstOrNull { it.providerType == resolvedProvider && it.enabled }
                    ?: models.firstOrNull { it.providerType == resolvedProvider }
                if (targetModel != null) {
                    if (!targetModel.enabled) {
                        prefsRepo.saveAiModels(models.map { if (it.id == targetModel.id) it.copy(enabled = true) else it })
                    }
                    prefsRepo.setActiveModelId(targetModel.id)
                }
            }
            if (resolvedProvider == AiProviderType.GEMINI_DIRECT) {
                prefsRepo.setFallbackModelIds(listOf("gemini_2_5_pro", "gemini_2_5_flash_lite", "gemini_2_0_flash"))
            }
            testCredential(entry)
        }
    }

    fun toggleCredentialEnabled(id: String) {
        scope.launch {
            val updated = _state.value.credentials.map {
                if (it.id == id) it.copy(enabled = !it.enabled) else it
            }
            withContext(Dispatchers.IO) { prefsRepo.saveAllEncryptedCredentials(updated) }
            _state.value = _state.value.copy(credentials = updated)
        }
    }

    fun deleteCredential(id: String) {
        scope.launch {
            val updated = withContext(Dispatchers.IO) { prefsRepo.removeEncryptedCredential(id) }
            _state.value = _state.value.copy(
                credentials = updated,
                testResults = _state.value.testResults - id
            )
        }
    }

    fun selectActiveCredential(id: String) {
        scope.launch { prefsRepo.setActiveCredentialId(id) }
    }

    fun testCredential(credential: StoredApiCredential) {
        scope.launch {
            _state.value = _state.value.copy(isTestingHealth = true)
            val result = withContext(Dispatchers.IO) {
                aiRepo.testCredential(credential, currentPrefs().aiModels)
            }
            val updatedCreds = _state.value.credentials.map {
                if (it.id == credential.id) {
                    it.copy(lastTestSummary = result.detail, lastTestHealthy = result.isWorking)
                } else {
                    it
                }
            }
            withContext(Dispatchers.IO) { prefsRepo.saveAllEncryptedCredentials(updatedCreds) }
            _state.value = _state.value.copy(
                isTestingHealth = false,
                credentials = updatedCreds,
                testResults = _state.value.testResults + (credential.id to result),
                healthOk = result.isWorking,
                healthSummary = "${credential.label}: ${result.detail}"
            )
        }
    }

    fun testAllCredentials() {
        val list = _state.value.credentials
        if (list.isEmpty() || _state.value.isTestingAllCredentials) return
        scope.launch {
            _state.value = _state.value.copy(isTestingAllCredentials = true)
            val newResults = mutableMapOf<String, ApiKeyTestResult>()
            val models = currentPrefs().aiModels
            withContext(Dispatchers.IO) {
                list.forEach { cred ->
                    newResults[cred.id] = aiRepo.testCredential(cred, models)
                }
            }
            val updatedCreds = list.map { cred ->
                val r = newResults[cred.id]
                if (r != null) cred.copy(lastTestSummary = r.detail, lastTestHealthy = r.isWorking)
                else cred
            }
            withContext(Dispatchers.IO) { prefsRepo.saveAllEncryptedCredentials(updatedCreds) }
            val workingCount = newResults.values.count { it.isWorking }
            _state.value = _state.value.copy(
                isTestingAllCredentials = false,
                credentials = updatedCreds,
                testResults = newResults,
                healthOk = workingCount > 0,
                healthSummary = "$workingCount/${list.size} credentials active"
            )
        }
    }

    fun verifyActiveHealth() {
        if (_state.value.isTestingHealth) return
        scope.launch {
            _state.value = _state.value.copy(
                isTestingHealth = true,
                healthSummary = "Verifying active provider & model..."
            )
            val cfg = buildRoutingConfig()
            val (ok, msg) = withContext(Dispatchers.IO) { aiRepo.pingHealth(cfg) }
            _state.value = _state.value.copy(
                isTestingHealth = false,
                healthOk = ok,
                healthSummary = msg
            )
        }
    }

    fun selectActiveModel(modelId: String) {
        scope.launch {
            prefsRepo.setActiveModelId(modelId)
            val model = currentPrefs().aiModels.firstOrNull { it.id == modelId }
            if (model != null && model.providerType != AiProviderType.FIREBASE_AI &&
                currentPrefs().aiProviderMode == AiProviderMode.FIREBASE_ONLY
            ) {
                prefsRepo.setAiProviderMode(AiProviderMode.AUTO)
            }
        }
    }

    fun saveCustomModel(
        displayName: String,
        modelSlug: String,
        providerType: AiProviderType,
        supportsVision: Boolean,
        contextWindow: Int,
        customBaseUrl: String = "",
        editId: String? = null
    ) {
        val slug = modelSlug.trim()
        if (slug.isBlank()) return
        scope.launch {
            val current = currentPrefs().aiModels.toMutableList()
            val id = editId ?: "custom_${UUID.randomUUID().toString().take(8)}"
            val item = AiModelProfile(
                id = id,
                displayName = displayName.trim().ifBlank { slug },
                modelSlug = slug,
                providerType = providerType,
                supportsVision = supportsVision,
                supportsStreaming = true,
                contextWindow = contextWindow.coerceIn(2048, 2_000_000),
                customBaseUrl = customBaseUrl.trim(),
                enabled = true,
                isBuiltIn = false
            )
            val idx = current.indexOfFirst { it.id == id }
            if (idx >= 0) current[idx] = item else current.add(0, item)
            prefsRepo.saveAiModels(current)
            prefsRepo.setActiveModelId(id)
        }
    }

    fun toggleModelEnabled(modelId: String) {
        scope.launch {
            val updated = currentPrefs().aiModels.map {
                if (it.id == modelId) it.copy(enabled = !it.enabled) else it
            }
            prefsRepo.saveAiModels(updated)
        }
    }

    fun deleteModel(modelId: String) {
        scope.launch {
            val updated = currentPrefs().aiModels.filterNot { it.id == modelId }
            if (updated.isNotEmpty()) {
                prefsRepo.saveAiModels(updated)
                if (currentPrefs().activeModelId == modelId) {
                    prefsRepo.setActiveModelId(updated.first().id)
                }
            }
        }
    }

    fun toggleFallbackModel(modelId: String) {
        scope.launch {
            val cur = currentPrefs().fallbackModelIds.toMutableList()
            if (modelId in cur) cur.remove(modelId) else cur.add(modelId)
            prefsRepo.setFallbackModelIds(cur)
        }
    }
}
