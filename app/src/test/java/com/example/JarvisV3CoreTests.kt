package com.example

import com.example.ai.AiModelCatalog
import com.example.ai.AiModelProfile
import com.example.ai.AiProviderMode
import com.example.ai.AiProviderType
import com.example.ai.AiRoutingRequestConfig
import com.example.ai.DirectGeminiRestClient
import com.example.ai.GeminiAiRepository
import com.example.ai.SpeechCleaner
import com.example.ai.SpeedMode
import com.example.ai.StoredApiCredential
import com.example.coding.CodingStudioEngine
import com.example.coding.StudioLanguage
import com.example.model.AccentPreset
import com.example.model.AiOrbState
import com.example.model.AnimationQuality
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.model.JarvisToolId
import com.example.model.ThemeMode
import com.example.security.SecureCredentialStore
import com.example.voice.VoiceCatalogAdvisor
import com.example.voice.VoiceOptionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class JarvisV3CoreTests {

    @Test
    fun codingStudio_supports11LanguagesAndZipExport() {
        assertEquals(11, StudioLanguage.entries.size)
        val zipBytes = CodingStudioEngine.createProjectZipBytes(
            listOf(
                "Main.kt" to "fun main() {}",
                "index.html" to "<h1>JARVIS V3.0</h1>",
                "styles.css" to "body { color: #10B981; }"
            )
        )
        assertTrue(zipBytes.isNotEmpty())

        val extracted = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                extracted[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                entry = zis.nextEntry
            }
        }
        assertEquals("fun main() {}", extracted["Main.kt"])
        assertEquals("<h1>JARVIS V3.0</h1>", extracted["index.html"])
        assertEquals("body { color: #10B981; }", extracted["styles.css"])
    }

    @Test
    fun speechCleaner_stripsMarkdownAndCodeBlocks() {
        val raw = "**Hello!** Check ```kotlin\nfun test() {}\n``` and `val x = 1` #heading"
        val cleaned = SpeechCleaner.forSpeech(raw)
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("fun test()"))
        assertFalse(cleaned.contains("`"))
        assertTrue(cleaned.contains("Hello!"))
    }

    @Test
    fun speedModeAndDesignEnums_coverExpectedOptions() {
        assertEquals(SpeedMode.MEDIUM, SpeedMode.FAST.next())
        assertEquals(SpeedMode.EXTREME, SpeedMode.MEDIUM.next())
        assertEquals(SpeedMode.FAST, SpeedMode.EXTREME.next())
        assertEquals(SpeedMode.EXTREME, SpeedMode.fromId("extreme"))

        assertEquals(6, AiOrbState.entries.size)
        assertEquals(3, AnimationQuality.entries.size)
        assertEquals(3, ThemeMode.entries.size)
        assertEquals(4, AccentPreset.entries.size)
        assertEquals(11, JarvisToolId.entries.size)
    }

    @Test
    fun languagesAndPersonalities_coverBengaliHindiEnglish() {
        val langs = AssistantLanguage.entries.map { it.bcp47 }
        assertTrue(langs.contains("en-US"))
        assertTrue(langs.contains("bn-BD"))
        assertTrue(langs.contains("hi-IN"))
        assertTrue(AssistantPersonality.entries.size >= 4)
    }

    @Test
    fun multiKeyRotation_wrapsAroundAndMasksSafely() {
        val client = DirectGeminiRestClient()
        assertEquals(listOf(1, 2, 0), client.buildKeyRotationOrder(totalKeys = 3, startIndex = 1))
        assertEquals(listOf(1, 0), client.buildKeyRotationOrder(totalKeys = 2, startIndex = 99))
        assertTrue(client.buildKeyRotationOrder(totalKeys = 0, startIndex = 0).isEmpty())

        assertEquals("AIzaSy...WXYZ", DirectGeminiRestClient.maskApiKey("AIzaSy1234567890ABCDEFWXYZ"))
        assertEquals("****", DirectGeminiRestClient.maskApiKey("short"))
        assertEquals("****", SecureCredentialStore.maskSecret("tiny"))
        assertEquals(AiProviderMode.CUSTOM_KEYS_ONLY, AiProviderMode.fromId("custom"))
    }

    @Test
    fun aiRepository_routesActiveFallbacksAndCredentialsCorrectly() {
        val repo = GeminiAiRepository()
        val active = AiModelCatalog.builtInModels.first { it.providerType == AiProviderType.OPENROUTER }
        val fallbackDirect = AiModelCatalog.builtInModels.first { it.providerType == AiProviderType.GEMINI_DIRECT }
        val disabledFallback = fallbackDirect.copy(id = "disabled_one", enabled = false)

        val autoQueue = repo.buildExecutionQueue(
            AiRoutingRequestConfig(
                activeModel = active,
                fallbackModels = listOf(fallbackDirect, disabledFallback),
                providerMode = AiProviderMode.AUTO
            )
        )
        assertEquals(active.id, autoQueue.first().id)
        assertTrue(autoQueue.any { it.id == fallbackDirect.id })
        assertFalse(autoQueue.any { it.id == "disabled_one" })
        assertTrue(autoQueue.any { it.providerType == AiProviderType.FIREBASE_AI })

        val customOnlyQueue = repo.buildExecutionQueue(
            AiRoutingRequestConfig(
                activeModel = active,
                fallbackModels = listOf(fallbackDirect),
                providerMode = AiProviderMode.CUSTOM_KEYS_ONLY
            )
        )
        assertFalse(customOnlyQueue.any { it.providerType == AiProviderType.FIREBASE_AI })

        assertEquals(AiProviderType.GEMINI_DIRECT, AiProviderType.detectFromApiKey("AIzaSyDummyTest12345"))
        assertEquals(AiProviderType.OPENROUTER, AiProviderType.detectFromApiKey("sk-or-v1-test123"))
        assertEquals(AiProviderType.CUSTOM_OPENAI, AiProviderType.detectFromApiKey("sk-proj-test123"))
        assertNull(AiProviderType.detectFromApiKey("unknown_format"))

        val creds = listOf(
            StoredApiCredential("c1", "Key 1", AiProviderType.OPENROUTER, "sk-1", enabled = true),
            StoredApiCredential("c2", "Key 2", AiProviderType.OPENROUTER, "sk-2", enabled = true),
            StoredApiCredential("c3", "Disabled", AiProviderType.OPENROUTER, "sk-3", enabled = false)
        )
        val ordered = repo.orderedCredentialsForProvider(creds, AiProviderType.OPENROUTER, "c2")
        assertEquals(listOf("c2", "c1"), ordered.map { it.id })

        // Even if activeModel is GEMINI_DIRECT, providing only an OpenRouter key routes cleanly to OpenRouter models
        val autoMatchedQueue = repo.buildExecutionQueue(
            AiRoutingRequestConfig(
                activeModel = fallbackDirect,
                credentials = creds,
                providerMode = AiProviderMode.CUSTOM_KEYS_ONLY
            )
        )
        assertTrue(autoMatchedQueue.isNotEmpty())
        assertTrue(autoMatchedQueue.all { it.providerType == AiProviderType.OPENROUTER })
    }

    @Test
    fun voiceCatalogAdvisor_prefersFemaleAndWarnsWhenOnlyMaleExists() {
        val voices = listOf(
            VoiceOptionItem("bn-bd-x-bdb-local", "Bengali Male", "bn-BD", isFemaleHeuristic = false, requiresNetwork = false),
            VoiceOptionItem("bn-bd-x-ban-local", "Bengali Female", "bn-BD", isFemaleHeuristic = true, requiresNetwork = false),
            VoiceOptionItem("en-us-x-sfg-local", "English Female", "en-US", isFemaleHeuristic = true, requiresNetwork = false),
            VoiceOptionItem("hi-in-x-hid-local", "Hindi Male", "hi-IN", isFemaleHeuristic = false, requiresNetwork = false)
        )

        // Bengali has female voice -> selects it cleanly with no warning
        val bnAdvice = VoiceCatalogAdvisor.resolveBestFemaleVoice(voices, AssistantLanguage.BENGALI, "")
        assertEquals("bn-bd-x-ban-local", bnAdvice.selectedVoiceName)
        assertNull(bnAdvice.warningMessage)
        assertFalse(bnAdvice.missingFemaleForLanguage)

        // Hindi only has a male voice -> refuses silent switch to male, falls back to English female & emits warning
        val hiAdvice = VoiceCatalogAdvisor.resolveBestFemaleVoice(voices, AssistantLanguage.HINDI, "")
        assertEquals("en-us-x-sfg-local", hiAdvice.selectedVoiceName)
        assertNotNull(hiAdvice.warningMessage)
        assertTrue(hiAdvice.missingFemaleForLanguage)
        assertFalse(VoiceCatalogAdvisor.isFemaleVoiceDescriptor("hi-in-x-hid-local"))
        assertTrue(VoiceCatalogAdvisor.isExplicitlyMaleDescriptor("hi-in-x-hid-local"))
    }

    @Test
    fun voiceCatalogAdvisor_computesNormalizedPcmRms() {
        val silent = ByteArray(64)
        assertEquals(0f, VoiceCatalogAdvisor.computeNormalizedPcmRms(silent, silent.size, 16), 0.0001f)

        // Full-scale 16-bit square wave (+/- 16000 little-endian)
        val loud = ByteArray(64)
        var i = 0
        while (i + 1 < loud.size) {
            val sample = if ((i / 2) % 2 == 0) 16000 else -16000
            loud[i] = (sample and 0xFF).toByte()
            loud[i + 1] = ((sample shr 8) and 0xFF).toByte()
            i += 2
        }
        val rms = VoiceCatalogAdvisor.computeNormalizedPcmRms(loud, loud.size, 16)
        assertTrue("Expected high RMS, got $rms", rms > 0.7f && rms <= 1.0f)
    }

    @Test
    fun geminiLatestModels_andApiKeyOnlyQueue_workWithoutModelSetup() {
        assertEquals("gemini-2.5-flash", com.example.ai.DIRECT_REST_MODELS.first())
        assertTrue(com.example.ai.DIRECT_REST_MODELS.contains("gemini-2.5-pro"))
        assertTrue(com.example.ai.DIRECT_REST_MODELS.contains("gemini-2.5-flash-lite"))
        assertTrue(com.example.ai.DIRECT_REST_MODELS.contains("gemini-2.0-flash"))

        val repo = GeminiAiRepository()
        val disabledFirebase = AiModelCatalog.builtInModels
            .first { it.providerType == AiProviderType.FIREBASE_AI }
            .copy(enabled = false)
        val geminiKeyOnly = listOf(
            StoredApiCredential("g1", "Gemini Key", AiProviderType.GEMINI_DIRECT, "AIzaSyAutoRouteKey123456", enabled = true)
        )

        val queue = repo.buildExecutionQueue(
            AiRoutingRequestConfig(
                activeModel = disabledFirebase,
                fallbackModels = emptyList(),
                credentials = geminiKeyOnly,
                providerMode = AiProviderMode.CUSTOM_KEYS_ONLY
            )
        )
        assertTrue(queue.isNotEmpty())
        assertTrue(queue.all { it.providerType == AiProviderType.GEMINI_DIRECT })
        assertTrue(queue.any { it.modelSlug == "gemini-2.5-flash" })
        assertTrue(queue.any { it.modelSlug == "gemini-2.5-pro" })
    }

    @Test
    fun userPreferences_defaultsToLiteModeAndLowMotion() {
        val defaults = com.example.data.local.JarvisUserPreferences()
        assertTrue(defaults.liteModeEnabled)
        assertTrue(defaults.aiNaturalVoiceEnabled)
        assertEquals("Aoede", defaults.geminiVoicePersona)
        assertEquals(AnimationQuality.LOW, defaults.animationQuality)
        assertTrue(defaults.fallbackModelIds.contains("gemini_2_5_pro"))
    }

    @Test
    fun geminiNaturalVoice_parsesPcmRateChunksSpeechAndRanksNeuralVoicesFirst() {
        assertEquals(24000, com.example.voice.GeminiNaturalTtsClient.parseSampleRateFromMime("audio/L16;codec=pcm;rate=24000"))
        assertEquals(16000, com.example.voice.GeminiNaturalTtsClient.parseSampleRateFromMime("audio/pcm;rate=16000"))
        assertEquals(com.example.voice.GeminiVoicePersona.AOEDE, com.example.voice.GeminiVoicePersona.fromName("unknown"))
        assertEquals(com.example.voice.GeminiVoicePersona.KORE, com.example.voice.GeminiVoicePersona.fromName("kore"))

        val longReply = "First sentence is here. Second sentence explains more details! Third sentence finishes cleanly."
        val chunks = SpeechCleaner.splitNaturalChunks(longReply, maxChunkChars = 55)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.length <= 55 })

        val voices = listOf(
            VoiceOptionItem("en-us-x-sfg-local", "English Local", "en-US", isFemaleHeuristic = true, requiresNetwork = false, qualityScore = 200),
            VoiceOptionItem("en-us-x-sfg-network", "English Neural", "en-US", isFemaleHeuristic = true, requiresNetwork = true, qualityScore = 500)
        )
        val best = VoiceCatalogAdvisor.resolveBestFemaleVoice(voices, AssistantLanguage.ENGLISH, "")
        assertEquals("en-us-x-sfg-network", best.selectedVoiceName)
    }
}
