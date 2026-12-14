package com.example

import android.app.KeyguardManager
import android.content.Context
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiErrorCategory
import com.example.ai.ConnectivityProbe
import com.example.ai.DirectGeminiRestClient
import com.example.ai.OnlineBackoffPolicy
import com.example.ai.PhoneticBanglaTransliterator
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisUserPreferences
import com.example.model.AccentPreset
import com.example.model.AiOrbState
import com.example.model.AssistantLanguage
import com.example.model.DeviceTelemetry
import com.example.model.PermissionStatusItem
import com.example.model.ThemeMode
import com.example.security.SecureCredentialStore
import com.example.services.JarvisAccessibilityService
import com.example.services.JarvisFloatingOverlayService
import com.example.ui.screens.ApiKeyOnboardingScreen
import com.example.ui.screens.CapabilitiesScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PermissionOnboardingScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsCenterScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.JarvisV3Theme
import com.example.viewmodel.ChatRuntimeState
import com.example.viewmodel.KeyConnectionStatus
import com.example.viewmodel.ModelManagerUiState
import com.example.voice.ChatInputMicState
import com.example.voice.ChatInputVoiceHelper
import com.example.voice.FemaleVoiceUiState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class Revision8VerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun connectivityBackoffPolicy_retries1s2s4sWhenOnlineValidatedAndFastFailsOffline() = runTest {
        val onlineProbe = object : ConnectivityProbe {
            override fun isOnlineValidated(): Boolean = true
        }
        val recordedDelays = mutableListOf<Long>()
        var attempts = 0
        val recovered = OnlineBackoffPolicy.runWithBackoff(
            connectivityProbe = onlineProbe,
            delayFn = { recordedDelays.add(it) },
            isTransientFailure = { it == "RETRY" },
            isConnectionError = { false },
            onOfflineFastFail = { "OFFLINE" }
        ) { attempt ->
            attempts++
            if (attempt < 3) "RETRY" else "OK"
        }
        assertEquals("OK", recovered)
        assertEquals(4, attempts)
        assertEquals(listOf(1_000L, 2_000L, 4_000L), recordedDelays)

        val offlineProbe = object : ConnectivityProbe {
            override fun isOnlineValidated(): Boolean = false
        }
        var offlineAttempted = false
        val offlineRes = OnlineBackoffPolicy.runWithBackoff(
            connectivityProbe = offlineProbe,
            delayFn = {},
            isTransientFailure = { true },
            isConnectionError = { true },
            onOfflineFastFail = { "OFFLINE" }
        ) {
            offlineAttempted = true
            "OK"
        }
        assertFalse(offlineAttempted)
        assertEquals("OFFLINE", offlineRes)
    }

    @Test
    fun stickyPermissionOnboardingFlag_survivesRemoveKeyAndClearAll() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SecureCredentialStore(context)
        store.clearAll()

        store.setPermissionOnboardingCompleted(true)
        store.saveSingleGeminiKey("AIzaSyStickyOnboardingTest99887766", "Connected", true)
        store.clearAll() // Simulates Remove Key

        assertTrue(store.isPermissionOnboardingCompleted())
        assertTrue(store.loadCredentials().isEmpty())
        assertEquals("AIza...7766", DirectGeminiRestClient.maskApiKey("AIzaSyStickyOnboardingTest99887766"))
    }

    @Test
    fun permissionOnboardingScreen_showsOnly4MainPermissionsAndRespectsRemoveAnimations() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        var continued = false
        var fileAcknowledged = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                PermissionOnboardingScreen(
                    fileAccessAcknowledged = false,
                    onAcknowledgeFileAccess = { fileAcknowledged = true },
                    onContinue = { continued = true }
                )
            }
        }

        composeRule.onNodeWithTag("perm_onboarding_card_mic").assertIsDisplayed()
        composeRule.onNodeWithTag("perm_onboarding_card_notifications").assertIsDisplayed()
        composeRule.onNodeWithTag("perm_onboarding_card_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("perm_onboarding_card_media").performScrollTo().assertIsDisplayed()

        // Accessibility & Battery Optimization must NOT appear in initial onboarding
        composeRule.onNodeWithText("Accessibility Helper Service").assertDoesNotExist()
        composeRule.onNodeWithText("Battery Optimization Exemption").assertDoesNotExist()

        composeRule.onNodeWithTag("perm_onboarding_continue_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(continued)
        assertFalse(fileAcknowledged)
    }

    @Test
    fun apiKeyOnboardingScreen_trimsInputAndSupportsRetry() {
        var savedKey = ""
        var retried = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                ApiKeyOnboardingScreen(
                    modelState = ModelManagerUiState(
                        hasKey = true,
                        connectionStatus = KeyConnectionStatus.ERROR,
                        statusMessage = "Invalid API key."
                    ),
                    onSaveGeminiKey = { savedKey = it },
                    onRetryConnection = { retried = true }
                )
            }
        }

        composeRule.onNodeWithTag("api_onboarding_key_input").performScrollTo().performTextReplacement("  AQ.Ab8TrimmedSetupKey7788  ")
        composeRule.onNodeWithTag("api_onboarding_save_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("api_onboarding_retry_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("AQ.Ab8TrimmedSetupKey7788", savedKey)
        assertTrue(retried)
    }

    @Test
    fun chatMicIsIsolatedFromVoiceOrbAndAutoSpeechPhoneticDefaultsFalse() {
        val defaults = JarvisUserPreferences()
        assertFalse(defaults.autoVoiceSpeechEnabled)
        assertFalse(defaults.phoneticBanglaModeEnabled)

        val bangla = PhoneticBanglaTransliterator.transliterateBanglishToBangla("ami bhalo achi jarvis")
        assertTrue(PhoneticBanglaTransliterator.containsBanglaScript(bangla))
        assertTrue(bangla.contains("আমি") && bangla.contains("ভালো"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val chatMic = ChatInputVoiceHelper(context) {}
        chatMic.startListening(
            language = AssistantLanguage.AUTO,
            phoneticBanglaEnabled = true,
            autoVoiceSpeechEnabled = false
        )
        assertFalse(chatMic.state.value.isListening)
        chatMic.release()

        var chatMicTapped = false
        var voiceRouteOpened = false
        var autoSpeechChat: Boolean? = null
        var phoneticChat: Boolean? = null

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                ChatScreen(
                    prefs = defaults,
                    chatState = ChatRuntimeState(),
                    messages = emptyList(),
                    sessions = emptyList(),
                    orbState = AiOrbState.IDLE,
                    audioLevel = 0f,
                    draftText = "",
                    chatMicState = ChatInputMicState(isListening = true, partialTranscript = "hello jarvis"),
                    isKeyRejectedInChat = true,
                    automationRunning = true,
                    needsAccessibilitySetupBanner = true,
                    onDraftChanged = {},
                    onSend = { _, _, _, _ -> },
                    onStopGeneration = {},
                    onRetry = {},
                    onRegenerate = {},
                    onEditAndResend = { _, _ -> },
                    onDeleteMessage = {},
                    onSpeak = {},
                    onShare = {},
                    onToggleChatMic = { chatMicTapped = true },
                    onToggleAutoSpeech = { autoSpeechChat = it },
                    onTogglePhoneticMode = { phoneticChat = it },
                    onStartVoice = { voiceRouteOpened = true },
                    onNewChat = {},
                    onSelectSession = {},
                    onRenameSession = { _, _ -> },
                    onTogglePinSession = {},
                    onDeleteSession = {},
                    onOpenKeySetup = {}
                )
            }
        }

        composeRule.onNodeWithTag("chat_rejected_key_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_accessibility_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_stop_automation_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_mic_listening_bar").assertIsDisplayed()

        composeRule.onNodeWithTag("chat_auto_speech_toggle").performClick()
        composeRule.onNodeWithTag("chat_phonetic_toggle").performClick()
        composeRule.waitForIdle()
        assertEquals(true, autoSpeechChat)
        assertEquals(true, phoneticChat)

        // Note: on Robolectric without RECORD_AUDIO granted, tapping mic requests runtime permission;
        // verify StartVoice was NEVER invoked by anything in composer!
        assertFalse(voiceRouteOpened)
        assertFalse(chatMicTapped)
    }

    @Test
    fun voiceScreen_showsSyncedAutoSpeechAndPhoneticToggles() {
        var autoSpeechVoice: Boolean? = null
        var phoneticVoice: Boolean? = null
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                VoiceAssistantScreen(
                    prefs = JarvisUserPreferences(autoVoiceSpeechEnabled = true, phoneticBanglaModeEnabled = true),
                    orbState = AiOrbState.IDLE,
                    audioLevel = 0f,
                    voiceState = FemaleVoiceUiState(),
                    streamingReply = "",
                    lastReply = "",
                    isAiGenerating = false,
                    networkConnected = true,
                    onStartListening = {},
                    onStopListening = {},
                    onToggleMute = {},
                    onPauseSpeech = {},
                    onResumeSpeech = {},
                    onStopSpeech = {},
                    onReplaySpeech = {},
                    onToggleContinuous = {},
                    onStopGeneration = {},
                    onSendTextCommand = {},
                    onOpenVoiceSettings = {},
                    onInstallTtsData = {},
                    onEndSession = {},
                    onToggleAutoSpeech = { autoSpeechVoice = it },
                    onTogglePhoneticMode = { phoneticVoice = it }
                )
            }
        }
        composeRule.onNodeWithTag("voice_auto_speech_toggle").performClick()
        composeRule.onNodeWithTag("voice_phonetic_toggle").performClick()
        composeRule.waitForIdle()
        assertEquals(false, autoSpeechVoice)
        assertEquals(false, phoneticVoice)
    }

    @Test
    fun protectedScreenGuard_refusesWhenKeyguardLocked() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        shadowOf(km).setKeyguardLocked(true)

        val result = JarvisAccessibilityService.checkProtectedScreen(context)
        assertTrue(result.isProtected)
        assertTrue(result.reason.contains("locked", ignoreCase = true))

        shadowOf(km).setKeyguardLocked(false)
    }

    @Test
    fun historyScreen_showsSessionsWithDateTimeAndRequiresDeleteConfirmation() {
        var deletedId = -1L
        var openedId = -1L
        val sessions = listOf(
            ConversationSessionEntity(id = 10L, title = "Kotlin Bug Fix", modelId = "Gemini 3.8", updatedAt = 1_765_000_000_000L),
            ConversationSessionEntity(id = 11L, title = "Travel Plan", modelId = "Gemini 3.8", updatedAt = 1_765_100_000_000L)
        )

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                HistoryScreen(
                    sessions = sessions,
                    activeSessionId = 11L,
                    onOpenSession = { openedId = it.id },
                    onNewChat = {},
                    onRenameSession = { _, _ -> },
                    onTogglePinSession = {},
                    onDeleteSession = { deletedId = it }
                )
            }
        }

        composeRule.onNodeWithTag("history_session_11").assertIsDisplayed()
        composeRule.onNodeWithTag("history_delete_10").performClick()
        composeRule.waitForIdle()
        // Not deleted until dialog confirms
        assertEquals(-1L, deletedId)
        composeRule.onNodeWithTag("history_delete_confirm_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(10L, deletedId)

        composeRule.onNodeWithTag("history_session_11").performClick()
        composeRule.waitForIdle()
        assertEquals(11L, openedId)
    }

    @Test
    fun permissionsScreen_opensExactSettingsForSpecialAccess() {
        var exactSettingsOpened = ""
        val perms = listOf(
            PermissionStatusItem("record_audio", "Microphone", "Voice input", isGranted = true),
            PermissionStatusItem("accessibility", "Accessibility", "On-screen automation", isGranted = false, isSpecialSystemAccess = true)
        )

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                PermissionsScreen(
                    permissions = perms,
                    onRefresh = {},
                    onOpenExactSettings = { exactSettingsOpened = it },
                    onAcknowledgeFileAccess = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("perm_action_accessibility").performClick()
        composeRule.waitForIdle()
        assertEquals("accessibility", exactSettingsOpened)
    }

    @Test
    fun capabilitiesScreen_opensSetupForMissingApiKey() {
        var capAction = ""
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                CapabilitiesScreen(
                    telemetry = DeviceTelemetry(accessibilityEnabled = false),
                    hasConfiguredApiKey = false,
                    alwaysListenEnabled = false,
                    fileAccessAcknowledged = false,
                    onRefresh = {},
                    onOpenExactSettings = { capAction = it },
                    onOpenPermissions = {},
                    onOpenModelSetup = { capAction = "models" },
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("cap_enable_ai_chat").performClick()
        composeRule.waitForIdle()
        assertEquals("models", capAction)
    }

    @Test
    fun settingsScreen_togglesAlwaysListenConfirmRulesAndNavigatesToPermissionsAndCapabilities() {
        var alwaysListenSet: Boolean? = null
        var permRouteClicked = false
        var capRouteClicked = false
        var msgConfirmSet: Boolean? = null
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                SettingsCenterScreen(
                    prefs = JarvisUserPreferences(),
                    voiceState = FemaleVoiceUiState(),
                    modelState = ModelManagerUiState(),
                    isFloatingActive = false,
                    accessibilityEnabled = false,
                    onSetUserName = {},
                    onSetThemeMode = {},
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
                    onOpenDeviceAssistant = {},
                    onToggleFloatingOrb = {},
                    onSetConfirmActions = {},
                    onSetSaveHistory = {},
                    onSetStrictPrivacy = {},
                    onExportMemory = {},
                    onClearChats = {},
                    onClearActionLogs = {},
                    onResetAll = {},
                    onSetAlwaysListen = { alwaysListenSet = it },
                    onSetActionConfirmationRules = { msgs, _, _, _, _, _ -> msgConfirmSet = msgs },
                    onOpenPermissions = { permRouteClicked = true },
                    onOpenCapabilities = { capRouteClicked = true }
                )
            }
        }
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(5)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_open_permissions_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_open_capabilities_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_always_listen_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_confirm_messages_switch").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(permRouteClicked)
        assertTrue(capRouteClicked)
        assertEquals(true, alwaysListenSet)
        assertEquals(false, msgConfirmSet)
    }

    @Suppress("DEPRECATION")
    @Test
    fun mainActivity_usesAdjustResizeForCleanKeyboardInsets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val component = android.content.ComponentName(context.packageName, "com.example.MainActivity")
        val activityInfo = context.packageManager.getActivityInfo(component, 0)
        val adjustMode = activityInfo.softInputMode and android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
        assertEquals(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
            adjustMode
        )
    }

    @Test
    fun homeScreen_exposesHistoryNavigationButtons() {
        var openedHistoryCount = 0
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                HomeScreen(
                    prefs = JarvisUserPreferences(userName = "Samim"),
                    orbState = AiOrbState.IDLE,
                    audioLevel = 0f,
                    telemetry = DeviceTelemetry(networkConnected = true),
                    modelState = ModelManagerUiState(hasKey = true),
                    recentSessions = emptyList(),
                    recentActions = emptyList(),
                    isFloatingOrbActive = false,
                    onOrbClick = {},
                    onOpenVoice = {},
                    onNewChat = {},
                    onOpenSession = {},
                    onOpenTool = {},
                    onOpenDeviceAssistant = {},
                    onOpenModelManager = {},
                    onToggleFloatingOrb = {},
                    onOpenSearch = {},
                    onOpenSettings = {},
                    onOpenHistory = { openedHistoryCount++ }
                )
            }
        }
        composeRule.onNodeWithTag("home_history_button").performClick()
        composeRule.onNodeWithTag("home_all_history_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(2, openedHistoryCount)
    }

    @Test
    fun floatingOverlayService_handlesMissingPermissionAndStopSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val started = JarvisFloatingOverlayService.startOverlay(context)
        assertFalse(started)
        assertFalse(JarvisFloatingOverlayService.overlayState.value.isRunning)
        assertTrue(JarvisFloatingOverlayService.overlayState.value.lastStatus.contains("Display over other apps"))

        JarvisFloatingOverlayService.stopOverlay(context)
        assertFalse(JarvisFloatingOverlayService.overlayState.value.isRunning)
    }
}
