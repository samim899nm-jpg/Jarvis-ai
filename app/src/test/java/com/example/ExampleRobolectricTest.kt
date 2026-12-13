package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiModelCatalog
import com.example.ai.AiModelProfile
import com.example.ai.AiProviderType
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisUserPreferences
import com.example.model.AccentPreset
import com.example.model.AiOrbState
import com.example.model.AnimationQuality
import com.example.model.DeviceTelemetry
import com.example.model.ThemeMode
import com.example.security.SecureCredentialStore
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsCenterScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.JarvisV3Theme
import com.example.viewmodel.ChatRuntimeState
import com.example.viewmodel.ModelManagerUiState
import com.example.voice.FemaleVoiceUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun readStringFromContext_matchesAppName() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Jarvis", appName)
    }

    @Test
    fun aiModelCatalog_roundTripsCustomAndBuiltInModels() {
        val custom = AiModelProfile(
            id = "custom_1",
            displayName = "DeepSeek R1",
            modelSlug = "deepseek/deepseek-r1",
            providerType = AiProviderType.OPENROUTER,
            supportsVision = false,
            contextWindow = 64_000,
            customBaseUrl = "https://openrouter.ai/api/v1",
            enabled = true,
            isBuiltIn = false
        )
        val list = listOf(custom) + AiModelCatalog.builtInModels
        val encoded = AiModelCatalog.encodeModelsJson(list)
        val decoded = AiModelCatalog.decodeModelsJson(encoded)

        assertEquals(list.size, decoded.size)
        assertEquals("deepseek/deepseek-r1", decoded.first().modelSlug)
        assertEquals(AiProviderType.OPENROUTER, decoded.first().providerType)
        assertFalse(decoded.first().supportsVision)
        assertTrue(AiModelCatalog.decodeModelsJson("").isNotEmpty())
    }

    @Test
    fun secureCredentialStore_encryptsAndRoundTripsApiKeys() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SecureCredentialStore(context)
        store.clearAll()

        val rawSecret = "AIzaSyTestSecretKeyValue1234567890"
        val encrypted = store.encryptString(rawSecret)
        assertFalse(encrypted.contains(rawSecret))
        assertEquals(rawSecret, store.decryptString(encrypted))

        store.upsertCredential(
            com.example.ai.StoredApiCredential(
                id = "cred_1",
                label = "Personal Gemini",
                providerType = AiProviderType.GEMINI_DIRECT,
                apiKey = rawSecret
            )
        )
        val loaded = store.loadCredentials()
        assertEquals(1, loaded.size)
        assertEquals(rawSecret, loaded.first().apiKey)
        assertEquals("Personal Gemini", loaded.first().label)
    }

    @Test
    fun onboardingScreen_savesNameAndOptionalApiKeyAndCompletesFlow() {
        var savedName = ""
        var savedProvider: AiProviderType? = null
        var savedApiKey = ""
        var completed = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                OnboardingScreen(
                    initialName = "",
                    onSetName = { savedName = it },
                    onPreviewVoice = {},
                    onComplete = { completed = true },
                    onSaveApiKey = { provider, key ->
                        savedProvider = provider
                        savedApiKey = key
                    }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_name_input").performScrollTo().performTextReplacement("Samim")
        composeRule.onNodeWithTag("onboarding_api_key_input").performScrollTo().performTextReplacement("AIzaSyOnboardingTestKey12345")
        composeRule.onNodeWithTag("onboarding_start_btn").performScrollTo().performClick()

        assertEquals("Samim", savedName)
        assertEquals(AiProviderType.GEMINI_DIRECT, savedProvider)
        assertEquals("AIzaSyOnboardingTestKey12345", savedApiKey)
        assertTrue(completed)
    }

    @Test
    fun homeScreen_displaysOrbAndTriggersQuickActions() {
        var openedVoice = false
        var openedChat = false
        var openedModels = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                HomeScreen(
                    prefs = JarvisUserPreferences(userName = "Samim", animationQuality = AnimationQuality.LOW),
                    orbState = AiOrbState.IDLE,
                    audioLevel = 0.1f,
                    telemetry = DeviceTelemetry(batteryPercent = 88, networkConnected = true, networkType = "Wi-Fi"),
                    modelState = ModelManagerUiState(),
                    recentSessions = listOf(ConversationSessionEntity(id = 1L, title = "Kotlin Bug Fix", modelId = "Gemini 2.5 Flash")),
                    recentActions = emptyList(),
                    isFloatingOrbActive = false,
                    onOrbClick = { openedVoice = true },
                    onOpenVoice = { openedVoice = true },
                    onNewChat = { openedChat = true },
                    onOpenSession = {},
                    onOpenTool = {},
                    onOpenDeviceAssistant = {},
                    onOpenModelManager = { openedModels = true },
                    onToggleFloatingOrb = {},
                    onOpenSearch = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithTag("home_ai_orb").assertIsDisplayed()
        composeRule.onNodeWithTag("home_api_key_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_model_pill").performScrollTo().performClick()
        assertTrue(openedModels)

        composeRule.onNodeWithTag("quick_voice_tile").performScrollTo().performClick()
        assertTrue(openedVoice)

        composeRule.onNodeWithTag("quick_chat_tile").performScrollTo().performClick()
        assertTrue(openedChat)

        composeRule.onNodeWithText("Kotlin Bug Fix").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun voiceAssistantScreen_showsMissingFemaleVoiceWarningAndControls() {
        var installClicked = false
        var stopGenClicked = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.CYAN) {
                VoiceAssistantScreen(
                    prefs = JarvisUserPreferences(),
                    orbState = AiOrbState.THINKING,
                    audioLevel = 0.4f,
                    voiceState = FemaleVoiceUiState(
                        voiceAvailabilityWarning = "No female Bengali voice installed."
                    ),
                    streamingReply = "Generating reply...",
                    lastReply = "",
                    isAiGenerating = true,
                    networkConnected = true,
                    onStartListening = {},
                    onStopListening = {},
                    onToggleMute = {},
                    onPauseSpeech = {},
                    onResumeSpeech = {},
                    onStopSpeech = {},
                    onReplaySpeech = {},
                    onToggleContinuous = {},
                    onStopGeneration = { stopGenClicked = true },
                    onSendTextCommand = {},
                    onOpenVoiceSettings = {},
                    onInstallTtsData = { installClicked = true },
                    onEndSession = {}
                )
            }
        }

        composeRule.onNodeWithTag("voice_hero_orb").assertIsDisplayed()
        composeRule.onNodeWithText("Install Voice").performClick()
        assertTrue(installClicked)

        composeRule.onNodeWithTag("voice_stop_button").performClick()
        assertTrue(stopGenClicked)
    }

    @Test
    fun chatScreen_composesAndStopsStreamingGeneration() {
        var sentPrompt = ""
        var stopped = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                ChatScreen(
                    prefs = JarvisUserPreferences(),
                    chatState = ChatRuntimeState(isStreaming = true, streamingText = "Partial stream"),
                    messages = emptyList(),
                    sessions = emptyList(),
                    orbState = AiOrbState.THINKING,
                    audioLevel = 0.2f,
                    onSend = { p, _, _, _ -> sentPrompt = p },
                    onStopGeneration = { stopped = true },
                    onRegenerate = {},
                    onEditAndResend = { _, _ -> },
                    onDeleteMessage = {},
                    onSpeak = {},
                    onShare = {},
                    onStartVoice = {},
                    onNewChat = {},
                    onSelectSession = {},
                    onRenameSession = { _, _ -> },
                    onTogglePinSession = {},
                    onDeleteSession = {},
                    onOpenModelManager = {}
                )
            }
        }

        composeRule.onNodeWithTag("chat_stop_button").performClick()
        assertTrue(stopped)

        composeRule.onNodeWithTag("chat_input_field").performTextInput("Explain Kotlin coroutines")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        assertEquals("Explain Kotlin coroutines", sentPrompt)
    }

    @Test
    fun modelManagerAndSettings_triggerAddKeyAndThemeModeCallbacks() {
        var savedKeyLabel = ""
        var savedKeyValue = ""

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.LIGHT, AccentPreset.EMERALD) {
                ModelManagerScreen(
                    prefs = JarvisUserPreferences(themeMode = ThemeMode.LIGHT),
                    modelState = ModelManagerUiState(),
                    onRunHealthCheck = {},
                    onTestAllCredentials = {},
                    onTestCredential = {},
                    onSaveCredential = { label, _, secret, _, _ ->
                        savedKeyLabel = label
                        savedKeyValue = secret
                    },
                    onToggleCredentialEnabled = {},
                    onDeleteCredential = {},
                    onSelectCredential = {},
                    onSelectModel = {},
                    onToggleModelEnabled = {},
                    onToggleFallbackModel = {},
                    onSaveCustomModel = { _, _, _, _, _, _, _ -> },
                    onDeleteModel = {},
                    onSetProviderMode = {},
                    onSetSpeedMode = {},
                    onSetTimeoutAndRetries = { _, _ -> },
                    onSetTemperatureAndTokens = { _, _ -> },
                    onSetMasterPrompt = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("add_api_key_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("cred_label_input").performScrollTo().performTextReplacement("Work Key")
        composeRule.onNodeWithTag("cred_secret_input").performScrollTo().performTextReplacement("AIzaSyDummyKeyForTest123456")
        composeRule.onNodeWithTag("cred_save_btn").performScrollTo().performClick()

        assertEquals("Work Key", savedKeyLabel)
        assertEquals("AIzaSyDummyKeyForTest123456", savedKeyValue)
    }

    @Test
    fun settingsScreen_switchesThemeMode() {
        var chosenMode: ThemeMode? = null

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                SettingsCenterScreen(
                    prefs = JarvisUserPreferences(),
                    voiceState = FemaleVoiceUiState(),
                    modelState = ModelManagerUiState(),
                    isFloatingActive = false,
                    accessibilityEnabled = false,
                    onSetUserName = {},
                    onSetThemeMode = { chosenMode = it },
                    onSetAccentPreset = {},
                    onSetAnimationQuality = {},
                    onSetCompactChat = {},
                    onSetPersonality = {},
                    onSetVoiceResponses = {},
                    onUpdateVoice = { _, _, _, _, _, _ -> },
                    onPreviewVoice = {},
                    onRefreshVoices = {},
                    onInstallVoiceData = {},
                    onOpenTtsSettings = {},
                    onOpenModelManager = {},
                    onOpenDeviceAssistant = {},
                    onToggleFloatingOrb = {},
                    onSetConfirmActions = {},
                    onSetSaveHistory = {},
                    onSetStrictPrivacy = {},
                    onExportMemory = {},
                    onClearChats = {},
                    onClearActionLogs = {},
                    onResetAll = {}
                )
            }
        }

        composeRule.onNodeWithTag("theme_mode_light").performClick()
        assertEquals(ThemeMode.LIGHT, chosenMode)
    }

    @Test
    fun modelManager_quickGeminiKeySave_triggersCallback() {
        var quickSavedKey = ""

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                ModelManagerScreen(
                    prefs = JarvisUserPreferences(),
                    modelState = ModelManagerUiState(),
                    onRunHealthCheck = {},
                    onTestAllCredentials = {},
                    onTestCredential = {},
                    onSaveCredential = { _, _, _, _, _ -> },
                    onToggleCredentialEnabled = {},
                    onDeleteCredential = {},
                    onSelectCredential = {},
                    onSelectModel = {},
                    onToggleModelEnabled = {},
                    onToggleFallbackModel = {},
                    onSaveCustomModel = { _, _, _, _, _, _, _ -> },
                    onDeleteModel = {},
                    onSetProviderMode = {},
                    onSetSpeedMode = {},
                    onSetTimeoutAndRetries = { _, _ -> },
                    onSetTemperatureAndTokens = { _, _ -> },
                    onSetMasterPrompt = {},
                    onQuickSaveGeminiKey = { quickSavedKey = it },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("quick_gemini_key_input")
            .performScrollTo()
            .performTextReplacement("  AIzaSyQuickOneTapKey98765  ")
        composeRule.onNodeWithTag("quick_gemini_key_save_btn")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("AIzaSyQuickOneTapKey98765", quickSavedKey)
    }

    @Test
    fun settingsScreen_togglesLiteMode() {
        var toggledLiteMode: Boolean? = null

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                SettingsCenterScreen(
                    prefs = JarvisUserPreferences(liteModeEnabled = true),
                    voiceState = FemaleVoiceUiState(),
                    modelState = ModelManagerUiState(),
                    isFloatingActive = false,
                    accessibilityEnabled = false,
                    onSetUserName = {},
                    onSetThemeMode = {},
                    onSetAccentPreset = {},
                    onSetAnimationQuality = {},
                    onSetCompactChat = {},
                    onSetLiteMode = { toggledLiteMode = it },
                    onSetPersonality = {},
                    onSetVoiceResponses = {},
                    onUpdateVoice = { _, _, _, _, _, _ -> },
                    onPreviewVoice = {},
                    onRefreshVoices = {},
                    onInstallVoiceData = {},
                    onOpenTtsSettings = {},
                    onOpenModelManager = {},
                    onOpenDeviceAssistant = {},
                    onToggleFloatingOrb = {},
                    onSetConfirmActions = {},
                    onSetSaveHistory = {},
                    onSetStrictPrivacy = {},
                    onExportMemory = {},
                    onClearChats = {},
                    onClearActionLogs = {},
                    onResetAll = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_lite_mode_switch")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(false, toggledLiteMode)
    }

    @Test
    fun settingsScreen_selectsAiNaturalVoicePersona() {
        var enabledResult: Boolean? = null
        var personaResult = ""

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                SettingsCenterScreen(
                    prefs = JarvisUserPreferences(aiNaturalVoiceEnabled = true, geminiVoicePersona = "Aoede"),
                    voiceState = FemaleVoiceUiState(),
                    modelState = ModelManagerUiState(),
                    isFloatingActive = false,
                    accessibilityEnabled = false,
                    onSetUserName = {},
                    onSetThemeMode = {},
                    onSetAccentPreset = {},
                    onSetAnimationQuality = {},
                    onSetCompactChat = {},
                    onSetLiteMode = {},
                    onSetPersonality = {},
                    onSetVoiceResponses = {},
                    onSetAiNaturalVoice = { enabled, persona ->
                        enabledResult = enabled
                        personaResult = persona
                    },
                    onUpdateVoice = { _, _, _, _, _, _ -> },
                    onPreviewVoice = {},
                    onRefreshVoices = {},
                    onInstallVoiceData = {},
                    onOpenTtsSettings = {},
                    onOpenModelManager = {},
                    onOpenDeviceAssistant = {},
                    onToggleFloatingOrb = {},
                    onSetConfirmActions = {},
                    onSetSaveHistory = {},
                    onSetStrictPrivacy = {},
                    onExportMemory = {},
                    onClearChats = {},
                    onClearActionLogs = {},
                    onResetAll = {}
                )
            }
        }

        composeRule.onNodeWithTag("voice_persona_Kore")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(true, enabledResult)
        assertEquals("Kore", personaResult)
    }
}
