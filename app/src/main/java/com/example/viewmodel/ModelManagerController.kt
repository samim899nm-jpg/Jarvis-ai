package com.example.viewmodel

import com.example.ai.AiErrorCategory
import com.example.ai.AiProviderType
import com.example.ai.DirectGeminiRestClient
import com.example.ai.DiscoveredGeminiModel
import com.example.ai.GeminiAiRepository
import com.example.ai.StoredApiCredential
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class KeyConnectionStatus {
    NO_KEY,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class ModelManagerUiState(
    val credentials: List<StoredApiCredential> = emptyList(),
    val hasKey: Boolean = false,
    val maskedKey: String = "",
    val isValidating: Boolean = false,
    val connectionStatus: KeyConnectionStatus = KeyConnectionStatus.NO_KEY,
    val errorCategory: AiErrorCategory? = null,
    val statusMessage: String = "Enter any AI API key (Gemini, OpenAI, Groq, OpenRouter, Claude, etc.) to connect.",
    val activeProviderType: AiProviderType = AiProviderType.GEMINI_DIRECT,
    val activeModelDisplayName: String = "",
    val discoveredChatModels: List<DiscoveredGeminiModel> = emptyList(),
    val discoveredTtsModels: List<DiscoveredGeminiModel> = emptyList(),
    val healthOk: Boolean? = null,
    val healthSummary: String = "Add your API key to connect.",
    val lastKeyRejectedInChat: Boolean = false
) {
    val topThreeModels: List<DiscoveredGeminiModel>
        get() = discoveredChatModels.take(3)
}

class ModelManagerController(
    private val prefsRepo: UserPreferencesRepository,
    private val aiRepo: GeminiAiRepository,
    private val scope: CoroutineScope,
    private val currentPrefs: () -> JarvisUserPreferences
) {
    private val _state = MutableStateFlow(ModelManagerUiState())
    val state: StateFlow<ModelManagerUiState> = _state.asStateFlow()

    private var validationJob: Job? = null
    private var pendingOnboardingKey: String? = null

    init {
        scope.launch {
            val migrated = withContext(Dispatchers.IO) { prefsRepo.migrateLegacyPlaintextKeysIfPresent() }
            val primary = migrated.firstOrNull { it.enabled && it.apiKey.isNotBlank() }
            if (primary == null) {
                _state.value = ModelManagerUiState()
                return@launch
            }
            val masked = DirectGeminiRestClient.maskApiKey(primary.apiKey)
            val provider = if (primary.providerType != AiProviderType.GEMINI_DIRECT) {
                primary.providerType
            } else {
                AiProviderType.detectFromApiKey(primary.apiKey)
            }
            val cachedChat = withContext(Dispatchers.IO) { aiRepo.getCachedChatModels(primary.apiKey, provider) }
            val cachedTts = withContext(Dispatchers.IO) { aiRepo.getCachedTtsModels(primary.apiKey) }
            val savedModelName = currentPrefs().activeDiscoveredModelName
                .ifBlank { cachedChat.firstOrNull()?.displayName.orEmpty() }

            _state.value = ModelManagerUiState(
                credentials = listOf(primary),
                hasKey = true,
                maskedKey = masked,
                isValidating = false,
                connectionStatus = if (primary.lastTestHealthy == true || cachedChat.isNotEmpty()) {
                    KeyConnectionStatus.CONNECTED
                } else {
                    KeyConnectionStatus.ERROR
                },
                statusMessage = primary.lastTestSummary.ifBlank {
                    if (cachedChat.isNotEmpty()) "Connected (${cachedChat.first().displayName})" else "Tap Retry to verify connection."
                },
                activeProviderType = provider,
                activeModelDisplayName = savedModelName,
                discoveredChatModels = cachedChat,
                discoveredTtsModels = cachedTts,
                healthOk = primary.lastTestHealthy ?: cachedChat.isNotEmpty(),
                healthSummary = primary.lastTestSummary.ifBlank { "Ready" }
            )

            // Ensure catalog is populated/refreshed in background if cache is empty or expired (>24h)
            if (cachedChat.isEmpty()) {
                refreshDiscoveryQuietly(primary.apiKey, provider)
            }
        }
    }

    fun getActiveGeminiKey(): String? {
        return _state.value.credentials
            .firstOrNull { it.enabled && it.apiKey.isNotBlank() }
            ?.apiKey
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: prefsRepo.getPrimaryGeminiKey()
    }

    fun saveQuickGeminiKey(apiKey: String) {
        saveAndValidateGeminiKey(apiKey)
    }

    fun saveAndValidateGeminiKey(rawKey: String, providerHint: AiProviderType? = null) {
        val cleanKey = rawKey.trim()
        if (cleanKey.isBlank()) {
            _state.value = _state.value.copy(
                connectionStatus = if (_state.value.hasKey) _state.value.connectionStatus else KeyConnectionStatus.NO_KEY,
                errorCategory = AiErrorCategory.INVALID_KEY,
                statusMessage = "Paste a non-empty AI API key.",
                healthOk = false,
                healthSummary = "API key cannot be empty."
            )
            return
        }

        val detectedProvider = AiProviderType.detectFromApiKey(cleanKey, providerHint)
        val hadSavedKey = _state.value.hasKey
        val previousKey = getActiveGeminiKey()
        if (previousKey != null && previousKey != cleanKey) {
            aiRepo.clearModelCache()
        }
        if (!hadSavedKey) {
            pendingOnboardingKey = cleanKey
        }

        validationJob?.cancel()
        validationJob = scope.launch {
            val masked = DirectGeminiRestClient.maskApiKey(cleanKey)
            val preSaved = if (hadSavedKey) {
                val saved = withContext(Dispatchers.IO) {
                    prefsRepo.saveSingleProviderKey(
                        rawKey = cleanKey,
                        providerType = detectedProvider,
                        summary = "Connecting to ${detectedProvider.shortName} & finding top 3 fast models...",
                        healthy = null
                    )
                }
                prefsRepo.setActiveCredentialId(saved.firstOrNull()?.id.orEmpty())
                saved
            } else {
                _state.value.credentials
            }

            _state.value = _state.value.copy(
                credentials = preSaved,
                hasKey = hadSavedKey,
                maskedKey = masked,
                isValidating = true,
                connectionStatus = KeyConnectionStatus.CONNECTING,
                errorCategory = null,
                activeProviderType = detectedProvider,
                statusMessage = "Validating ${detectedProvider.shortName} key & selecting top 3 fast models...",
                healthOk = null,
                healthSummary = "Connecting..."
            )

            try {
                val outcome = withContext(Dispatchers.IO) {
                    aiRepo.validateAndConnectKey(cleanKey, providerHint = detectedProvider)
                }
                val topModelName = outcome.activeModel?.displayName
                    ?: outcome.discoveredChatModels.firstOrNull()?.displayName
                    ?: ""
                val summary = outcome.testResult.detail
                val shouldPersistKey = outcome.isValid || hadSavedKey
                val updatedCreds = if (shouldPersistKey) {
                    val savedCreds = withContext(Dispatchers.IO) {
                        prefsRepo.saveSingleProviderKey(
                            rawKey = cleanKey,
                            providerType = detectedProvider,
                            summary = summary,
                            healthy = outcome.isValid
                        )
                    }
                    prefsRepo.setActiveCredentialId(savedCreds.firstOrNull()?.id.orEmpty())
                    pendingOnboardingKey = null
                    savedCreds
                } else {
                    emptyList()
                }
                if (outcome.isValid && topModelName.isNotBlank()) {
                    prefsRepo.setActiveDiscoveredModelName(topModelName)
                }

                _state.value = ModelManagerUiState(
                    credentials = updatedCreds,
                    hasKey = shouldPersistKey,
                    maskedKey = masked,
                    isValidating = false,
                    connectionStatus = if (outcome.isValid) KeyConnectionStatus.CONNECTED else KeyConnectionStatus.ERROR,
                    errorCategory = outcome.testResult.errorCategory,
                    statusMessage = summary,
                    activeProviderType = detectedProvider,
                    activeModelDisplayName = topModelName,
                    discoveredChatModels = outcome.discoveredChatModels,
                    discoveredTtsModels = outcome.discoveredTtsModels,
                    healthOk = outcome.isValid,
                    healthSummary = summary
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = "Connection failed. Check internet and tap Retry."
                _state.value = _state.value.copy(
                    hasKey = hadSavedKey,
                    isValidating = false,
                    connectionStatus = KeyConnectionStatus.ERROR,
                    errorCategory = AiErrorCategory.NETWORK_OR_SERVER,
                    statusMessage = msg,
                    healthOk = false,
                    healthSummary = msg
                )
            } finally {
                if (_state.value.isValidating) {
                    _state.value = _state.value.copy(isValidating = false)
                }
            }
        }
    }

    fun retryConnection() {
        val currentKey = getActiveGeminiKey() ?: pendingOnboardingKey
        if (currentKey.isNullOrBlank()) {
            _state.value = _state.value.copy(
                hasKey = false,
                connectionStatus = KeyConnectionStatus.NO_KEY,
                errorCategory = AiErrorCategory.INVALID_KEY,
                statusMessage = "Enter your Google Gemini API key first.",
                healthOk = false,
                healthSummary = "No API key saved."
            )
            return
        }
        saveAndValidateGeminiKey(currentKey)
    }

    fun recordActiveModelUsed(displayName: String) {
        val clean = displayName.trim()
        if (clean.isBlank()) return
        if (_state.value.activeModelDisplayName != clean || _state.value.lastKeyRejectedInChat) {
            _state.value = _state.value.copy(
                activeModelDisplayName = clean,
                lastKeyRejectedInChat = false
            )
            scope.launch { prefsRepo.setActiveDiscoveredModelName(clean) }
        }
    }

    fun markKeyRejectedInChat(reason: String = "Your stored Gemini API key was rejected.") {
        _state.value = _state.value.copy(
            connectionStatus = KeyConnectionStatus.ERROR,
            errorCategory = AiErrorCategory.INVALID_KEY,
            statusMessage = reason,
            healthOk = false,
            lastKeyRejectedInChat = true
        )
    }

    fun clearKeyRejectedFlag() {
        if (_state.value.lastKeyRejectedInChat) {
            _state.value = _state.value.copy(lastKeyRejectedInChat = false)
        }
    }

    fun removeKeyAndClearAll(onClearConversationState: suspend () -> Unit = {}) {
        validationJob?.cancel()
        validationJob = scope.launch {
            withContext(Dispatchers.IO) {
                prefsRepo.clearEncryptedCredentials()
                aiRepo.clearModelCache()
            }
            prefsRepo.setActiveCredentialId("")
            prefsRepo.setActiveDiscoveredModelName("")
            runCatching { onClearConversationState() }
            _state.value = ModelManagerUiState(
                statusMessage = "API key, model cache, and conversation state cleared."
            )
        }
    }

    private fun refreshDiscoveryQuietly(apiKey: String, provider: AiProviderType = AiProviderType.detectFromApiKey(apiKey)) {
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                aiRepo.refreshModelsForKey(apiKey, forceRefresh = false, provider = provider)
            }
            if (outcome.chatModels.isNotEmpty()) {
                val top = outcome.chatModels.first().displayName
                prefsRepo.setActiveDiscoveredModelName(top)
                _state.value = _state.value.copy(
                    connectionStatus = KeyConnectionStatus.CONNECTED,
                    activeProviderType = provider,
                    activeModelDisplayName = top,
                    discoveredChatModels = outcome.chatModels,
                    discoveredTtsModels = outcome.ttsModels,
                    healthOk = true,
                    healthSummary = "Connected ($top)"
                )
            }
        }
    }
}
