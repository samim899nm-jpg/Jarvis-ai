package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AlwaysOnlineProbe
import com.example.ai.DirectGeminiRestClient
import com.example.ai.GeminiAiRepository
import com.example.ai.GeminiModelCacheStore
import com.example.ai.GeminiModelCatalogEngine
import com.example.ai.GeminiStreamExecutor
import com.example.ai.GeminiUnaryExecutor
import com.example.ai.InMemoryModelCacheBackend
import com.example.ai.ModelsEndpointFetcher
import com.example.ai.RawModelListFetchResult
import com.example.ai.SingleModelCallResult
import com.example.coding.CodingStudioController
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.viewmodel.ChatSessionController
import com.example.viewmodel.ModelManagerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatPersistenceRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: JarvisDatabase
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var scope: CoroutineScope

    private val catalogJson = """
        {
          "models": [
            {
              "name": "models/gemini-3.8-flash",
              "displayName": "Gemini 3.8 Flash",
              "supportedGenerationMethods": ["generateContent"]
            }
          ]
        }
    """.trimIndent()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = UserPreferencesRepository(context)
        prefsRepo.clearEncryptedCredentials()
        prefsRepo.saveSingleGeminiKey("AIzaSyPersistenceTestKey123456789", "Connected", true)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @After
    fun teardown() {
        prefsRepo.clearEncryptedCredentials()
        scope.cancel()
        db.close()
    }

    private fun buildFakeAiRepo(replyText: String = "Kotlin is a concise, safe language for Android."): GeminiAiRepository {
        val cache = InMemoryModelCacheBackend()
        val fetcher = ModelsEndpointFetcher { _, _ -> RawModelListFetchResult.Success(catalogJson) }
        val streamExec = GeminiStreamExecutor { _, _, _, _, onDelta ->
            onDelta(replyText.take(16))
            delay(20)
            onDelta(replyText.drop(16))
            SingleModelCallResult.Ok(replyText)
        }
        val unaryExec = GeminiUnaryExecutor { _, _, _, _ ->
            SingleModelCallResult.Ok("OK")
        }
        return GeminiAiRepository(
            context = null,
            cacheBackend = cache,
            connectivityProbe = AlwaysOnlineProbe,
            directClient = DirectGeminiRestClient(
                streamExecutor = streamExec,
                unaryExecutor = unaryExec,
                connectivityProbe = AlwaysOnlineProbe,
                delayFn = {}
            ),
            modelsFetcher = fetcher,
            discoveryEngine = GeminiModelCatalogEngine(
                cacheStore = GeminiModelCacheStore(cache),
                fetcher = fetcher,
                connectivityProbe = AlwaysOnlineProbe
            )
        )
    }

    private suspend fun waitUntil(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        val start = System.currentTimeMillis()
        while (!predicate() && System.currentTimeMillis() - start < timeoutMs) {
            delay(25)
        }
        assertTrue("Condition did not become true within ${timeoutMs}ms", predicate())
    }

    @Test
    fun sendMessage_keepsUserPromptAndAiReplyVisibleAndPersistedAfterStreamingEnds() = runBlocking {
        var prefs = JarvisUserPreferences(saveChatHistory = true, privacyStrictMode = false)
        val aiRepo = buildFakeAiRepo("Kotlin is a concise, safe language for Android.")
        val modelManager = ModelManagerController(prefsRepo, aiRepo, scope) { prefs }
        val codingController = CodingStudioController(db.codingProjectDao(), scope)
        val dao = db.conversationDao()

        val controller = ChatSessionController(
            dao = dao,
            aiRepo = aiRepo,
            prefsRepo = prefsRepo,
            modelManager = modelManager,
            codingController = codingController,
            scope = scope,
            currentPrefs = { prefs },
            isAppInForeground = { true },
            onActiveSessionChanged = {},
            onSpeakReply = {},
            onBackgroundReply = { _, _, _, _ -> }
        )

        waitUntil { modelManager.state.value.hasKey }
        controller.sendMessage("What is Kotlin?")

        // Immediately after send, user prompt must already be visible and request state active
        waitUntil { controller.activeMessages.value.any { it.role == "user" && it.content == "What is Kotlin?" } }

        // Wait until both assistant reply is committed and streaming + DB write completes
        waitUntil { controller.activeMessages.value.size == 2 }
        waitUntil { !controller.state.value.isStreaming && !controller.state.value.isConnecting }

        val msgs = controller.activeMessages.value
        assertEquals(2, msgs.size)
        assertEquals("user", msgs[0].role)
        assertEquals("What is Kotlin?", msgs[0].content)
        assertEquals("assistant", msgs[1].role)
        assertEquals("Kotlin is a concise, safe language for Android.", msgs[1].content)

        // Verify Room DB persisted both messages and session ID
        val sid = controller.state.value.activeSessionId
        waitUntil { dao.getMessagesSnapshot(sid).size == 2 }
        val dbMsgs = dao.getMessagesSnapshot(sid)
        assertEquals(2, dbMsgs.size)
        assertEquals(sid, prefsRepo.getLastActiveSessionId())
    }

    @Test
    fun rapidQueuedSend_preservesAllUserPromptsAndAiRepliesInOrder() = runBlocking {
        val prefs = JarvisUserPreferences(saveChatHistory = true, privacyStrictMode = false)
        val aiRepo = buildFakeAiRepo("Reply processed cleanly.")
        val modelManager = ModelManagerController(prefsRepo, aiRepo, scope) { prefs }
        val codingController = CodingStudioController(db.codingProjectDao(), scope)
        val dao = db.conversationDao()

        val controller = ChatSessionController(
            dao = dao,
            aiRepo = aiRepo,
            prefsRepo = prefsRepo,
            modelManager = modelManager,
            codingController = codingController,
            scope = scope,
            currentPrefs = { prefs },
            isAppInForeground = { true },
            onActiveSessionChanged = {},
            onSpeakReply = {},
            onBackgroundReply = { _, _, _, _ -> }
        )

        waitUntil { modelManager.state.value.hasKey }
        controller.sendMessage("First question")
        controller.sendMessage("Second question")

        waitUntil {
            controller.activeMessages.value.size == 4 &&
                !controller.state.value.isStreaming &&
                !controller.state.value.isConnecting &&
                controller.state.value.queuedMessagesCount == 0
        }

        val msgs = controller.activeMessages.value
        assertEquals(listOf("user", "assistant", "user", "assistant"), msgs.map { it.role })
        assertEquals("First question", msgs[0].content)
        assertEquals("Second question", msgs[2].content)

        val sid = controller.state.value.activeSessionId
        waitUntil { dao.getMessagesSnapshot(sid).size == 4 }
        assertEquals(4, dao.getMessagesSnapshot(sid).size)
    }

    @Test
    fun coldStart_restoresPreviousSessionAndMessagesAutomatically() = runBlocking {
        val prefs = JarvisUserPreferences(saveChatHistory = true, privacyStrictMode = false)
        val aiRepo = buildFakeAiRepo()
        val modelManager = ModelManagerController(prefsRepo, aiRepo, scope) { prefs }
        val codingController = CodingStudioController(db.codingProjectDao(), scope)
        val dao = db.conversationDao()

        val savedSessionId = 888_123L
        dao.upsertSession(
            ConversationSessionEntity(
                id = savedSessionId,
                title = "Saved Conversation",
                modelId = "Gemini 3.8 Flash",
                updatedAt = 900_000L
            )
        )
        dao.insert(
            ConversationMessageEntity(
                sessionId = savedSessionId,
                timestamp = 1000L,
                role = "user",
                content = "Remember my architecture notes"
            )
        )
        dao.insert(
            ConversationMessageEntity(
                sessionId = savedSessionId,
                timestamp = 1001L,
                role = "assistant",
                content = "Saved and ready whenever you reopen Jarvis."
            )
        )
        prefsRepo.setLastActiveSessionId(savedSessionId)

        // Simulate cold restart (initialSessionId = null)
        val restoredController = ChatSessionController(
            dao = dao,
            aiRepo = aiRepo,
            prefsRepo = prefsRepo,
            modelManager = modelManager,
            codingController = codingController,
            scope = scope,
            currentPrefs = { prefs },
            isAppInForeground = { true },
            onActiveSessionChanged = {},
            onSpeakReply = {},
            onBackgroundReply = { _, _, _, _ -> },
            initialSessionId = null
        )

        waitUntil { restoredController.state.value.activeSessionId == savedSessionId }
        waitUntil { restoredController.activeMessages.value.size == 2 }

        assertEquals("Remember my architecture notes", restoredController.activeMessages.value[0].content)
        assertEquals("Saved and ready whenever you reopen Jarvis.", restoredController.activeMessages.value[1].content)
    }

    @Test
    fun ephemeralPrivacyMode_keepsUserPromptAndAiReplyVisibleInActiveSessionWithoutWritingToRoom() = runBlocking {
        val prefs = JarvisUserPreferences(saveChatHistory = false, privacyStrictMode = true)
        val aiRepo = buildFakeAiRepo("Ephemeral reply remains visible on screen.")
        val modelManager = ModelManagerController(prefsRepo, aiRepo, scope) { prefs }
        val codingController = CodingStudioController(db.codingProjectDao(), scope)
        val dao = db.conversationDao()

        val controller = ChatSessionController(
            dao = dao,
            aiRepo = aiRepo,
            prefsRepo = prefsRepo,
            modelManager = modelManager,
            codingController = codingController,
            scope = scope,
            currentPrefs = { prefs },
            isAppInForeground = { true },
            onActiveSessionChanged = {},
            onSpeakReply = {},
            onBackgroundReply = { _, _, _, _ -> }
        )

        waitUntil { modelManager.state.value.hasKey }
        controller.sendMessage("Private prompt here")
        waitUntil { !controller.state.value.isStreaming && !controller.state.value.isConnecting }
        waitUntil { controller.activeMessages.value.size == 2 }

        val msgs = controller.activeMessages.value
        assertEquals("Private prompt here", msgs[0].content)
        assertEquals("Ephemeral reply remains visible on screen.", msgs[1].content)
        // Nothing persisted on disk in ephemeral privacy mode
        assertTrue(dao.getMessagesSnapshot(controller.state.value.activeSessionId).isEmpty())
    }

    @Test
    fun appendActionAndExternalTurns_preserveExistingTitleAndPinState() = runBlocking {
        val prefs = JarvisUserPreferences(saveChatHistory = true, privacyStrictMode = false)
        val aiRepo = buildFakeAiRepo()
        val modelManager = ModelManagerController(prefsRepo, aiRepo, scope) { prefs }
        val codingController = CodingStudioController(db.codingProjectDao(), scope)
        val dao = db.conversationDao()

        val pinnedId = 777_444L
        dao.upsertSession(
            ConversationSessionEntity(
                id = pinnedId,
                title = "Pinned Workspace",
                isPinned = true,
                modelId = "Gemini 3.8 Flash"
            )
        )

        val controller = ChatSessionController(
            dao = dao,
            aiRepo = aiRepo,
            prefsRepo = prefsRepo,
            modelManager = modelManager,
            codingController = codingController,
            scope = scope,
            currentPrefs = { prefs },
            isAppInForeground = { true },
            onActiveSessionChanged = {},
            onSpeakReply = {},
            onBackgroundReply = { _, _, _, _ -> },
            initialSessionId = pinnedId
        )

        controller.appendActionHistoryMessage("Opened Settings", "Settings launched.")
        controller.recordExternalUserTurn("Open browser and search Kotlin")
        controller.recordExternalAssistantTurn(pinnedId, "Open browser and search Kotlin", "Opened browser search.")

        waitUntil { dao.getMessagesSnapshot(pinnedId).size == 3 }
        val sessionAfter = dao.getSessionById(pinnedId)!!
        assertEquals("Pinned Workspace", sessionAfter.title)
        assertTrue(sessionAfter.isPinned)
    }
}
