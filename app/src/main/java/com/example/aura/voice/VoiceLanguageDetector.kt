package com.example.aura.voice

import com.example.aura.data.ReplyLanguage

data class DetectedSpeechLanguage(
    val replyLanguage: ReplyLanguage,
    val label: String,
    val isMixed: Boolean
)

/**
 * Pure-Kotlin detector for Gujarati, Hindi, English, and mixed speech,
 * plus instant "Stop" / "Bas" interruption matching.
 */
object VoiceLanguageDetector {

    private val gujaratiWordTokens = setOf(
        "chhe", "che", "nathi", "karvu", "karo", "kholo", "chalu", "bandh",
        "kem", "chho", "cho", "shu", "su", "maru", "maro", "mari", "mara",
        "tame", "tamne", "tamaru", "tamaro", "tamari", "tamara", "aavo",
        "jao", "batavo", "mukho", "lakh", "bol", "bolo", "sambhlo", "samjayu",
        "ha", "na", "thik", "bas", "vagar", "vagad", "joiye", "joie", "kaik",
        "khabar", "mane", "haju", "pachi", "aaje", "kale", "bhejo", "banavo"
    )

    private val hindiWordTokens = setOf(
        "hai", "hain", "nahi", "nahin", "kya", "kaise", "kaisa", "kaisi",
        "mera", "meri", "mere", "aap", "aapka", "aapki", "mujhe", "hum",
        "tum", "karna", "kar", "karo", "khol", "kholo", "band", "batao",
        "suno", "samjha", "samjhe", "bhejo", "dhundho", "dekho", "chahiye",
        "thik", "theek", "bas", "ruko", "ruk", "abhi", "aaj", "kal", "kaam",
        "bolo", "haan", "achha", "accha", "banao", "chalao", "lagao"
    )

    private val englishWordTokens = setOf(
        "open", "close", "play", "search", "find", "send", "show", "tell",
        "what", "where", "when", "how", "why", "who", "please", "hello",
        "hey", "hi", "good", "morning", "night", "today", "tomorrow", "weather",
        "youtube", "chrome", "whatsapp", "google", "camera", "settings", "home",
        "back", "scroll", "swipe", "tap", "type", "music", "video", "photo",
        "call", "message", "note", "remind", "reminder", "test", "voice", "aura",
        "can", "you", "my", "the", "is", "are", "this", "that", "for", "and", "to"
    )

    private val stopPhrases = listOf(
        "stop aura", "aura stop", "bas aura", "aura bas", "stop it",
        "bas kar", "bas karo", "bandh kar", "bandh karo", "band kar", "band karo",
        "ruk jao", "ruk ja", "chup raho", "stop listening", "stop speaking",
        "સ્ટોપ", "બંધ કરો", "બંધ કર", "બસ કરો", "બસ કર", "બસ", "રોકો",
        "स्टॉप", "बंद करो", "बंद कर", "बस करो", "बस कर", "बस", "रुक जाओ", "रुको", "रोको"
    )

    private val stopTokenRegex = Regex(
        "(^|[^\\p{L}\\p{N}])(stop|bas|ruko|stopp)([^\\p{L}\\p{N}]|$)",
        RegexOption.IGNORE_CASE
    )

    fun isStopCommand(rawText: String): Boolean {
        val text = rawText.trim()
        if (text.isEmpty()) return false
        val lower = text.lowercase()
        if (stopPhrases.any { lower == it || lower.startsWith("$it ") || lower.endsWith(" $it") || lower.contains(it) }) {
            // Guard against matching short "બસ"/"बस" inside unrelated words
            val isDirectNative = listOf("સ્ટોપ", "બંધ", "રોકો", "स्टॉप", "बंद", "रुक", "रुको", "रोको").any { lower.contains(it) }
            if (isDirectNative) return true
            if (stopPhrases.any { !it.contains(" ") && it.length >= 4 && lower.contains(it) }) return true
            if (stopPhrases.any { it.contains(" ") && lower.contains(it) }) return true
        }
        val words = lower.split(Regex("[\\s,.!?;:।]+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return false
        if (words.size <= 3 && words.any { it == "stop" || it == "bas" || it == "ruko" || it == "બસ" || it == "बस" || it == "સ્ટોપ" || it == "स्टॉप" }) {
            // Avoid matching phrases like "bus stop"
            if (words.contains("bus") && words.contains("stop")) return false
            return true
        }
        return stopTokenRegex.containsMatchIn(lower) && words.size <= 2 && !(words.contains("bus") && words.contains("stop"))
    }

    fun detectLanguage(rawText: String): DetectedSpeechLanguage {
        val text = rawText.trim()
        if (text.isEmpty()) {
            return DetectedSpeechLanguage(ReplyLanguage.ENGLISH, "English", false)
        }

        val hasGujaratiScript = text.any { it in '\u0A80'..'\u0AFF' }
        val hasDevanagariScript = text.any { it in '\u0900'..'\u097F' }
        val hasLatinLetters = text.any { it in 'a'..'z' || it in 'A'..'Z' }

        if (hasGujaratiScript && hasLatinLetters) {
            return DetectedSpeechLanguage(ReplyLanguage.GUJARATI, "Gujarati + English", true)
        }
        if (hasGujaratiScript) {
            return DetectedSpeechLanguage(ReplyLanguage.GUJARATI, "Gujarati", false)
        }
        if (hasDevanagariScript && hasLatinLetters) {
            return DetectedSpeechLanguage(ReplyLanguage.HINDI, "Hindi + English", true)
        }
        if (hasDevanagariScript) {
            return DetectedSpeechLanguage(ReplyLanguage.HINDI, "Hindi", false)
        }

        val tokens = text.lowercase()
            .split(Regex("[^a-z]+"))
            .filter { it.isNotBlank() }

        var gujScore = 0
        var hinScore = 0
        var engScore = 0
        for (tok in tokens) {
            val isGuj = tok in gujaratiWordTokens
            val isHin = tok in hindiWordTokens
            val isEng = tok in englishWordTokens
            if (isGuj) gujScore += 2
            if (isHin) hinScore += 2
            if (isEng) engScore += 1
            // Distinctive suffixes strongly signal Gujarati vs Hindi
            if (tok.endsWith("chhe") || tok.endsWith("vu") || tok.endsWith("yu")) gujScore += 1
            if (tok == "hai" || tok == "hain" || tok == "hoon" || tok == "hun") hinScore += 2
        }

        val hasSharedGuj = tokens.any { it in setOf("chhe", "che", "nathi", "shu", "kem", "karvu", "tamne", "tamaru", "maru", "mane", "joiye", "samjayu") }
        val hasSharedHin = tokens.any { it in setOf("hai", "hain", "kya", "nahi", "mujhe", "mera", "aapka", "kaise", "hoon", "chahiye", "samjha") }

        return when {
            (gujScore > 0 && hasSharedGuj) || (gujScore > hinScore && gujScore >= 2) -> {
                val mixed = engScore > 0
                DetectedSpeechLanguage(
                    ReplyLanguage.GUJARATI,
                    if (mixed) "Gujarati + English" else "Gujarati",
                    mixed
                )
            }
            (hinScore > 0 && hasSharedHin) || (hinScore > gujScore && hinScore >= 2) -> {
                val mixed = engScore > 0
                DetectedSpeechLanguage(
                    ReplyLanguage.HINDI,
                    if (mixed) "Hindi + English" else "Hindi",
                    mixed
                )
            }
            else -> DetectedSpeechLanguage(ReplyLanguage.ENGLISH, "English", false)
        }
    }

    fun buildLocalEchoReply(
        heardText: String,
        detected: DetectedSpeechLanguage,
        ownerName: String
    ): String {
        val name = ownerName.trim().ifBlank { "Parth" }
        val clean = heardText.trim()
        return when (detected.replyLanguage) {
            ReplyLanguage.GUJARATI -> "પાર્થ, મેં સાંભળ્યું કે તમે કહ્યું: $clean".replace("પાર્થ", if (name.equals("Parth", true)) "પાર્થ" else name)
            ReplyLanguage.HINDI -> "पार्थ, मैंने सुना कि आपने कहा: $clean".replace("पार्थ", if (name.equals("Parth", true)) "पार्थ" else name)
            ReplyLanguage.ENGLISH -> "$name, I heard you say: $clean"
        }
    }

    fun buildStoppedReply(language: ReplyLanguage, ownerName: String): String {
        val name = ownerName.trim().ifBlank { "Parth" }
        return when (language) {
            ReplyLanguage.GUJARATI -> "ઠીક છે ${if (name.equals("Parth", true)) "પાર્થ" else name}, રોકાઈ ગઈ."
            ReplyLanguage.HINDI -> "ठीक है ${if (name.equals("Parth", true)) "पार्थ" else name}, रुक गई."
            ReplyLanguage.ENGLISH -> "Stopped, $name."
        }
    }
}
