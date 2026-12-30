package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiErrorCategory
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.ReminderEntity
import com.example.model.AccentPreset
import com.example.model.AiOrbState
import com.example.model.AnimationQuality
import com.example.model.DeviceTelemetry
import com.example.model.ThemeMode
import com.example.security.SecureCredentialStore
import com.example.services.JarvisTaskNotifier
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsCenterScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.JarvisV3Theme
import com.example.viewmodel.ChatRuntimeState
import com.example.viewmodel.KeyConnectionStatus
import com.example.viewmodel.ModelManagerUiState
import com.example.voice.FemaleVoiceUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals("Jarvis 5", appName)
    }

    @Test
    fun secureCredentialStore_encryptsTrimsAndClearsGeminiKeys() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SecureCredentialStore(context)
        store.clearAll()

        val rawAiza = "AIzaSyTestSecretKeyValue1234567890"
        val encrypted = store.encryptString(rawAiza)
        assertFalse(encrypted.contains(rawAiza))
        assertEquals(rawAiza, store.decryptString(encrypted))

        // Trims pasted whitespace and supports AQ. keys
        store.saveSingleGeminiKey("   AQ.Ab8TrimmedSecretKey99887766   ", summary = "Connected", healthy = true)
        assertEquals("AQ.Ab8TrimmedSecretKey99887766", store.getPrimaryGeminiKey())

        // clearAll removes encrypted key completely
        store.clearAll()
        assertNull(store.getPrimaryGeminiKey())
        assertTrue(store.loadCredentials().isEmpty())
    }

    @Test
    fun roomDatabase_persistsRemindersAndSessionDefaults() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val session = ConversationSessionEntity(id = 42L, title = "Reminder Chat")
            assertEquals("Gemini Auto", session.modelId)
            db.conversationDao().upsertSession(session)

            val rid = db.reminderDao().insert(
                ReminderEntity(
                    title = "Take break",
                    message = "Stretch for 2 minutes",
                    triggerAtMs = System.currentTimeMillis() + 300_000L,
                    sessionId = 42L
                )
            )
            val pending = db.reminderDao().getPendingRemindersSnapshot()
            assertEquals(1, pending.size)
            assertEquals(rid, pending.first().id)

            db.reminderDao().markCompleted(rid)
            assertTrue(db.reminderDao().getPendingRemindersSnapshot().isEmpty())
            assertTrue(db.reminderDao().getById(rid)?.isCompleted == true)
        } finally {
            db.close()
        }
    }

    @Test
    fun taskNotifier_createsHighImportanceChannelAndDeepLinkIntent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        JarvisTaskNotifier.ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = nm.getNotificationChannel(JarvisTaskNotifier.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)

        val intent = JarvisTaskNotifier.buildOpenConversationIntent(context, sessionId = 987654L)
        assertEquals(987654L, intent.getLongExtra(JarvisTaskNotifier.EXTRA_SESSION_ID, -1L))
        assertTrue(intent.getBooleanExtra(JarvisTaskNotifier.EXTRA_OPEN_CHAT, false))
    }

    @Test
    fun onboardingScreen_savesTrimmedGeminiKeyAndCompletesFlow() {
        var savedName = ""
        var savedKey = ""
        var completed = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                OnboardingScreen(
                    initialName = "",
                    onSetName = { savedName = it },
                    onPreviewVoice = {},
                    onComplete = { completed = true },
                    onSaveGeminiKey = { savedKey = it }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_name_input").performScrollTo().performTextReplacement("Samim")
        composeRule.onNodeWithTag("onboarding_api_key_input").performScrollTo().performTextReplacement("  AQ.Ab8OnboardingKey12345  ")
        composeRule.onNodeWithTag("onboarding_start_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("Samim", savedName)
        assertEquals("AQ.Ab8OnboardingKey12345", savedKey)
        assertTrue(completed)
    }

    @Test
    fun homeScreen_displaysOrbAndTriggersQuickActions() {
        var openedVoice = false
        var openedChat = false
        var openedKeySetup = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                HomeScreen(
                    prefs = JarvisUserPreferences(userName = "Samim", animationQuality = AnimationQuality.LOW),
                    orbState = AiOrbState.IDLE,
                    audioLevel = 0.1f,
                    telemetry = DeviceTelemetry(batteryPercent = 88, networkConnected = true, networkType = "Wi-Fi"),
                    modelState = ModelManagerUiState(hasKey = false),
                    recentSessions = listOf(ConversationSessionEntity(id = 1L, title = "Kotlin Bug Fix")),
                    recentActions = emptyList(),
                    isFloatingOrbActive = false,
                    onOrbClick = { openedVoice = true },
                    onOpenVoice = { openedVoice = true },
                    onNewChat = { openedChat = true },
                    onOpenSession = {},
                    onOpenTool = {},
                    onOpenDeviceAssistant = {},
                    onOpenModelManager = { openedKeySetup = true },
                    onToggleFloatingOrb = {},
                    onOpenSearch = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithTag("home_ai_orb").assertIsDisplayed()
        composeRule.onNodeWithTag("home_api_key_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_model_pill").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(openedKeySetup)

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
        composeRule.waitForIdle()
        assertTrue(installClicked)

        composeRule.onNodeWithTag("voice_stop_button").performClick()
        composeRule.waitForIdle()
        assertTrue(stopGenClicked)
    }

    @Test
    fun chatScreen_showsTypingIndicatorCancelAndQueueComposer() {
        var latestDraft = ""
        var sentPrompt = ""
        var stopped = false

        composeRule.setContent {
            var draft by remember { mutableStateOf("Check status") }
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                ChatScreen(
                    prefs = JarvisUserPreferences(),
                    chatState = ChatRuntimeState(
                        isConnecting = true,
                        isStreaming = true,
                        streamingText = "",
                        lastError = null
                    ),
                    messages = emptyList(),
                    sessions = emptyList(),
                    orbState = AiOrbState.THINKING,
                    audioLevel = 0.2f,
                    draftText = draft,
                    onDraftChanged = {
                        draft = it
                        latestDraft = it
                    },
                    onSend = { p, _, _, _ -> sentPrompt = p },
                    onStopGeneration = { stopped = true },
                    onRetry = {},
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
                    onOpenKeySetup = {}
                )
            }
        }

        composeRule.onNodeWithTag("chat_typing_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_stop_button").performClick()
        composeRule.waitForIdle()
        assertTrue(stopped)

        composeRule.onNodeWithTag("chat_input_field").performTextReplacement("Check status now")
        composeRule.waitForIdle()
        assertEquals("Check status now", latestDraft)

        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Check status now", sentPrompt)
    }

    @Test
    fun chatScreen_showsErrorBannerAndWorkingRetry() {
        var retried = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                ChatScreen(
                    prefs = JarvisUserPreferences(),
                    chatState = ChatRuntimeState(
                        isStreaming = false,
                        lastError = "Request timed out after 60 seconds.",
                        lastErrorCategory = AiErrorCategory.TIMEOUT,
                        canRetryLastFailed = true
                    ),
                    messages = emptyList(),
                    sessions = emptyList(),
                    orbState = AiOrbState.ERROR,
                    audioLevel = 0f,
                    draftText = "",
                    onDraftChanged = {},
                    onSend = { _, _, _, _ -> },
                    onStopGeneration = {},
                    onRetry = { retried = true },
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
                    onOpenKeySetup = {}
                )
            }
        }

        composeRule.onNodeWithTag("chat_error_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_retry_button").performClick()
        composeRule.waitForIdle()
        assertTrue(retried)
    }

    @Test
    fun modelManagerScreen_savesTrimmedKeyRetriesAndRemovesKey() {
        var quickSavedKey = ""
        var retried = false
        var removed = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                ModelManagerScreen(
                    prefs = JarvisUserPreferences(),
                    modelState = ModelManagerUiState(
                        hasKey = true,
                        maskedKey = "AIzaSy...9876",
                        connectionStatus = KeyConnectionStatus.CONNECTED,
                        activeModelDisplayName = "Gemini Auto"
                    ),
                    onQuickSaveGeminiKey = { quickSavedKey = it },
                    onRetryConnection = { retried = true },
                    onRemoveKeyAndClearAll = { removed = true },
                    onSetSpeedMode = {},
                    onSetTemperatureAndTokens = { _, _ -> },
                    onSetMasterPrompt = {},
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
        composeRule.onNodeWithTag("retry_connection_btn")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("remove_gemini_key_btn")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("AIzaSyQuickOneTapKey98765", quickSavedKey)
        assertTrue(retried)
        assertTrue(removed)
    }

    @Test
    fun settingsScreen_savesKeySchedulesReminderTogglesThemeLiteModeAndVoice() {
        var savedKey = ""
        var reminderTitle = ""
        var chosenMode: ThemeMode? = null
        var toggledLiteMode: Boolean? = null
        var personaResult = ""

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                SettingsCenterScreen(
                    prefs = JarvisUserPreferences(
                        liteModeEnabled = true,
                        aiNaturalVoiceEnabled = true,
                        geminiVoicePersona = "Aoede"
                    ),
                    voiceState = FemaleVoiceUiState(),
                    modelState = ModelManagerUiState(hasKey = false),
                    isFloatingActive = false,
                    accessibilityEnabled = false,
                    onSaveGeminiKey = { savedKey = it },
                    onScheduleReminder = { title, _, _ -> reminderTitle = title },
                    onSetUserName = {},
                    onSetThemeMode = { chosenMode = it },
                    onSetAccentPreset = {},
                    onSetAnimationQuality = {},
                    onSetCompactChat = {},
                    onSetLiteMode = { toggledLiteMode = it },
                    onSetPersonality = {},
                    onSetVoiceResponses = {},
                    onSetAiNaturalVoice = { _, persona -> personaResult = persona },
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
                    onResetAll = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_gemini_key_input").performScrollTo().performTextReplacement("  AQ.Ab8SettingsKey99911  ")
        composeRule.onNodeWithTag("settings_gemini_key_save_btn").performScrollTo().performClick()

        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_reminder_title_input").performScrollTo().performTextReplacement("Call Mom")
        composeRule.onNodeWithTag("settings_set_reminder_btn").performScrollTo().performClick()

        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_mode_light").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_lite_mode_switch").performScrollTo().performClick()

        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(4)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_persona_Kore").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("AQ.Ab8SettingsKey99911", savedKey)
        assertEquals("Call Mom", reminderTitle)
        assertEquals(ThemeMode.LIGHT, chosenMode)
        assertEquals(false, toggledLiteMode)
        assertEquals("Kore", personaResult)
    }
}
