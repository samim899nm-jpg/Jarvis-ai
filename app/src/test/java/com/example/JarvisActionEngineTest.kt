package com.example

import com.example.ai.ActionAllowlistValidator
import com.example.ai.SampleAiCommandInterpreter
import com.example.model.AllowlistedActionId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisActionEngineTest {

    private val interpreter = SampleAiCommandInterpreter()

    @Test
    fun blocksShellAndArbitraryCodeCommands() = runTest {
        val result = interpreter.interpretCommand("Jarvis, run sh -c rm -rf /")
        assertFalse(result.isAllowed)
        assertNull(result.action)
        assertEquals("BLOCKED_UNSAFE_REQUEST", result.intentLabel)
    }

    @Test
    fun parsesPromptVoiceExamplesCorrectly() = runTest {
        val yt = interpreter.interpretCommand("Jarvis, open YouTube.")
        assertTrue(yt.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_YOUTUBE, yt.action?.actionId)

        val torch = interpreter.interpretCommand("Jarvis, turn on flashlight.")
        assertTrue(torch.isAllowed)
        assertEquals(AllowlistedActionId.TOGGLE_FLASHLIGHT, torch.action?.actionId)
        assertEquals("on", torch.action?.parameters?.get("state"))

        val alarm = interpreter.interpretCommand("Jarvis, set an alarm for 7 AM.")
        assertTrue(alarm.isAllowed)
        assertEquals(AllowlistedActionId.SET_ALARM, alarm.action?.actionId)
        assertEquals("7", alarm.action?.parameters?.get("hour"))

        val dnd = interpreter.interpretCommand("Jarvis, turn on Do Not Disturb.")
        assertTrue(dnd.isAllowed)
        assertEquals(AllowlistedActionId.SET_DND, dnd.action?.actionId)
        assertTrue(dnd.action?.requiresConfirmation == true)

        val call = interpreter.interpretCommand("Jarvis, call Alice.")
        assertTrue(call.isAllowed)
        assertEquals(AllowlistedActionId.CALL_CONTACT, call.action?.actionId)
        assertTrue(call.action?.requiresConfirmation == true)
        assertNotNull(call.action?.confirmationReason)
    }

    @Test
    fun allowlistValidatorRejectsBlankInput() {
        val res = ActionAllowlistValidator.validateRawInputSafety("   ")
        assertFalse(res.isAllowed)
    }

    @Test
    fun parsesWebsiteSearchAndBengaliCommands() = runTest {
        val site = interpreter.interpretCommand("Jarvis, open github.com")
        assertTrue(site.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_WEBSITE, site.action?.actionId)
        assertEquals("github.com", site.action?.parameters?.get("url"))

        val search = interpreter.interpretCommand("Jarvis, search Kotlin Jetpack Compose tutorial")
        assertTrue(search.isAllowed)
        assertEquals(AllowlistedActionId.WEB_SEARCH, search.action?.actionId)

        val bnTorch = interpreter.interpretCommand("টর্চ অন করো")
        assertTrue(bnTorch.isAllowed)
        assertEquals(AllowlistedActionId.TOGGLE_FLASHLIGHT, bnTorch.action?.actionId)
        assertEquals("on", bnTorch.action?.parameters?.get("state"))

        val bnCam = interpreter.interpretCommand("ক্যামেরা খোলো")
        assertTrue(bnCam.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_CAMERA, bnCam.action?.actionId)
    }

    @Test
    fun parsesExtendedBanglishAndEnglishOpenCommands() = runTest {
        val settings = interpreter.interpretCommand("settings kholo")
        assertTrue(settings.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_SYSTEM_SETTINGS, settings.action?.actionId)
        assertEquals("android.settings.SETTINGS", settings.action?.parameters?.get("settingsAction"))

        val devOpts = interpreter.interpretCommand("Jarvis open developer options")
        assertTrue(devOpts.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_SYSTEM_SETTINGS, devOpts.action?.actionId)
        assertEquals("android.settings.APPLICATION_DEVELOPMENT_SETTINGS", devOpts.action?.parameters?.get("settingsAction"))

        val storage = interpreter.interpretCommand("amake storage settings open koro")
        assertTrue(storage.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_SYSTEM_SETTINGS, storage.action?.actionId)
        assertEquals("android.settings.INTERNAL_STORAGE_SETTINGS", storage.action?.parameters?.get("settingsAction"))

        val gallery = interpreter.interpretCommand("gallery kholo")
        assertTrue(gallery.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_GALLERY, gallery.action?.actionId)

        val fb = interpreter.interpretCommand("facebook open koro")
        assertTrue(fb.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_APP, fb.action?.actionId)
        assertEquals("facebook", fb.action?.parameters?.get("appName"))

        val play = interpreter.interpretCommand("play store search spotify")
        assertTrue(play.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_PLAY_STORE, play.action?.actionId)
        assertEquals("spotify", play.action?.parameters?.get("query"))

        val maps = interpreter.interpretCommand("maps e dhaka airport")
        assertTrue(maps.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_MAPS, maps.action?.actionId)
        assertEquals("dhaka airport", maps.action?.parameters?.get("query"))

        val calc = interpreter.interpretCommand("open calculator")
        assertTrue(calc.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_CALCULATOR, calc.action?.actionId)

        val files = interpreter.interpretCommand("downloads kholo")
        assertTrue(files.isAllowed)
        assertEquals(AllowlistedActionId.OPEN_FILES, files.action?.actionId)
        assertEquals("true", files.action?.parameters?.get("downloads"))

        val multiStep = interpreter.interpretCommand("open maps and search dhaka")
        assertFalse(multiStep.isAllowed) // Deferred to Gemini multi-step planner
    }

    @Test
    fun validatorRejectsUnallowlistedSystemSettingsTarget() {
        val unsafeSettings = com.example.model.StructuredAction(
            actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
            category = com.example.model.ActionCategory.SETTINGS,
            parameters = mapOf("settingsAction" to "com.evil.UNSAFE_HIDDEN_ACTIVITY"),
            summary = "Unsafe"
        )
        assertFalse(ActionAllowlistValidator.validateAction(unsafeSettings).isAllowed)

        val safeSettings = com.example.model.StructuredAction(
            actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
            category = com.example.model.ActionCategory.SETTINGS,
            parameters = mapOf("settingsAction" to "android.settings.INTERNAL_STORAGE_SETTINGS"),
            summary = "Storage"
        )
        assertTrue(ActionAllowlistValidator.validateAction(safeSettings).isAllowed)
    }

    @Test
    fun directiveParserExtractsAndStripsJarvisActionTags() {
        val partial = "Sure, opening Storage now.[[JARVIS_ACTION:{\"actionType\":\"OPEN"
        assertEquals("Sure, opening Storage now.", com.example.ai.JarvisAiDirectiveParser.stripTagsForDisplay(partial))

        val full = """
            Opening Gallery and Play Store for you.
            [[JARVIS_ACTION:{"actionType":"OPEN_GALLERY","target":""}]]
            [[JARVIS_ACTION:{"actionType":"OPEN_PLAY_STORE","target":"spotify"}]]
        """.trimIndent()
        val (cleanText, steps) = com.example.ai.JarvisAiDirectiveParser.extractDirectives(full)
        assertEquals("Opening Gallery and Play Store for you.", cleanText)
        assertEquals(2, steps.size)
        val firstAction = com.example.ai.JarvisAiDirectiveParser.toValidatedStructuredAction(steps[0])
        val secondAction = com.example.ai.JarvisAiDirectiveParser.toValidatedStructuredAction(steps[1])
        assertEquals(AllowlistedActionId.OPEN_GALLERY, firstAction?.actionId)
        assertEquals(AllowlistedActionId.OPEN_PLAY_STORE, secondAction?.actionId)
        assertEquals("spotify", secondAction?.parameters?.get("query"))
    }
}
