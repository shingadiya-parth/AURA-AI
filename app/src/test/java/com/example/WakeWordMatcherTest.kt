package com.example

import com.example.aura.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun strictSensitivityRequiresFullWakePhrase() {
        assertTrue(WakeWordMatcher.matchWakeWord("Hey Aura open Chrome", baseSensitivity = 0.2f).matched)
        assertEquals("open Chrome", WakeWordMatcher.matchWakeWord("Hey Aura open Chrome", baseSensitivity = 0.2f).remainder)
        assertFalse(WakeWordMatcher.matchWakeWord("aura", baseSensitivity = 0.2f).matched)
        assertFalse(WakeWordMatcher.matchWakeWord("hey laura", baseSensitivity = 0.2f).matched)
    }

    @Test
    fun balancedSensitivityMatchesAuraAndExtractsCommand() {
        val m = WakeWordMatcher.matchWakeWord("Aura search YouTube for lo-fi", baseSensitivity = 0.6f)
        assertTrue(m.matched)
        assertEquals("search YouTube for lo-fi", m.remainder)
        assertTrue(WakeWordMatcher.matchWakeWord("હે ઓરા", baseSensitivity = 0.6f).matched)
        assertTrue(WakeWordMatcher.matchWakeWord("ओरा", baseSensitivity = 0.6f).matched)
    }

    @Test
    fun sensitiveTierCatchesCloseNearMisses() {
        assertTrue(WakeWordMatcher.matchWakeWord("hey laura open youtube", baseSensitivity = 0.85f).matched)
        assertTrue(WakeWordMatcher.matchWakeWord("hey aurora", baseSensitivity = 0.9f).matched)
    }

    @Test
    fun avoidsFalseSubstringMatches() {
        assertFalse(WakeWordMatcher.matchWakeWord("restaurant near me", baseSensitivity = 0.8f).matched)
        assertFalse(WakeWordMatcher.matchWakeWord("corporate storage", baseSensitivity = 0.9f).matched)
    }

    @Test
    fun tightensMatchingAndRaisesNoiseGateDuringMusic() {
        // Music playing drops effective sensitivity to <= 0.25 (strict)
        assertFalse(WakeWordMatcher.matchWakeWord("aura", baseSensitivity = 0.8f, isMusicActive = true).matched)
        assertTrue(WakeWordMatcher.matchWakeWord("Hey Aura", baseSensitivity = 0.8f, isMusicActive = true).matched)
        val quietGate = WakeWordMatcher.rmsEnergyThreshold(0.6f, isMusicActive = false)
        val musicGate = WakeWordMatcher.rmsEnergyThreshold(0.6f, isMusicActive = true)
        assertTrue(musicGate > quietGate)
    }

    @Test
    fun pausesForCallOtherMicAndOwnVoice() {
        assertNotNull(WakeWordMatcher.shouldPauseForEnvironment(isCallActive = true, isOtherMicActive = false, isAuraSpeaking = false))
        assertNotNull(WakeWordMatcher.shouldPauseForEnvironment(isCallActive = false, isOtherMicActive = true, isAuraSpeaking = false))
        assertNotNull(WakeWordMatcher.shouldPauseForEnvironment(isCallActive = false, isOtherMicActive = false, isAuraSpeaking = true))
        assertNull(WakeWordMatcher.shouldPauseForEnvironment(isCallActive = false, isOtherMicActive = false, isAuraSpeaking = false))
    }

    @Test
    fun sensitivityTierLabelsMatchThresholds() {
        assertEquals("Strict", WakeWordMatcher.sensitivityTierLabel(0.2f))
        assertEquals("Balanced", WakeWordMatcher.sensitivityTierLabel(0.6f))
        assertEquals("Sensitive", WakeWordMatcher.sensitivityTierLabel(0.85f))
    }
}
