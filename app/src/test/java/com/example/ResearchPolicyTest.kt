package com.example

import com.example.aura.core.AuraTools
import com.example.aura.research.ResearchPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResearchPolicyTest {

    @Test
    fun parsesResearchAndFindOutCommands() {
        val r1 = ResearchPolicy.parseResearchCommand("research best Android phones 2026")
        assertNotNull(r1)
        assertEquals("best Android phones 2026", r1!!.topic)
        assertEquals("Chrome", r1.preferredApp)

        val r2 = ResearchPolicy.parseResearchCommand("find out about minimal dark UI on Pinterest")
        assertNotNull(r2)
        assertEquals("minimal dark UI", r2!!.topic)
        assertEquals("Pinterest", r2.preferredApp)

        val r3 = ResearchPolicy.parseResearchCommand("રિસર્ચ કરો Kotlin Compose tips")
        assertNotNull(r3)
        assertTrue(r3!!.topic.contains("Kotlin"))

        val r4 = ResearchPolicy.parseResearchCommand("रिसर्च करो AI phones in Chrome")
        assertNotNull(r4)
        assertEquals("Chrome", r4!!.preferredApp)

        assertNull(ResearchPolicy.parseResearchCommand("open YouTube"))
    }

    @Test
    fun detectsCaptchasAndPopups() {
        assertTrue(ResearchPolicy.isCaptchaOrChallenge("Please verify you are human - reCAPTCHA"))
        assertTrue(ResearchPolicy.isCaptchaOrChallenge("Checking your browser (Cloudflare)"))
        assertFalse(ResearchPolicy.isCaptchaOrChallenge("Top 10 Jetpack Compose tutorials"))

        assertTrue(ResearchPolicy.isPopupOrAd("Accept cookies to continue reading"))
        assertTrue(ResearchPolicy.isPopupOrAd("Skip ad in 3s"))
        assertFalse(ResearchPolicy.isPopupOrAd("Battery life benchmark results"))
    }

    @Test
    fun blocksForbiddenActionsDuringResearch() {
        assertNotNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.SEND_MESSAGE, "{}", "Send email"))
        assertNotNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.TAP_ELEMENT, """{"query":"Sign in"}""", "Tap login"))
        assertNotNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.TAP_ELEMENT, """{"query":"Buy now"}""", "Buy product"))
        assertNotNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.TAP_ELEMENT, """{"query":"Download PDF"}""", "Download file"))
        assertNotNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.TAP_ELEMENT, """{"query":"Install"}""", "Install app"))
        assertNotNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.TAP_ELEMENT, """{"query":"Post comment"}""", "Post reply"))
        assertNotNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.TAP_ELEMENT, """{"query":"Delete"}""", "Delete item"))
        assertNotNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.TYPE_TEXT, """{"text":"mysecret","target":"password"}""", "Type password"))

        assertNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.SCROLL_SCREEN, """{"direction":"down"}""", "Scroll down"))
        assertNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.PRESS_BACK, "{}", "Back to results"))
        assertNull(ResearchPolicy.isForbiddenResearchAction(AuraTools.TAP_ELEMENT, """{"query":"Read article"}""", "Open search result"))
    }

    @Test
    fun extractsOnlyObservedUrlsAndFormatsReport() {
        val text = "Compare https://developer.android.com/compose, and http://example.com/guide."
        val urls = ResearchPolicy.extractUrlsFromText(text)
        assertEquals(listOf("https://developer.android.com/compose", "http://example.com/guide"), urls)

        val formatted = ResearchPolicy.formatSavedReport(
            topic = "Jetpack Compose",
            preferredApp = "Chrome",
            sourcesCheckedCount = 3,
            keyPoints = listOf("Declarative UI toolkit for Android"),
            unverifiedOrDisagreements = listOf("Exact release date varied across two blogs"),
            observedUrls = urls,
            timestampMs = 1767000000000L
        )
        assertTrue(formatted.contains("Date:"))
        assertTrue(formatted.contains("Sources read: 3"))
        assertTrue(formatted.contains("KEY POINTS:"))
        assertTrue(formatted.contains("UNVERIFIED / DISAGREEMENTS:"))
        assertTrue(formatted.contains("SOURCE LINKS:"))
        assertTrue(formatted.contains("https://developer.android.com/compose"))
    }
}
