package com.riko.ai

import com.riko.ai.control.RikoCommandParser
import com.riko.ai.control.RikoControlIntent
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.network.RikoAiClient
import com.riko.ai.network.RikoKeyStore
import com.riko.ai.ui.components.RikoOrbGeometry
import com.riko.ai.viewmodel.RikoScreen
import com.riko.ai.viewmodel.RikoUiState
import com.riko.ai.viewmodel.RikoViewModel
import com.riko.ai.voice.RikoTurnDetector
import com.riko.ai.voice.RikoWakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RikoLogoAndStateTest {

    @Test
    fun officialRikoLogoDrawable_isValidJpegAsset() {
        val candidates = listOf(
            File("src/main/res/drawable/riko_logo.jpg"),
            File("app/src/main/res/drawable/riko_logo.jpg")
        )
        val logoFile = candidates.firstOrNull { it.exists() }
        assertTrue("Expected riko_logo.jpg to exist in res/drawable", logoFile != null)
        val bytes = logoFile!!.readBytes()
        assertTrue("Expected riko_logo.jpg to be non-empty", bytes.size > 1024)
        assertEquals(0xFF, bytes[0].toInt() and 0xFF)
        assertEquals(0xD8, bytes[1].toInt() and 0xFF)
        assertEquals(0xFF, bytes[2].toInt() and 0xFF)
    }

    @Test
    fun outerRingAnimations_stayStrictlyOutsideLogoRadius() {
        val sampleRadii = listOf(29f, 43f, 66f, 78f, 120f)
        for (orbRadius in sampleRadii) {
            val minEffectRadius = RikoOrbGeometry.minimumEffectRadiusPx(orbRadius)
            assertTrue(
                "Animation radius ($minEffectRadius) must exceed orb radius ($orbRadius)",
                minEffectRadius > orbRadius
            )
            assertTrue(
                "Container size must accommodate outer halo around riko_logo.jpg",
                RikoOrbGeometry.containerSizeDp(orbRadius * 2f) > orbRadius * 2f
            )
        }
    }

    @Test
    fun wakeWordMatcher_detectsRikoAndExtractsTrailingCommand() {
        assertTrue(RikoWakeWordMatcher.containsWakeWord("Riko"))
        assertTrue(RikoWakeWordMatcher.containsWakeWord("Hey Riko open YouTube"))
        assertTrue(RikoWakeWordMatcher.containsWakeWord("ok rico, install telegram"))
        assertTrue(RikoWakeWordMatcher.containsWakeWord("Hi Reko!"))
        assertFalse(RikoWakeWordMatcher.containsWakeWord("hello assistant how are you"))

        assertEquals(
            "open YouTube",
            RikoWakeWordMatcher.extractCommandAfterWakeWord("Riko open YouTube")
        )
        assertEquals(
            "",
            RikoWakeWordMatcher.extractCommandAfterWakeWord("Hey Riko!")
        )
    }

    @Test
    fun commandParser_parsesOpenYoutubeInstallAppAndSearchWhatIsStar() {
        assertEquals(
            RikoControlIntent.OpenApp("YouTube"),
            RikoCommandParser.parse("open YouTube")
        )
        assertEquals(
            RikoControlIntent.InstallApp(""),
            RikoCommandParser.parse("install an app")
        )
        assertEquals(
            RikoControlIntent.InstallApp("Telegram"),
            RikoCommandParser.parse("install Telegram")
        )
        assertEquals(
            RikoControlIntent.WebSearch(query = "what is star", alsoAnswerWithAi = true),
            RikoCommandParser.parse("search what is star")
        )
        assertEquals(
            RikoControlIntent.SearchYouTube("lo-fi music"),
            RikoCommandParser.parse("search lo-fi music on YouTube")
        )
        assertEquals(
            RikoControlIntent.ToggleFlashlight(enable = true),
            RikoCommandParser.parse("turn on flashlight")
        )
        assertEquals(
            RikoControlIntent.StopConversation,
            RikoCommandParser.parse("stop listening")
        )
        // Normal conversational questions go to Gemini AI
        assertNull(RikoCommandParser.parse("how does photosynthesis work"))
    }

    @Test
    fun humanTurnDetector_waitsForIncompleteQuestionsButSubmitsCompleteOnes() {
        assertTrue(RikoTurnDetector.seemsIncompleteQuestion("can you tell me"))
        assertTrue(RikoTurnDetector.seemsIncompleteQuestion("what is the"))
        assertTrue(RikoTurnDetector.seemsIncompleteQuestion("how does photosynthesis work and"))

        assertFalse(RikoTurnDetector.seemsIncompleteQuestion("what is the brightest star in the sky"))
        assertFalse(RikoTurnDetector.seemsIncompleteQuestion("open youtube"))
        assertFalse(RikoTurnDetector.seemsIncompleteQuestion("search what is star"))
        assertEquals(
            "can you tell me what a neutron star is",
            RikoTurnDetector.combineBufferedParts("can you tell me", "what a neutron star is")
        )
    }

    @Test
    fun wakeWordTrigger_popsBottomCenterBallWithConversationMode() {
        val vm = RikoViewModel()
        assertFalse(vm.uiState.value.wakePopBallVisible)
        vm.onWakeWordDetected()
        assertTrue(vm.uiState.value.wakePopBallVisible)
        assertTrue(vm.uiState.value.conversationActive)
        assertEquals(RikoAssistantState.LISTENING, vm.uiState.value.assistantState)
    }

    @Test
    fun bundledKeyDecoding_roundTripsXorEncodedPayloadWithoutPlaintextInPayload() {
        val sample = "AQ.SampleTestToken_12345"
        val mask = intArrayOf(0x5A, 0xA5, 0x3C, 0xC3, 0x69, 0x96, 0x1F, 0xE1)
        val encoded = sample.encodeToByteArray().mapIndexed { idx, b ->
            ((b.toInt() and 0xFF) xor mask[idx % mask.size]).toString()
        }.joinToString(",")
        assertFalse(encoded.contains("AQ."))
        assertEquals(sample, RikoKeyStore.decodeBundledKey(encoded))
    }

    @Test
    fun speechCleaner_stripsMarkdownForNaturalTts() {
        val raw = "**Hello!** Here is `Riko AI`:\n# Ready"
        assertEquals("Hello! Here is Riko AI: Ready", RikoAiClient.cleanForSpeech(raw))

        val defaultUi = RikoUiState()
        assertEquals(RikoScreen.WELCOME, defaultUi.currentScreen)
        assertTrue(defaultUi.conversationModeEnabled)
        assertTrue(defaultUi.backgroundServiceEnabled)
        assertTrue(defaultUi.wakeWordEnabled)
    }
}
