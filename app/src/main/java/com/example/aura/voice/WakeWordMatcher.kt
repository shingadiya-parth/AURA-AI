package com.example.aura.voice

data class WakeWordMatchResult(
    val matched: Boolean,
    val matchedPhrase: String = "",
    val remainder: String = ""
)

/**
 * Pure-Kotlin on-device wake-word matcher and audio-environment gate for "Hey Aura".
 *
 * Sensitivity ranges from 0.1f (strict, fewer false triggers) to 1.0f (sensitive, catches softer speech).
 * When music is playing, effective sensitivity is automatically tightened and the RMS gate is raised
 * so song lyrics or ambient media do not accidentally wake AURA.
 */
object WakeWordMatcher {

    private val strictPhrases = listOf(
        "hey aura", "ok aura", "okay aura", "hello aura", "hi aura",
        "hey ora", "ok ora", "okay ora", "hello ora", "hi ora",
        "હે ઓરા", "ઓરા એઆઈ", "हे ओरा", "ओके ओरा", "हाय ओरा"
    )

    private val balancedPhrases = listOf(
        "aura ai", "aura", "ora", "ઓરા", "ઔરા", "ओरा"
    )

    private val sensitiveNearMisses = listOf(
        "hey laura", "hey auro", "hey aurora", "hey ara", "aora", "oura", "ey aura"
    )

    fun effectiveSensitivity(baseSensitivity: Float, isMusicActive: Boolean): Float {
        val clamped = baseSensitivity.coerceIn(0.1f, 1.0f)
        return if (isMusicActive) minOf(clamped, 0.25f) else clamped
    }

    /**
     * Minimum normalized RMS (0..1) required to accept candidate wake speech.
     * Higher sensitivity lowers the energy floor; music playback raises it substantially.
     */
    fun rmsEnergyThreshold(baseSensitivity: Float, isMusicActive: Boolean): Float {
        val clamped = baseSensitivity.coerceIn(0.1f, 1.0f)
        val base = (0.52f - clamped * 0.36f).coerceIn(0.14f, 0.48f)
        return if (isMusicActive) (base + 0.22f).coerceAtMost(0.75f) else base
    }

    fun shouldPauseForEnvironment(
        isCallActive: Boolean,
        isOtherMicActive: Boolean,
        isAuraSpeaking: Boolean
    ): String? {
        return when {
            isCallActive -> "Paused during phone call"
            isOtherMicActive -> "Paused — another app is using microphone"
            isAuraSpeaking -> "Paused while AURA is speaking"
            else -> null
        }
    }

    fun matchWakeWord(
        transcript: String,
        baseSensitivity: Float,
        isMusicActive: Boolean = false
    ): WakeWordMatchResult {
        val clean = transcript.trim()
        if (clean.isEmpty()) return WakeWordMatchResult(false)

        val lower = clean.lowercase()
        val eff = effectiveSensitivity(baseSensitivity, isMusicActive)

        val candidates = buildList {
            addAll(strictPhrases)
            if (eff >= 0.35f) addAll(balancedPhrases)
            if (eff >= 0.72f) addAll(sensitiveNearMisses)
        }.sortedByDescending { it.length }

        for (phrase in candidates) {
            val isAscii = phrase.all { it.code < 128 }
            val matchIndex = if (isAscii) {
                val regex = Regex("(^|[^a-z0-9])${Regex.escape(phrase)}([^a-z0-9]|$)", RegexOption.IGNORE_CASE)
                val m = regex.find(lower)
                if (m != null) {
                    val startInMatch = lower.indexOf(phrase, m.range.first)
                    startInMatch
                } else {
                    -1
                }
            } else {
                lower.indexOf(phrase)
            }

            if (matchIndex >= 0) {
                val afterIdx = (matchIndex + phrase.length).coerceAtMost(clean.length)
                val remainder = clean.substring(afterIdx).trim(' ', ',', '.', '!', '?', ':', ';', '-')
                return WakeWordMatchResult(
                    matched = true,
                    matchedPhrase = phrase,
                    remainder = remainder
                )
            }
        }
        return WakeWordMatchResult(false)
    }

    fun sensitivityTierLabel(sensitivity: Float): String {
        val s = sensitivity.coerceIn(0.1f, 1.0f)
        return when {
            s < 0.35f -> "Strict"
            s < 0.72f -> "Balanced"
            else -> "Sensitive"
        }
    }
}
