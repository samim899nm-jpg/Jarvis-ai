package com.example

import com.example.avatar.GlbModelLoader
import com.example.coding.CodingStudioEngine
import com.example.coding.StudioLanguage
import com.example.model.AssistantLanguage
import com.example.model.AssistantPersonality
import com.example.security.SecureApiKeyStore
import com.example.ui.components.ParticlePreset
import com.example.ui.theme.JarvisThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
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
    fun apiKeyMasking_neverExposesFullKey() {
        val sampleKey = "sk-or-v1-1234567890abcdef9876"
        val masked = SecureApiKeyStore.maskApiKey(sampleKey)
        assertFalse(masked.contains("1234567890"))
        assertTrue(masked.startsWith("sk-o"))
        assertTrue(masked.endsWith("9876"))
        assertEquals("", SecureApiKeyStore.maskApiKey("   "))
    }

    @Test
    fun glbHeaderParser_validatesBinaryHeader() {
        val buf = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(GlbModelLoader.GLB_MAGIC)
        buf.putInt(2)
        buf.putInt(32)
        buf.putInt(4)
        buf.putInt(0x4E4F534A) // JSON
        buf.putInt(0)
        buf.putInt(0)
        buf.putInt(0)

        val info = GlbModelLoader.parseHeader(buf.array())
        assertEquals(GlbModelLoader.GLB_MAGIC, info.magic)
        assertEquals(2, info.version)
        assertEquals(4, info.jsonChunkLength)
    }

    @Test
    fun languagesAndPersonalities_coverBengaliHindiEnglish() {
        val langs = AssistantLanguage.entries.map { it.bcp47 }
        assertTrue(langs.contains("en-US"))
        assertTrue(langs.contains("bn-BD"))
        assertTrue(langs.contains("hi-IN"))
        assertTrue(AssistantPersonality.entries.size >= 4)
    }
}
