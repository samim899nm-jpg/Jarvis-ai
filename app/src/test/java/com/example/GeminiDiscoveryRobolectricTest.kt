package com.example

import com.example.ai.AiErrorCategory
import com.example.ai.AiStreamEvent
import com.example.ai.DISCOVERY_BACKOFF_DELAYS_MS
import com.example.ai.DirectGeminiRestClient
import com.example.ai.GeminiAiRepository
import com.example.ai.GeminiModelCacheStore
import com.example.ai.GeminiModelCatalogEngine
import com.example.ai.GeminiModelCatalogParser
import com.example.ai.GeminiStreamExecutor
import com.example.ai.GeminiUnaryExecutor
import com.example.ai.InMemoryModelCacheBackend
import com.example.ai.MODEL_CACHE_TTL_MS
import com.example.ai.ModelsEndpointFetcher
import com.example.ai.RawModelListFetchResult
import com.example.ai.SingleModelCallResult
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiDiscoveryRobolectricTest {

    @Test
    fun modelDiscoveryParser_excludes2xOlderDeprecatedAndPaidOnlyAndSortsNewestFirst() {
        val rawJson = """
            {
              "models": [
                {
                  "name": "models/gemini-1.5-pro",
                  "displayName": "Old 1.5 Pro",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-2.0-flash",
                  "displayName": "Legacy Flash",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-2.5-pro",
                  "displayName": "2.5 Pro",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-3.0-flash-deprecated",
                  "displayName": "Deprecated Model",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-3.5-pro",
                  "displayName": "Gemini 3.5 Pro",
                  "description": "Paid tier only model requiring billing.",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-3.2-embedding",
                  "displayName": "Embedding Only",
                  "supportedGenerationMethods": ["embedContent"]
                },
                {
                  "name": "models/gemini-3.0-flash",
                  "displayName": "Gemini 3.0 Flash",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-3.8-flash-preview",
                  "displayName": "Gemini 3.8 Flash Preview",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-3.8-flash",
                  "displayName": "Gemini 3.8 Flash",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-3.5-pro-tts",
                  "displayName": "Gemini 3.5 TTS",
                  "supportedGenerationMethods": ["generateContent"]
                }
              ]
            }
        """.trimIndent()

        val parsed = GeminiModelCatalogParser.parseModelsResponse(rawJson)
        val slugs = parsed.chatModels.map { it.slug }

        assertEquals(listOf("gemini-3.8-flash", "gemini-3.8-flash-preview", "gemini-3.0-flash"), slugs)
        assertTrue(parsed.chatModels.all { it.versionMajor >= 3 })
        assertFalse(slugs.any { it.contains("1.5") || it.contains("2.0") || it.contains("2.5") })
        assertEquals(listOf("gemini-3.5-pro-tts"), parsed.ttsModels.map { it.slug })

        val taintedCacheJson = """
            [
              {"slug":"gemini-2.0-flash","displayName":"2.0","versionMajor":2,"versionMinor":0,"versionPatch":0},
              {"slug":"gemini-3.8-flash","displayName":"3.8","versionMajor":3,"versionMinor":8,"versionPatch":0}
            ]
        """.trimIndent()
        val decoded = GeminiModelCatalogParser.decodeCachedList(taintedCacheJson)
        assertEquals(listOf("gemini-3.8-flash"), decoded.map { it.slug })
    }

    @Test
    fun modelDiscoveryEngine_cachesFor24HoursInvalidatesOnKeyChangeAndUsesBackoff() = runTest {
        var nowMs = 1_000_000L
        val recordedDelays = mutableListOf<Long>()
        var fetchCalls = 0
        var shouldFailNetwork = false

        val catalogJson = """
            {
              "models": [
                {"name": "models/gemini-3.9-flash", "displayName": "Gemini 3.9 Flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.6-flash", "displayName": "Gemini 3.6 Flash", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()

        val fetcher = ModelsEndpointFetcher { _, _ ->
            fetchCalls++
            if (shouldFailNetwork) {
                RawModelListFetchResult.Error(AiErrorCategory.NO_INTERNET, "Offline", retryable = true)
            } else {
                RawModelListFetchResult.Success(catalogJson)
            }
        }

        val engine = GeminiModelCatalogEngine(
            cacheStore = GeminiModelCacheStore(InMemoryModelCacheBackend()),
            fetcher = fetcher,
            delayFn = { recordedDelays.add(it) },
            nowProvider = { nowMs }
        )

        val first = engine.getOrDiscoverModels("AIzaSyFirstKey1234567890")
        assertEquals(1, fetchCalls)
        assertFalse(first.fromCache)
        assertEquals("gemini-3.9-flash", first.chatModels.first().slug)

        nowMs += 60_000L
        val second = engine.getOrDiscoverModels("AIzaSyFirstKey1234567890")
        assertEquals(1, fetchCalls)
        assertTrue(second.fromCache)

        val keyChanged = engine.getOrDiscoverModels("AQ.Ab8SecondKey9876543210")
        assertEquals(2, fetchCalls)
        assertFalse(keyChanged.fromCache)

        engine.getOrDiscoverModels("AIzaSyFirstKey1234567890", forceRefresh = true)
        fetchCalls = 0
        nowMs += MODEL_CACHE_TTL_MS + 10L
        shouldFailNetwork = true

        val staleFallback = engine.getOrDiscoverModels("AIzaSyFirstKey1234567890")
        assertEquals(4, fetchCalls)
        assertEquals(DISCOVERY_BACKOFF_DELAYS_MS, recordedDelays)
        assertTrue(staleFallback.fromCache)
        assertEquals("gemini-3.9-flash", staleFallback.chatModels.first().slug)

        engine.clearCache()
        assertTrue(engine.getCachedChatModels("AIzaSyFirstKey1234567890").isEmpty())
    }

    @Test
    fun automaticModelFallback_recoversAcross429And404AndExplicitlyClassifiesErrors() = runTest {
        val triedModels = mutableListOf<String>()
        val client = DirectGeminiRestClient(
            streamExecutor = GeminiStreamExecutor { _, slug, _, _, onDelta ->
                triedModels.add(slug)
                when (slug) {
                    "gemini-3.9-flash" -> SingleModelCallResult.Err(
                        httpCode = 429,
                        category = AiErrorCategory.RATE_LIMIT,
                        message = "Rate limit",
                        canFallbackToNextModel = true
                    )
                    "gemini-3.8-flash" -> SingleModelCallResult.Err(
                        httpCode = 404,
                        category = AiErrorCategory.MODEL_UNAVAILABLE,
                        message = "Not found",
                        canFallbackToNextModel = true
                    )
                    else -> {
                        onDelta("Hello ")
                        onDelta("from fallback")
                        SingleModelCallResult.Ok("Hello from fallback")
                    }
                }
            },
            unaryExecutor = GeminiUnaryExecutor { _, slug, _, _ ->
                SingleModelCallResult.Ok("OK from $slug")
            }
        )

        val catalogJson = """
            {
              "models": [
                {"name": "models/gemini-3.9-flash", "displayName": "Gemini 3.9 Flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.8-flash", "displayName": "Gemini 3.8 Flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.5-flash-lite", "displayName": "Gemini 3.5 Flash-Lite", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()

        val repo = GeminiAiRepository(
            cacheBackend = InMemoryModelCacheBackend(),
            directClient = client,
            modelsFetcher = { _, _ -> RawModelListFetchResult.Success(catalogJson) }
        )

        val events = repo.streamChat(
            apiKey = "AQ.Ab8ValidWorkingKey12345",
            systemInstruction = "Help clearly",
            history = emptyList(),
            userPrompt = "Hi Jarvis"
        ).toList()

        assertEquals(listOf("gemini-3.9-flash", "gemini-3.8-flash", "gemini-3.5-flash-lite"), triedModels)
        assertFalse(events.any { it is AiStreamEvent.Error })
        val completed = events.filterIsInstance<AiStreamEvent.Completed>().single()
        assertEquals("Hello from fallback", completed.fullText)
        assertEquals("Gemini 3.5 Flash-Lite", completed.modelUsed)

        assertEquals(AiErrorCategory.RATE_LIMIT, DirectGeminiRestClient.classifyHttpStatus(429, """{"error":{"message":"Too many requests"}}""").first)
        assertEquals(AiErrorCategory.QUOTA_EXCEEDED, DirectGeminiRestClient.classifyHttpStatus(429, """{"error":{"status":"RESOURCE_EXHAUSTED","message":"Quota exceeded"}}""").first)
        assertEquals(AiErrorCategory.RATE_LIMIT, DirectGeminiRestClient.classifyHttpStatus(429, """{"error":{"status":"RESOURCE_EXHAUSTED","message":"Quota exceeded for quota metric 'Generate Content API requests per minute' and limit 'RequestsPerMinutePerProjectPerModel-FreeTier'. Please retry in 2.5s."}}""").first)
        val limitZeroDetails = DirectGeminiRestClient.parseHttpErrorDetails(
            429,
            """{"error":{"status":"RESOURCE_EXHAUSTED","message":"Quota exceeded for metric: generativelanguage.googleapis.com/generate_content_free_tier_requests, limit: 0, model: gemini-3.1-pro-preview"}}"""
        )
        assertEquals(AiErrorCategory.QUOTA_EXCEEDED, limitZeroDetails.category)
        assertTrue(limitZeroDetails.isLimitZeroQuota)
        assertEquals(AiErrorCategory.INVALID_KEY, DirectGeminiRestClient.classifyHttpStatus(401, """{"error":{"message":"API key not valid"}}""").first)
        assertEquals(AiErrorCategory.MODEL_UNAVAILABLE, DirectGeminiRestClient.classifyHttpStatus(404, """{"error":{"message":"Model not found"}}""").first)
        assertNotNull(DirectGeminiRestClient.inspectSafetyBlock("""{"promptFeedback":{"blockReason":"SAFETY"}}"""))
        assertNotNull(DirectGeminiRestClient.inspectSafetyBlock("""{"candidates":[{"finishReason":"SAFETY"}]}"""))
    }

    @Test
    fun keyValidation_excludesImageAndCustomtoolsProbesPastTop4AndDemotesLimitZeroModels() = runTest {
        val probedSlugs = mutableListOf<String>()
        val catalogJson = """
            {
              "models": [
                {"name": "models/gemini-3.5-pro-image-preview", "displayName": "Gemini 3.5 Pro Image", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.5-pro-customtools", "displayName": "Gemini 3.5 CustomTools", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.5-pro-preview", "displayName": "Gemini 3.5 Pro Preview", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.4-pro-preview", "displayName": "Gemini 3.4 Pro Preview", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.3-pro", "displayName": "Gemini 3.3 Pro", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.2-pro", "displayName": "Gemini 3.2 Pro", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.0-flash", "displayName": "Gemini 3.0 Flash", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()

        val parsed = GeminiModelCatalogParser.parseModelsResponse(catalogJson)
        val parsedSlugs = parsed.chatModels.map { it.slug }
        assertFalse(parsedSlugs.any { it.contains("-image") || it.contains("-customtools") })

        val client = DirectGeminiRestClient(
            unaryExecutor = GeminiUnaryExecutor { _, slug, _, _ ->
                probedSlugs.add(slug)
                if (slug == "gemini-3.0-flash") {
                    SingleModelCallResult.Ok("OK")
                } else {
                    SingleModelCallResult.Err(
                        httpCode = 429,
                        category = AiErrorCategory.QUOTA_EXCEEDED,
                        message = "Free-tier quota is unavailable (limit: 0).",
                        canFallbackToNextModel = true,
                        isLimitZeroQuota = true
                    )
                }
            }
        )

        val repo = GeminiAiRepository(
            cacheBackend = InMemoryModelCacheBackend(),
            directClient = client,
            modelsFetcher = { _, _ -> RawModelListFetchResult.Success(catalogJson) }
        )

        val outcome = repo.validateAndConnectKey("AIzaSyValidFreeTierKey1234567890")
        assertTrue(outcome.isValid)
        assertEquals("Gemini 3.0 Flash", outcome.activeModel?.displayName)
        assertEquals("gemini-3.0-flash", probedSlugs.first())

        // Also test when 5 Pro models appear BEFORE Flash in a pure fallback stream
        probedSlugs.clear()
        val unaryAllProFirst = client.verifyKeyOnDiscoveredModels(
            apiKey = "AIzaSyValidFreeTierKey1234567890",
            discoveredModels = parsed.chatModels.filter { "pro" in it.slug } + parsed.chatModels.filter { it.slug == "gemini-3.0-flash" }
        )
        assertTrue(unaryAllProFirst.isWorking)
        assertEquals("Gemini 3.0 Flash", unaryAllProFirst.modelUsed)
    }

    @Test
    fun keyValidation_connectsValidKeyWhenModelsListSucceedsAndProbeOnlyHitsTransientRateLimit() = runTest {
        var attempts = 0
        val recordedDelays = mutableListOf<Long>()
        val catalogJson = """
            {
              "models": [
                {"name": "models/gemini-3.1-flash-lite-preview", "displayName": "Gemini 3.1 Flash-Lite Preview", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()

        val client = DirectGeminiRestClient(
            unaryExecutor = GeminiUnaryExecutor { _, _, _, _ ->
                attempts++
                SingleModelCallResult.Err(
                    httpCode = 429,
                    category = AiErrorCategory.RATE_LIMIT,
                    message = "Rate limit reached. Tap Retry in a moment.",
                    canFallbackToNextModel = true,
                    retryAfterMs = 1_500L
                )
            },
            delayFn = { recordedDelays.add(it) }
        )

        val repo = GeminiAiRepository(
            cacheBackend = InMemoryModelCacheBackend(),
            directClient = client,
            modelsFetcher = { _, _ -> RawModelListFetchResult.Success(catalogJson) }
        )

        val outcome = repo.validateAndConnectKey("AIzaSyValidBusyRateLimitKey123456")
        assertTrue(outcome.isValid)
        assertEquals(2, attempts)
        assertEquals(listOf(1_500L), recordedDelays)
        assertEquals("Gemini 3.1 Flash-Lite Preview", outcome.activeModel?.displayName)
    }
}
