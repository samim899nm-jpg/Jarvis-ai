package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows
import com.example.ai.AndroidConnectivityProbe
import com.example.ai.RealWebSearchClient
import com.example.ai.SampleAiCommandInterpreter
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.NoteEntity
import com.example.model.AccentPreset
import com.example.model.AiOrbState
import com.example.model.AllowlistedActionId
import com.example.model.AnimationQuality
import com.example.model.AssistantLanguage
import com.example.model.CallState
import com.example.model.CapturedNotification
import com.example.model.ContactItem
import com.example.model.InstalledAppInfo
import com.example.model.ThemeMode
import com.example.model.VoiceGenderProfile
import com.example.model.WebSearchResult
import com.example.services.FloatingOverlayState
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AiCallingScreen
import com.example.ui.screens.AiOrbScreen
import com.example.ui.screens.ContactsCallingScreen
import com.example.ui.screens.FilesDocumentsScreen
import com.example.ui.screens.FloatingAssistantScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.screens.WebWorkspaceScreen
import com.example.ui.theme.JarvisV3Theme
import com.example.viewmodel.KeyConnectionStatus
import com.example.viewmodel.ModelManagerUiState
import com.example.viewmodel.WebSearchUiState
import com.example.voice.ActiveMicOwner
import com.example.voice.AiCallController
import com.example.voice.AiCallUiState
import com.example.voice.AudioSessionController
import com.example.voice.CallTranscriptTurn
import com.example.voice.FemaleVoiceManager
import com.example.voice.FemaleVoiceUiState
import com.example.voice.VoiceCatalogAdvisor
import com.example.voice.VoiceOptionItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class JarvisV5FullVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun commandInterpreter_parsesNaturalEnglishAndBengaliAppCommands() = runTest {
        val interpreter = SampleAiCommandInterpreter()

        val chrome = interpreter.interpretCommand("Can you open Chrome?")
        assertEquals(AllowlistedActionId.OPEN_APP, chrome.action?.actionId)
        assertEquals("chrome", chrome.action?.parameters?.get("appName")?.lowercase())

        val bnWhatsapp = interpreter.interpretCommand("WhatsApp খুলে দেবে?")
        assertTrue(
            bnWhatsapp.action?.actionId == AllowlistedActionId.OPEN_APP ||
                bnWhatsapp.action?.actionId == AllowlistedActionId.OPEN_WHATSAPP
        )

        val otherBrowser = interpreter.interpretCommand("Open another browser")
        assertEquals(AllowlistedActionId.OPEN_ANOTHER_BROWSER, otherBrowser.action?.actionId)

        val previousApp = interpreter.interpretCommand("Open the application I used earlier")
        assertEquals(AllowlistedActionId.OPEN_LAST_APP, previousApp.action?.actionId)

        val browserSearch = interpreter.interpretCommand("Search Kotlin Coroutines in Chrome")
        assertEquals(AllowlistedActionId.SEARCH_IN_BROWSER, browserSearch.action?.actionId)
        assertEquals("Kotlin Coroutines", browserSearch.action?.parameters?.get("query"))

        val takeNote = interpreter.interpretCommand("Take a note buy coffee beans")
        assertEquals(AllowlistedActionId.CREATE_NOTE, takeNote.action?.actionId)
    }

    @Test
    fun webSearchParsers_parseDuckDuckGoHtmlAndWikipediaOpenSearch() {
        val ddgHtml = """
            <div class="result">
              <a class="result__a" href="https://duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2Fdocs%2Fhome.html">Kotlin Docs</a>
              <a class="result__snippet">Official <b>Kotlin</b> documentation and guides.</a>
            </div>
        """.trimIndent()
        val ddgResults = RealWebSearchClient.parseDuckDuckGoHtml(ddgHtml, maxResults = 5)
        assertEquals(1, ddgResults.size)
        assertEquals("Kotlin Docs", ddgResults[0].title)
        assertEquals("https://kotlinlang.org/docs/home.html", ddgResults[0].url)
        assertEquals("Official Kotlin documentation and guides.", ddgResults[0].snippet)

        val wikiJson = """
            ["Android",["Android (operating system)","Android Studio"],["Mobile OS by Google","Official IDE"],["https://en.wikipedia.org/wiki/Android_(operating_system)","https://en.wikipedia.org/wiki/Android_Studio"]]
        """.trimIndent()
        val wikiResults = RealWebSearchClient.parseWikipediaOpenSearch(wikiJson)
        assertEquals(2, wikiResults.size)
        assertEquals("Android Studio", wikiResults[1].title)
        assertEquals("https://en.wikipedia.org/wiki/Android_Studio", wikiResults[1].url)
    }

    @Test
    fun voiceCatalogAdvisor_enforcesStrictMaleAndFemaleSelectionWithoutSilentFlip() {
        val onlyMaleEnglish = listOf(
            VoiceOptionItem(
                name = "en-us-x-iom-local",
                displayLabel = "English Male",
                localeTag = "en-US",
                isFemaleHeuristic = false,
                isMaleHeuristic = true,
                requiresNetwork = false,
                qualityScore = 400
            )
        )
        val femaleAdvice = VoiceCatalogAdvisor.resolveVoiceForProfile(
            voices = onlyMaleEnglish,
            language = AssistantLanguage.ENGLISH,
            gender = VoiceGenderProfile.FEMALE,
            requestedVoiceName = ""
        )
        assertTrue(femaleAdvice.missingFemaleForLanguage)
        assertTrue(femaleAdvice.selectedVoiceName.isBlank())
        assertTrue(femaleAdvice.warningMessage?.contains("male", ignoreCase = true) == true)

        val maleAdvice = VoiceCatalogAdvisor.resolveVoiceForProfile(
            voices = onlyMaleEnglish,
            language = AssistantLanguage.ENGLISH,
            gender = VoiceGenderProfile.MALE,
            requestedVoiceName = ""
        )
        assertFalse(maleAdvice.missingPreferredGenderForLanguage)
        assertEquals("en-us-x-iom-local", maleAdvice.selectedVoiceName)
    }

    @Test
    fun aiCallController_enforcesSingleGreetingMuteAndCleanEnd() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val voice = FemaleVoiceManager(context) {}
        val callController = AiCallController(context, scope, voice) { text, _ ->
            "Answered: $text"
        }

        callController.startCall("Samim", VoiceGenderProfile.FEMALE)
        val startedState = callController.state.value
        assertTrue(startedState.callState == CallState.SPEAKING || startedState.callState == CallState.LISTENING)
        assertTrue(startedState.hasGreetedInSession)
        assertEquals(1, startedState.transcriptTurns.size)

        // Rapid duplicate startCall within debounce window must not add a second greeting
        callController.startCall("Samim", VoiceGenderProfile.FEMALE)
        assertEquals(1, callController.state.value.transcriptTurns.size)

        callController.toggleMute()
        assertTrue(callController.state.value.isMuted)

        callController.endCall()
        assertEquals(CallState.IDLE, callController.state.value.callState)

        callController.release()
        voice.release()
    }

    @Test
    fun connectivityProbeAndAudioSessionController_classifyErrorsAndSingleOwner() {
        val dnsMsg = AndroidConnectivityProbe.classifyNetworkError(UnknownHostException("bad"), "api.example.com")
        val tlsMsg = AndroidConnectivityProbe.classifyNetworkError(SSLHandshakeException("cert"))
        val timeoutMsg = AndroidConnectivityProbe.classifyNetworkError(SocketTimeoutException("read"))

        assertTrue(dnsMsg.contains("DNS", ignoreCase = true))
        assertTrue(tlsMsg.contains("TLS", ignoreCase = true))
        assertTrue(timeoutMsg.contains("timed out", ignoreCase = true))

        val context = ApplicationProvider.getApplicationContext<Context>()
        var voiceStoppedCount = 0
        AudioSessionController.registerStopHandler(ActiveMicOwner.VOICE_ASSISTANT) { voiceStoppedCount++ }
        AudioSessionController.claimMicSession(context, ActiveMicOwner.VOICE_ASSISTANT)
        assertEquals(ActiveMicOwner.VOICE_ASSISTANT, AudioSessionController.activeOwner.value)

        AudioSessionController.claimMicSession(context, ActiveMicOwner.AI_CALL)
        assertEquals(1, voiceStoppedCount)
        assertEquals(ActiveMicOwner.AI_CALL, AudioSessionController.activeOwner.value)
        AudioSessionController.releaseMicSession(context, ActiveMicOwner.AI_CALL)
        assertEquals(ActiveMicOwner.NONE, AudioSessionController.activeOwner.value)
    }

    @Test
    fun splashScreen_completesAnimationCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        var splashDone = false

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                SplashScreen(quality = AnimationQuality.LOW) {
                    splashDone = true
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue(splashDone)
    }

    @Test
    fun aiCallingScreen_rendersTimerAndEndsCallCleanly() {
        var startCallCount = 0
        var endCallCount = 0

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                AiCallingScreen(
                    prefs = JarvisUserPreferences(userName = "Samim"),
                    callState = AiCallUiState(
                        callState = CallState.SPEAKING,
                        elapsedSeconds = 65L,
                        transcriptTurns = listOf(
                            CallTranscriptTurn(id = 1L, speaker = "assistant", text = "Hello Samim, I am listening.")
                        )
                    ),
                    orbState = AiOrbState.CALLING,
                    audioLevel = 0.5f,
                    speakerphoneOn = true,
                    onStartCall = { startCallCount++ },
                    onEndCall = { endCallCount++ },
                    onToggleMute = {},
                    onToggleSpeakerphone = {},
                    onTriggerListen = {},
                    onSubmitManualTurn = {},
                    onOpenVoiceStudio = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("01:05").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_call_end_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, endCallCount)
        assertEquals(0, startCallCount)
    }

    @Test
    fun voiceStudioScreen_switchesMaleFemaleVoiceProfile() {
        var selectedGender: VoiceGenderProfile? = null

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.CYAN) {
                VoiceStudioScreen(
                    prefs = JarvisUserPreferences(voiceGender = VoiceGenderProfile.FEMALE),
                    voiceState = FemaleVoiceUiState(),
                    onSetVoiceGender = { selectedGender = it },
                    onSetAiNaturalVoice = { _, _ -> },
                    onUpdateVoice = { _, _, _, _, _, _ -> },
                    onPreviewVoice = {},
                    onStopSpeech = {},
                    onRefreshVoices = {},
                    onInstallVoiceData = {},
                    onOpenTtsSettings = {},
                    onOpenAiCall = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("voice_gender_male").performClick()
        composeRule.waitForIdle()
        assertEquals(VoiceGenderProfile.MALE, selectedGender)
    }

    @Test
    fun webWorkspaceScreen_rendersSearchResultsAndModeTabs() {
        var webQueryRan = ""

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                WebWorkspaceScreen(
                    browserSummary = "",
                    isAnalyzing = false,
                    onSummarizePage = { _, _, _ -> },
                    onBack = {},
                    webSearchState = WebSearchUiState(
                        query = "Jetpack Compose",
                        results = listOf(
                            WebSearchResult(
                                title = "Jetpack Compose Overview",
                                url = "https://developer.android.com/compose",
                                snippet = "Modern UI toolkit",
                                source = "DuckDuckGo"
                            )
                        ),
                        engineUsed = "DuckDuckGo Web"
                    ),
                    availableBrowsers = listOf(
                        InstalledAppInfo("Chrome", "com.android.chrome", "1.0", 1L, 35, true, null, isBrowser = true)
                    ),
                    onRunWebSearch = { webQueryRan = it }
                )
            }
        }
        composeRule.onNodeWithText("Jetpack Compose Overview").assertIsDisplayed()
        composeRule.onNodeWithTag("web_mode_search").performClick()
        composeRule.waitForIdle()
        assertEquals("", webQueryRan)
    }

    @Test
    fun aiOrbScreen_rendersHolographicShowcaseOrb() {
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                AiOrbScreen(
                    prefs = JarvisUserPreferences(),
                    liveOrbState = AiOrbState.IDLE,
                    liveAudioLevel = 0.2f,
                    onSetQuality = {},
                    onOpenVoice = {},
                    onOpenAiCall = {},
                    onOpenFloatingAssistant = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("orb_showcase_orb").assertIsDisplayed()
    }

    @Test
    fun floatingAssistantScreen_rendersWithoutErrors() {
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                FloatingAssistantScreen(
                    prefs = JarvisUserPreferences(),
                    overlayState = FloatingOverlayState(),
                    hasOverlayPermission = false,
                    accessibilityEnabled = false,
                    onToggleOverlay = {},
                    onOpenOverlayPermission = {},
                    onOpenAccessibilitySettings = {},
                    onOpenAppInfoRestricted = {},
                    onOpenAiCall = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("Floating Assistant").assertIsDisplayed()
    }

    @Test
    fun contactsCallingScreen_rendersWithoutErrors() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)

        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                ContactsCallingScreen(
                    contacts = listOf(ContactItem("1", "Mom", "+8801700000000")),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    onRefreshContacts = {},
                    onCallTarget = {},
                    onPrepareSms = { _, _ -> },
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("Mom").assertIsDisplayed()
    }

    @Test
    fun filesDocumentsScreen_rendersWithoutErrors() {
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                FilesDocumentsScreen(
                    onAnalyzeInChat = { _, _, _, _ -> },
                    onShareText = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("Files & Documents").assertIsDisplayed()
    }

    @Test
    fun notificationsScreen_rendersWithoutErrors() {
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                NotificationsScreen(
                    notifications = listOf(
                        CapturedNotification("k1", "com.whatsapp", "WhatsApp", "Samim", "Hey!", System.currentTimeMillis())
                    ),
                    listenerEnabled = true,
                    onOpenListenerSettings = {},
                    onRefresh = {},
                    onReadAloud = {},
                    onAskAi = {},
                    onDismissOne = {},
                    onClearAll = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("WhatsApp").assertIsDisplayed()
    }

    @Test
    fun notesScreen_rendersWithoutErrors() {
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                NotesScreen(
                    notes = listOf(NoteEntity(id = 1L, title = "Shopping List", content = "Coffee, Milk")),
                    onSaveNote = { _, _, _, _ -> },
                    onTogglePin = { _, _ -> },
                    onToggleDone = { _, _ -> },
                    onDeleteNote = {},
                    onShareNote = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("Shopping List").assertIsDisplayed()
    }

    @Test
    fun aboutScreen_rendersWithoutErrors() {
        composeRule.setContent {
            JarvisV3Theme(ThemeMode.DARK, AccentPreset.EMERALD) {
                AboutScreen(
                    modelState = ModelManagerUiState(
                        hasKey = true,
                        connectionStatus = KeyConnectionStatus.CONNECTED,
                        activeModelDisplayName = "Gemini 3 Flash"
                    ),
                    installedAppsCount = 42,
                    onOpenPermissions = {},
                    onOpenModelManager = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("About JARVIS 5.0").assertIsDisplayed()
    }
}
