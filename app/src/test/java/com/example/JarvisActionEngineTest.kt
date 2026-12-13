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
}
