package com.example.aura.research

import com.example.aura.core.AuraTools
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ResearchRequest(
    val topic: String,
    val preferredApp: String = "Chrome"
)

/**
 * Pure-Kotlin safety, parsing, and formatting rules for Step 6 Research Mode.
 *
 * Guarantees:
 * - Hard step & time caps to control API usage
 * - Read-only browsing (never login, buy, post, download, install, send, or delete)
 * - CAPTCHA pause & safe popup/ad skipping
 * - Strict URL extraction (only observed links, never invented)
 */
object ResearchPolicy {

    const val MAX_RESEARCH_STEPS = 20
    const val MAX_RESEARCH_DURATION_MS = 180_000L // 3 minutes
    const val MIN_TARGET_SOURCES = 3
    const val MAX_TARGET_SOURCES = 5

    private val triggerRegex = Regex(
        "^(?:please\\s+)?(?:research|find\\s+out\\s+about|look\\s+up|check\\s+about|investigate|સંશોધન\\s+કરો|રિસર્ચ\\s+કરો|રિસર્ચ|વિશે\\s+જાણો|रिसर्च\\s+करो|रिसर्च|के\\s+बारे\\s+में\\s+पता\\s+करो|पता\\s+करो)\\s+(.+)$",
        RegexOption.IGNORE_CASE
    )

    private val appSuffixRegex = Regex(
        "\\s+(?:on|in|using|via|from)\\s+(chrome|pinterest|youtube|google|browser|reddit|medium|wikipedia|[a-z0-9 ]{2,18})$",
        RegexOption.IGNORE_CASE
    )

    fun parseResearchCommand(rawInput: String): ResearchRequest? {
        val text = rawInput.trim()
        if (text.isEmpty()) return null
        val m = triggerRegex.find(text) ?: return null
        var body = m.groupValues[1].trim(' ', ',', '.', '!', '?')
        if (body.length < 2) return null

        var preferredApp = "Chrome"
        val appMatch = appSuffixRegex.find(body)
        if (appMatch != null) {
            val candidateApp = appMatch.groupValues[1].trim()
            val cleanedTopic = body.substring(0, appMatch.range.first).trim(' ', ',', '.')
            if (cleanedTopic.length >= 2) {
                preferredApp = candidateApp.replaceFirstChar { it.uppercaseChar() }
                body = cleanedTopic
            }
        }
        return ResearchRequest(topic = body, preferredApp = preferredApp)
    }

    fun isCaptchaOrChallenge(screenText: String): Boolean {
        val low = screenText.lowercase()
        return listOf(
            "captcha", "recaptcha", "hcaptcha", "i'm not a robot", "i am not a robot",
            "verify you are human", "human verification", "security check",
            "checking your browser", "cloudflare", "enter the characters you see",
            "press and hold", "unusual traffic"
        ).any { low.contains(it) }
    }

    fun isPopupOrAd(screenText: String): Boolean {
        val low = screenText.lowercase()
        return listOf(
            "accept cookies", "cookie preferences", "manage cookies", "accept all cookies",
            "allow notifications", "turn on notifications", "skip ad", "close ad",
            "no thanks", "not now", "dismiss", "subscribe to our newsletter",
            "continue in app", "open in app"
        ).any { low.contains(it) }
    }

    /**
     * Blocks any non-read-only action during Research Mode:
     * no logging in, buying, posting, downloading, installing, deleting, or sending messages.
     */
    fun isForbiddenResearchAction(toolName: String, argsJson: String, narration: String): String? {
        if (toolName == AuraTools.SEND_MESSAGE) return "sending messages"
        if (toolName == AuraTools.TYPE_TEXT) {
            val combined = "$argsJson $narration".lowercase()
            if (listOf("password", "passcode", "login", "sign in", "otp", "pin", "email", "card", "cvv").any { combined.contains(it) }) {
                return "logging in or entering credentials"
            }
        }
        val combined = "$argsJson $narration".lowercase()
        val forbiddenCategories = listOf(
            "logging in" to Regex("\\b(log\\s*in|sign\\s*in|sign\\s*up|register|authenticate|create\\s+account)\\b"),
            "buying" to Regex("\\b(buy|purchase|add\\s+to\\s+cart|checkout|place\\s+order|subscribe|pay\\s+now)\\b"),
            "posting" to Regex("\\b(post|publish|comment|reply|upload|tweet|repost|like|follow|save\\s+pin)\\b"),
            "downloading or installing" to Regex("\\b(download|install|apk|uninstall|update\\s+app)\\b"),
            "deleting" to Regex("\\b(delete|remove|erase|trash)\\b")
        )
        val mutatingTools = setOf(
            AuraTools.TAP_ELEMENT,
            AuraTools.LONG_PRESS_ELEMENT,
            AuraTools.TYPE_TEXT,
            AuraTools.NAVIGATE_TO_URL
        )
        if (toolName in mutatingTools) {
            for ((reason, regex) in forbiddenCategories) {
                if (regex.containsMatchIn(combined)) {
                    return reason
                }
            }
        }
        return null
    }

    private val urlRegex = Regex("https?://[A-Za-z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]+")

    fun extractUrlsFromText(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return urlRegex.findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ')', ']', '"', '\'') }
            .filter { it.length <= 240 }
            .distinct()
            .toList()
    }

    fun formatSavedReport(
        topic: String,
        preferredApp: String,
        sourcesCheckedCount: Int,
        keyPoints: List<String>,
        unverifiedOrDisagreements: List<String>,
        observedUrls: List<String>,
        timestampMs: Long = System.currentTimeMillis()
    ): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestampMs))
        return buildString {
            appendLine("Date: $dateStr")
            appendLine("App searched: $preferredApp • Sources read: $sourcesCheckedCount")
            appendLine()
            appendLine("KEY POINTS:")
            if (keyPoints.isEmpty()) {
                appendLine("• No verified key points could be extracted.")
            } else {
                keyPoints.forEach { appendLine("• ${it.trim()}") }
            }
            if (unverifiedOrDisagreements.isNotEmpty()) {
                appendLine()
                appendLine("UNVERIFIED / DISAGREEMENTS:")
                unverifiedOrDisagreements.forEach { appendLine("• ${it.trim()}") }
            }
            appendLine()
            appendLine("SOURCE LINKS:")
            if (observedUrls.isEmpty()) {
                appendLine("• No direct web URLs were visible on screen.")
            } else {
                observedUrls.distinct().forEach { appendLine("• $it") }
            }
        }.trim()
    }
}
