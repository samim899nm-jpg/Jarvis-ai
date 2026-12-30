package com.example

import com.example.ai.AiProviderType
import com.example.ai.ChatTurn
import com.example.ai.DEFAULT_GEMINI_TIMEOUT_MS
import com.example.ai.DirectGeminiRestClient
import com.example.ai.SpeechCleaner
import com.example.ai.SpeedMode
import com.example.coding.CodingStudioEngine
import com.example.coding.StudioLanguage
import com.example.data.local.JarvisUserPreferences
import com.example.model.AccentPreset
import com.example.model.AiOrbState
import com.example.model.AnimationQuality
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.model.JarvisToolId
import com.example.model.ThemeMode
import com.example.security.SecureCredentialStore
import com.example.voice.GeminiNaturalTtsClient
import com.example.voice.GeminiVoicePersona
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

        assertEquals(8, AiOrbState.entries.size)
        assertEquals(3, AnimationQuality.entries.size)
        assertEquals(3, ThemeMode.entries.size)
        assertEquals(6, AccentPreset.entries.size)
        assertEquals(12, JarvisToolId.entries.size)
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
    fun apiKeyValidationMaskingAndHistoryTrimming_workSafely() {
        assertTrue(AiProviderType.isLikelyGeminiApiKey("  AIzaSyValidKeyValue1234567890  "))
        assertTrue(AiProviderType.isLikelyGeminiApiKey("AQ.Ab8ValidGeminiKeyValue999"))
        assertFalse(AiProviderType.isLikelyGeminiApiKey("short"))
        assertFalse(AiProviderType.isLikelyGeminiApiKey("AIza invalid spaces"))

        assertEquals("AIza...WXYZ", DirectGeminiRestClient.maskApiKey("AIzaSy1234567890ABCDEFWXYZ"))
        assertEquals("AQ.A...eymA", SecureCredentialStore.maskSecret("AQ.Ab8SomeMiddleCharactersHereeymA"))
        assertEquals("****", DirectGeminiRestClient.maskApiKey("short"))

        val oversizedHistory = (1..30).map { idx ->
            ChatTurn(if (idx % 2 == 0) "assistant" else "user", "Turn #$idx " + "x".repeat(2500))
        }
        val trimmed = DirectGeminiRestClient.trimHistorySafely(oversizedHistory)
        assertTrue(trimmed.size <= 14)
        assertTrue(trimmed.sumOf { it.content.length } <= 24_000)
        assertTrue(trimmed.last().content.startsWith("Turn #30"))
    }

    @Test
    fun voiceCatalogAdvisor_prefersFemaleAndWarnsWhenOnlyMaleExists() {
        val voices = listOf(
            VoiceOptionItem("bn-bd-x-bdb-local", "Bengali Male", "bn-BD", isFemaleHeuristic = false, requiresNetwork = false),
            VoiceOptionItem("bn-bd-x-ban-local", "Bengali Female", "bn-BD", isFemaleHeuristic = true, requiresNetwork = false),
            VoiceOptionItem("en-us-x-sfg-local", "English Female", "en-US", isFemaleHeuristic = true, requiresNetwork = false),
            VoiceOptionItem("hi-in-x-hid-local", "Hindi Male", "hi-IN", isFemaleHeuristic = false, requiresNetwork = false)
        )

        val bnAdvice = VoiceCatalogAdvisor.resolveBestFemaleVoice(voices, AssistantLanguage.BENGALI, "")
        assertEquals("bn-bd-x-ban-local", bnAdvice.selectedVoiceName)
        assertNull(bnAdvice.warningMessage)
        assertFalse(bnAdvice.missingFemaleForLanguage)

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
    fun userPreferences_defaultsToLiteMode60sTimeoutAndNaturalVoice() {
        val defaults = JarvisUserPreferences()
        assertFalse(defaults.liteModeEnabled)
        assertTrue(defaults.aiNaturalVoiceEnabled)
        assertEquals("Aoede", defaults.geminiVoicePersona)
        assertEquals(AnimationQuality.BALANCED, defaults.animationQuality)
        assertEquals(60, defaults.requestTimeoutSeconds)
        assertEquals(60_000, DEFAULT_GEMINI_TIMEOUT_MS)
        assertEquals("", defaults.activeDiscoveredModelName)
    }

    @Test
    fun geminiNaturalVoice_parsesPcmRateChunksSpeechAndRanksNeuralVoicesFirst() {
        assertEquals(24000, GeminiNaturalTtsClient.parseSampleRateFromMime("audio/L16;codec=pcm;rate=24000"))
        assertEquals(16000, GeminiNaturalTtsClient.parseSampleRateFromMime("audio/pcm;rate=16000"))
        assertEquals(GeminiVoicePersona.AOEDE, GeminiVoicePersona.fromName("unknown"))
        assertEquals(GeminiVoicePersona.KORE, GeminiVoicePersona.fromName("kore"))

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
