package com.example

import com.example.ai.SpeechCleaner
import com.example.ai.SpeedMode
import com.example.coding.CodingStudioEngine
import com.example.coding.StudioLanguage
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.ui.components.ParticlePreset
import com.example.ui.theme.JarvisThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class JarvisV2ModulesTest {

    @Test
    fun themeCatalog_hasAtLeast35DistinctThemes() {
        val themes = JarvisThemeCatalog.allThemes
        assertTrue("Expected >= 35 themes, got ${themes.size}", themes.size >= 35)
        assertEquals(themes.size, themes.map { it.id }.distinct().size)
        assertEquals(themes.size, themes.map { it.name }.distinct().size)
    }

    @Test
    fun particlePresets_hasAtLeast30DistinctPresets() {
        val presets = ParticlePreset.entries
        assertTrue("Expected >= 30 particle presets, got ${presets.size}", presets.size >= 30)
        assertEquals(presets.size, presets.map { it.id }.distinct().size)
    }

    @Test
    fun codingStudio_supports11LanguagesAndZipExport() {
        assertEquals(11, StudioLanguage.entries.size)
        val zipBytes = CodingStudioEngine.createProjectZipBytes(
            listOf(
                "Main.kt" to "fun main() {}",
                "index.html" to "<h1>JARVIS</h1>",
                "styles.css" to "body { color: cyan; }"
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
        assertEquals("<h1>JARVIS</h1>", extracted["index.html"])
        assertEquals("body { color: cyan; }", extracted["styles.css"])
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
    fun speedMode_cyclesThroughModes() {
        assertEquals(SpeedMode.MEDIUM, SpeedMode.FAST.next())
        assertEquals(SpeedMode.EXTREME, SpeedMode.MEDIUM.next())
        assertEquals(SpeedMode.FAST, SpeedMode.EXTREME.next())
        assertEquals(SpeedMode.EXTREME, SpeedMode.fromId("extreme"))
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
        val client = com.example.ai.DirectGeminiRestClient()
        assertEquals(listOf(1, 2, 0), client.buildKeyRotationOrder(totalKeys = 3, startIndex = 1))
        assertEquals(listOf(1, 0), client.buildKeyRotationOrder(totalKeys = 2, startIndex = 99))
        assertTrue(client.buildKeyRotationOrder(totalKeys = 0, startIndex = 0).isEmpty())

        assertEquals("AIzaSy...WXYZ", com.example.ai.DirectGeminiRestClient.maskApiKey("AIzaSy1234567890ABCDEFWXYZ"))
        assertEquals("****", com.example.ai.DirectGeminiRestClient.maskApiKey("short"))
        assertEquals(com.example.ai.AiProviderMode.CUSTOM_KEYS_ONLY, com.example.ai.AiProviderMode.fromId("custom"))
    }
}
