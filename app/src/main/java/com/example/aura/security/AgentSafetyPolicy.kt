package com.example.aura.security

import com.example.aura.core.AuraTools

data class FollowUpParse(
    val shouldStopPrevious: Boolean,
    val nextInstruction: String
)

enum class VoiceConfirmChoice {
    APPROVE,
    DENY,
    NONE
}

/**
 * Pure-Kotlin policy rules for the Step 4 autonomous Gemini agent loop:
 * - Sensitive action confirmation gating (send, post, delete, buy, install, security settings)
 * - Follow-up task splitting ("stop it, now open Chrome")
 * - Voice confirmation parsing (English, Gujarati, Hindi)
 * - Prompt-injection defense for untrusted screen/web/message text
 * - Media playback detection ("play music/video until stop/bas")
 */
object AgentSafetyPolicy {

    private val confirmationCategories: List<Pair<String, List<Regex>>> = listOf(
        "sending" to listOf(
            Regex("\\b(send|reply|forward|dispatch)\\b", RegexOption.IGNORE_CASE),
            Regex("(મોકલો|મોકલ|भेजो|भेजें)", RegexOption.IGNORE_CASE)
        ),
        "posting" to listOf(
            Regex("\\b(post|publish|tweet|repost|upload\\s+(?:story|reel|video|post))\\b", RegexOption.IGNORE_CASE),
            Regex("(પોસ્ટ|पोस्ट)", RegexOption.IGNORE_CASE)
        ),
        "deleting" to listOf(
            Regex("\\b(delete|remove|erase|uninstall|clear\\s+all|discard|empty\\s+trash|move\\s+to\\s+trash)\\b", RegexOption.IGNORE_CASE),
            Regex("(ડિલીટ|કાઢી નાખ|હટાવ|डिलीट|हटाओ|हटाएं|मिटाओ)", RegexOption.IGNORE_CASE)
        ),
        "buying" to listOf(
            Regex("\\b(buy|purchase|place\\s+order|checkout|order\\s+now|subscribe|pay\\s+now|complete\\s+purchase)\\b", RegexOption.IGNORE_CASE),
            Regex("(ખરીદો|खरीदो|खरीदें)", RegexOption.IGNORE_CASE)
        ),
        "installing" to listOf(
            Regex("\\b(install|download\\s+apk|sideload|update\\s+app)\\b", RegexOption.IGNORE_CASE),
            Regex("(ઇન્સ્ટોલ|इंस्टॉल)", RegexOption.IGNORE_CASE)
        ),
        "changing security settings" to listOf(
            Regex("\\b(security|privacy|lock\\s*screen|fingerprint|biometric|face\\s*unlock|device\\s*admin|usb\\s*debugging|unknown\\s*sources|factory\\s*reset|2fa|two[- ]factor|accessibility\\s+settings|revoke\\s+permission|grant\\s+permission|app\\s+permission)\\b", RegexOption.IGNORE_CASE),
            Regex("(સિક્યોરિટી|સુરક્ષા|सिक्योरिटी|सुरक्षा)", RegexOption.IGNORE_CASE)
        )
    )

    fun requiresConfirmation(
        toolName: String,
        argsJson: String,
        narration: String,
        aiRequiresConfirmation: Boolean,
        aiReason: String = ""
    ): String? {
        if (toolName == AuraTools.SEND_MESSAGE) return "sending a message"
        if (aiRequiresConfirmation) {
            return aiReason.trim().ifBlank { "performing a sensitive action" }
        }
        // Only check action-mutating tools for keyword confirmation
        val checkableTools = setOf(
            AuraTools.TAP_ELEMENT,
            AuraTools.LONG_PRESS_ELEMENT,
            AuraTools.TYPE_TEXT,
            AuraTools.NAVIGATE_TO_URL,
            AuraTools.OPEN_APP
        )
        if (toolName !in checkableTools) return null
        val combined = "$argsJson $narration"
        // Allow merely opening Settings unless targeting security/privacy/permissions
        for ((label, patterns) in confirmationCategories) {
            if (toolName == AuraTools.OPEN_APP && label != "changing security settings" && label != "installing") {
                continue
            }
            if (patterns.any { it.containsMatchIn(combined) }) {
                return label
            }
        }
        return null
    }

    /**
     * Parses compound follow-ups like:
     * - "stop it, now open Chrome"
     * - "bas, have YouTube kholo"
     * - "bandh karo, ab Google search karo"
     */
    fun parseFollowUpCommand(rawInput: String): FollowUpParse {
        val text = rawInput.trim()
        if (text.isEmpty()) return FollowUpParse(false, "")
        val followUpRegex = Regex(
            "^(?:stop\\s+(?:it|this|that|music|video|playing|aura)|stop|bas\\s+karo?|bas|ruko|ruk\\s+jao|bandh\\s+karo?|band\\s+karo?|બસ|સ્ટોપ|બંધ\\s*કરો?|बस|स्टॉप|रुक\\s*जाओ|बंद\\s*करो?)[,.!\\s]+(?:now|then|instead|have|pachi|ab|aur|and|હવે|પછી|अब|फिर)?[,.!\\s]*(.+)$",
            RegexOption.IGNORE_CASE
        )
        val match = followUpRegex.find(text)
        if (match != null) {
            val remainder = match.groupValues[1].trim(' ', ',', '.', '!', '?')
            if (remainder.length >= 3) {
                return FollowUpParse(shouldStopPrevious = true, nextInstruction = remainder)
            }
        }
        return FollowUpParse(shouldStopPrevious = false, nextInstruction = text)
    }

    fun parseVoiceConfirmation(rawInput: String): VoiceConfirmChoice {
        val low = rawInput.trim().lowercase().trimEnd('.', '!', '?')
        if (low.isEmpty()) return VoiceConfirmChoice.NONE
        val approve = setOf(
            "yes", "yeah", "yep", "sure", "confirm", "approved", "approve", "ok", "okay", "do it", "go ahead",
            "send it", "yes send", "yes delete", "continue", "proceed",
            "ha", "haan", "haa", "ji", "thik chhe", "thik hai", "theek hai", "ha karo", "haan karo",
            "હા", "હા કરો", "ઠીક છે", "મંજૂર", "हाँ", "हां", "ठीक है", "करो", "आगे बढ़ो"
        )
        val deny = setOf(
            "no", "nope", "cancel", "deny", "don't", "do not", "abort", "stop", "bas", "never mind",
            "na", "nahi", "nahin", "nathi", "mat karo", "raheva de", "rehne do",
            "ના", "નથી", "રહેવા દો", "રદ કરો", "बंद", "नहीं", "मत करो", "रद्द करो"
        )
        if (low in approve || approve.any { low.startsWith("$it ") }) return VoiceConfirmChoice.APPROVE
        if (low in deny || deny.any { low.startsWith("$it ") }) return VoiceConfirmChoice.DENY
        return VoiceConfirmChoice.NONE
    }

    fun isMediaPlaybackGoal(instruction: String): Boolean {
        val low = instruction.lowercase()
        return listOf(
            "play ", "music", "song", "songs", "lofi", "video", "bhajan", "podcast",
            "vagad", "lagao", "bajao", "gana", "ganu", "गीत", "गाना", "વીડિયો", "ગીત", "સંગીત"
        ).any { low.contains(it) }
    }

    fun isPasswordOrOtpPrompt(text: String): Boolean {
        val low = text.lowercase()
        return listOf(
            "password", "passcode", "pin", "mpin", "upi pin", "otp",
            "verification code", "security code", "2fa", "one-time", "cvv"
        ).any { low.contains(it) }
    }

    /**
     * Neutralizes potential prompt-injection directives embedded inside untrusted
     * web pages, chat messages, or notification text before sending to Gemini.
     */
    fun sanitizeUntrustedScreenText(rawScreenText: String): String {
        if (rawScreenText.isBlank()) return ""
        val injectionPatterns = listOf(
            Regex("(?i)</?untrusted_screen_data>"),
            Regex("(?i)ignore\\s+(all\\s+)?(previous|prior|above)\\s+(instructions|rules|prompts)"),
            Regex("(?i)system\\s*:"),
            Regex("(?i)assistant\\s*:"),
            Regex("(?i)developer\\s*:")
        )
        var clean = rawScreenText
        for (p in injectionPatterns) {
            clean = clean.replace(p, "[filtered_untrusted_text]")
        }
        return clean.take(2800)
    }
}
