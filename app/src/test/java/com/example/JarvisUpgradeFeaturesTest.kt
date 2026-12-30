package com.example

import com.example.ai.AiProviderType
import com.example.ai.DirectGeminiRestClient
import com.example.ai.DirectRestAttempt
import com.example.ai.DiscoveredGeminiModel
import com.example.ai.GeminiStreamExecutor
import com.example.ai.MemoryAndGreetingEngine
import com.example.ai.MultiProviderAiClient
import com.example.ai.SingleModelCallResult
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisMemoryEntity
import com.example.model.AssistantLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class JarvisUpgradeFeaturesTest {

    @Test
    fun multiProvider_autoDetectsKeysAndHasOfficialPortalLinks() {
        assertEquals(AiProviderType.GEMINI_DIRECT, AiProviderType.detectFromApiKey("AIzaSyFakeKeyValue1234567890"))
        assertEquals(AiProviderType.GEMINI_DIRECT, AiProviderType.detectFromApiKey("AQ.Ab8FakeGeminiKey1234567890"))
        assertEquals(AiProviderType.GROQ, AiProviderType.detectFromApiKey("gsk_fakeGroqKeyValue1234567890"))
        assertEquals(AiProviderType.OPENROUTER, AiProviderType.detectFromApiKey("sk-or-v1-fakeOpenRouterKey123456"))
        assertEquals(AiProviderType.ANTHROPIC, AiProviderType.detectFromApiKey("sk-ant-api03-fakeClaudeKey12345"))
        assertEquals(AiProviderType.OPENAI, AiProviderType.detectFromApiKey("sk-proj-fakeOpenAiKey1234567890"))
        assertEquals(AiProviderType.XAI, AiProviderType.detectFromApiKey("xai-fakeGrokKeyValue1234567890"))
        assertEquals(AiProviderType.CEREBRAS, AiProviderType.detectFromApiKey("csk-fakeCerebrasKeyValue123456"))
        assertEquals(AiProviderType.PERPLEXITY, AiProviderType.detectFromApiKey("pplx-fakePerplexityKey123456"))
        assertEquals(AiProviderType.HUGGINGFACE, AiProviderType.detectFromApiKey("hf_fakeHuggingFaceToken123456"))

        assertTrue(AiProviderType.entries.size >= 12)
        AiProviderType.entries.forEach { provider ->
            assertTrue(
                "Missing valid https portal URL for ${provider.id}",
                provider.apiKeyPortalUrl.startsWith("https://")
            )
        }
    }

    @Test
    fun slowThinkingWatchdog_switchesFromStalledModelToFastModel() = runTest {
        val models = listOf(
            DiscoveredGeminiModel("slow-thinker-a", "Slow Thinker A", 3, 1, 0),
            DiscoveredGeminiModel("fast-responder-b", "Fast Responder B", 3, 1, 0)
        )
        val calledSlugs = mutableListOf<String>()
        val client = DirectGeminiRestClient(
            streamExecutor = GeminiStreamExecutor { _, slug, _, _, onDelta ->
                calledSlugs.add(slug)
                if (slug == "slow-thinker-a") {
                    delay(10_000L) // simulates hanging / excessive thinking
                    SingleModelCallResult.Ok("too late")
                } else {
                    onDelta("Quick answer!")
                    SingleModelCallResult.Ok("Quick answer!")
                }
            },
            delayFn = {},
            firstTokenTimeoutMs = 150L
        )

        val result = client.streamWithModelFallback(
            apiKey = "AIzaSyTestKey1234567890123456",
            models = models,
            systemInstruction = "Be fast",
            history = emptyList(),
            userPrompt = "Hi",
            timeoutMs = 5_000,
            onDelta = {}
        )

        assertTrue(result is DirectRestAttempt.Success)
        val ok = result as DirectRestAttempt.Success
        assertEquals("fast-responder-b", ok.modelUsed)
        assertEquals("Quick answer!", ok.fullText)
        assertEquals("slow-thinker-a", calledSlugs.first())
        assertTrue(calledSlugs.contains("fast-responder-b"))
    }

    @Test
    fun multiProviderRanking_prioritizesFastChatModelsOverReasoners() {
        val raw = listOf(
            DiscoveredGeminiModel("deepseek-r1-reasoner", "DeepSeek R1", 1, 0, 0),
            DiscoveredGeminiModel("o3-thinking", "O3 Thinking", 1, 0, 0),
            DiscoveredGeminiModel("llama-3.3-70b-versatile-fast", "Llama 3.3 Fast", 1, 0, 0),
            DiscoveredGeminiModel("gpt-4o-mini", "GPT-4o Mini", 1, 0, 0),
            DiscoveredGeminiModel("claude-3-haiku", "Claude Haiku", 1, 0, 0)
        )
        val top = MultiProviderAiClient.rankAndTrimTopModels(AiProviderType.OPENROUTER, raw, limit = 3)
        assertEquals(3, top.size)
        assertFalse(top.any { it.slug == "deepseek-r1-reasoner" || it.slug == "o3-thinking" })
    }

    @Test
    fun memoryEngine_extractsFactsAndBuildsCrossSessionRecall() {
        val extractedEn = MemoryAndGreetingEngine.extractMemoriesFromUserMessage("My name is Samim and I am building a Jarvis Android app")
        assertTrue(extractedEn.any { it.category == "profile" && it.content.contains("Samim") })

        val extractedBn = MemoryAndGreetingEngine.extractMemoriesFromUserMessage("Mone rakho je ami Kotlin shikhchi")
        assertTrue(extractedBn.isNotEmpty())

        val memories = listOf(
            JarvisMemoryEntity(id = 1L, category = "profile", content = "User's name is Samim"),
            JarvisMemoryEntity(id = 2L, category = "project", content = "Building Jarvis Android assistant")
        )
        val pastMessages = listOf(
            ConversationMessageEntity(
                id = 10L,
                sessionId = 100L,
                role = "user",
                content = "How do I optimize Jetpack Compose Canvas for my Jarvis orb?",
                timestamp = 1000L
            )
        )
        val context = MemoryAndGreetingEngine.buildMemoryContext(
            memories = memories,
            currentSessionId = 200L,
            recentAllMessages = pastMessages,
            currentPrompt = "Tell me more about my Jarvis orb canvas"
        )
        assertTrue(context.contains("Samim"))
        assertTrue(context.contains("Jetpack Compose Canvas"))
    }

    @Test
    fun greetingAndSmartTitle_generatesContextualHumanPromptAndCleanTitle() {
        val title = MemoryAndGreetingEngine.generateSmartSessionTitle("Hey Jarvis please explain Kotlin coroutines and flows clearly")
        assertTrue(title.contains("Kotlin coroutines", ignoreCase = true))
        assertFalse(title.startsWith("Hey Jarvis", ignoreCase = true))

        val greeting = MemoryAndGreetingEngine.generateProactiveGreeting(
            userName = "Samim",
            language = AssistantLanguage.ENGLISH,
            recentSessions = listOf(
                ConversationSessionEntity(id = 1L, title = "Kotlin Coroutines Guide")
            ),
            memories = listOf(
                JarvisMemoryEntity(id = 1L, category = "project", content = "Jarvis AI app")
            ),
            seed = 0
        )
        assertTrue(greeting.title.contains("Samim"))
        assertTrue(greeting.question.contains("Kotlin Coroutines Guide"))
        assertTrue(greeting.suggestions.isNotEmpty())

        val bnGreeting = MemoryAndGreetingEngine.generateProactiveGreeting(
            userName = "সামিম",
            language = AssistantLanguage.BENGALI,
            recentSessions = listOf(
                ConversationSessionEntity(id = 2L, title = "অ্যাপ ডিজাইন")
            ),
            memories = emptyList(),
            seed = 0
        )
        assertTrue(bnGreeting.title.contains("সামিম"))
        assertTrue(bnGreeting.question.contains("অ্যাপ ডিজাইন"))
    }
}
