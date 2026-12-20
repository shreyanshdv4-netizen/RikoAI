package com.riko.ai

import com.riko.ai.model.RikoAssistantState
import com.riko.ai.ui.components.RikoOrbGeometry
import com.riko.ai.viewmodel.RikoScreen
import com.riko.ai.viewmodel.RikoUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RikoLogoAndStateTest {

    @Test
    fun officialRikoLogoDrawable_isValidJpegAsset() {
        // Unit tests run with working directory at `app/`
        val candidates = listOf(
            File("src/main/res/drawable/riko_logo.jpg"),
            File("app/src/main/res/drawable/riko_logo.jpg")
        )
        val logoFile = candidates.firstOrNull { it.exists() }
        assertTrue("Expected riko_logo.jpg to exist in res/drawable", logoFile != null)
        val bytes = logoFile!!.readBytes()
        assertTrue("Expected riko_logo.jpg to be non-empty", bytes.size > 1024)
        // Verify JPEG SOI marker FF D8 FF
        assertEquals(0xFF, bytes[0].toInt() and 0xFF)
        assertEquals(0xD8, bytes[1].toInt() and 0xFF)
        assertEquals(0xFF, bytes[2].toInt() and 0xFF)
    }

    @Test
    fun outerRingAnimations_stayStrictlyOutsideLogoRadius() {
        val sampleRadii = listOf(29f, 66f, 78f, 120f)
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
    fun assistantStates_coverIdleListeningThinkingSpeaking() {
        val states = RikoAssistantState.entries
        assertEquals(
            listOf(
                RikoAssistantState.IDLE,
                RikoAssistantState.LISTENING,
                RikoAssistantState.THINKING,
                RikoAssistantState.SPEAKING
            ),
            states
        )
        val defaultUi = RikoUiState()
        assertEquals(RikoScreen.WELCOME, defaultUi.currentScreen)
        assertTrue(defaultUi.floatingBallEnabled)
    }
}
