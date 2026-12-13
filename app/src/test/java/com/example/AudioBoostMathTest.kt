package com.example

import com.example.models.PlayerSettings
import com.example.services.AdBlockerEngine
import com.example.services.AudioBoostMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioBoostMathTest {

    @Test
    fun clampsAndCalculatesGainCorrectly() {
        assertEquals(100, PlayerSettings.clampVolumeBoost(50))
        assertEquals(150, PlayerSettings.clampVolumeBoost(150))
        assertEquals(200, PlayerSettings.clampVolumeBoost(260))

        assertEquals(0, AudioBoostMath.gainMillibelsForPercent(100))
        assertEquals(700, AudioBoostMath.gainMillibelsForPercent(150))
        assertEquals(1400, AudioBoostMath.gainMillibelsForPercent(200))

        assertEquals("0.0 dB", AudioBoostMath.gainDbLabel(100))
        assertEquals("+7.0 dB", AudioBoostMath.gainDbLabel(150))
        assertEquals("+14.0 dB", AudioBoostMath.gainDbLabel(200))

        assertFalse(PlayerSettings(volumeBoostPercent = 100).isVolumeBoosted)
        assertTrue(PlayerSettings(volumeBoostPercent = 150).isVolumeBoosted)
    }

    @Test
    fun buildsSafeWebAudioBoostScript() {
        val script150 = AdBlockerEngine.buildAudioBoostJs(150)
        assertTrue(script150.contains("var targetGain = 1.5"))
        assertTrue(script150.contains("el.volume = 1.0"))
        assertTrue(script150.contains("el.muted = false"))
        assertTrue(script150.contains("var isBoosted = 150 > 100"))
    }
}
