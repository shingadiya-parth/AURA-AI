package com.example

import com.example.aura.data.ReplyLanguage
import com.example.aura.voice.VoiceLanguageDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLanguageDetectorTest {

    @Test
    fun detectsGujaratiHindiEnglishAndMixedSpeech() {
        val gu = VoiceLanguageDetector.detectLanguage("કેમ છો ઓરા")
        assertEquals(ReplyLanguage.GUJARATI, gu.replyLanguage)
        assertFalse(gu.isMixed)

        val guMixed = VoiceLanguageDetector.detectLanguage("YouTube chalu kar ne kaik music vagad")
        assertEquals(ReplyLanguage.GUJARATI, guMixed.replyLanguage)
        assertTrue(guMixed.isMixed)

        val guRoman = VoiceLanguageDetector.detectLanguage("kem chho, maru kaam thai gayu chhe")
        assertEquals(ReplyLanguage.GUJARATI, guRoman.replyLanguage)

        val hi = VoiceLanguageDetector.detectLanguage("नमस्ते ओरा कैसे हो")
        assertEquals(ReplyLanguage.HINDI, hi.replyLanguage)
        assertFalse(hi.isMixed)

        val hiMixed = VoiceLanguageDetector.detectLanguage("mujhe YouTube open karna hai")
        assertEquals(ReplyLanguage.HINDI, hiMixed.replyLanguage)
        assertTrue(hiMixed.isMixed)

        val en = VoiceLanguageDetector.detectLanguage("Hello Aura, what is the weather today")
        assertEquals(ReplyLanguage.ENGLISH, en.replyLanguage)
        assertFalse(en.isMixed)
    }

    @Test
    fun detectsStopAndBasCommandsImmediately() {
        val stopCommands = listOf(
            "Stop",
            "stop aura",
            "Bas",
            "bas kar",
            "bas karo",
            "ruko",
            "bandh karo",
            "બસ",
            "સ્ટોપ",
            "बस",
            "स्टॉप",
            "रुक जाओ"
        )
        stopCommands.forEach { cmd ->
            assertTrue("Expected '$cmd' to trigger stop", VoiceLanguageDetector.isStopCommand(cmd))
        }
    }

    @Test
    fun doesNotFalseTriggerStopOnNormalPhrases() {
        assertFalse(VoiceLanguageDetector.isStopCommand("Find the nearest bus stop"))
        assertFalse(VoiceLanguageDetector.isStopCommand("Play baseball highlights"))
        assertFalse(VoiceLanguageDetector.isStopCommand("Open YouTube and search music"))
    }

    @Test
    fun buildsSameLanguageEchoReplyAddressingParth() {
        val guReply = VoiceLanguageDetector.buildLocalEchoReply(
            "કેમ છો",
            VoiceLanguageDetector.detectLanguage("કેમ છો"),
            "Parth"
        )
        assertTrue(guReply.contains("પાર્થ"))

        val hiReply = VoiceLanguageDetector.buildLocalEchoReply(
            "नमस्ते",
            VoiceLanguageDetector.detectLanguage("नमस्ते"),
            "Parth"
        )
        assertTrue(hiReply.contains("पार्थ"))

        val enReply = VoiceLanguageDetector.buildLocalEchoReply(
            "Hello there",
            VoiceLanguageDetector.detectLanguage("Hello there"),
            "Parth"
        )
        assertTrue(enReply.contains("Parth"))
    }
}
