package com.example.aura.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.auraDataStore: DataStore<Preferences> by preferencesDataStore(name = "aura_prefs")

enum class ReplyLanguage(val tag: String, val label: String) {
    ENGLISH("en-IN", "English"),
    GUJARATI("gu-IN", "Gujarati"),
    HINDI("hi-IN", "Hindi");

    fun wakeGreeting(ownerName: String): String {
        val name = ownerName.trim().ifBlank { "Parth" }
        return when (this) {
            ENGLISH -> "Yes $name, what do you need?"
            GUJARATI -> "Bolo $name, shu joiye? Shu karvu chhe?"
            HINDI -> "Bolo $name, kya chahiye? Kya karna hai?"
        }
    }

    fun taskAck(ownerName: String): String {
        val name = ownerName.trim().ifBlank { "Parth" }
        return when (this) {
            ENGLISH -> "On it, $name."
            GUJARATI -> "Ji $name, karu chhu."
            HINDI -> "Ji $name, kar raha hoon."
        }
    }

    companion object {
        fun fromTag(tag: String): ReplyLanguage {
            return entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: ENGLISH
        }
    }
}

// Keep alias clean if referenced elsewhere
typealias VoiceLocaleOption = ReplyLanguage

data class AuraSettingsState(
    val ownerName: String = "Parth",
    // Default is ALWAYS English; Gujarati/Hindi reply modes are OFF by default
    val replyLanguageTag: String = ReplyLanguage.ENGLISH.tag,
    val gujaratiReplyEnabled: Boolean = false,
    val hindiReplyEnabled: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeWordSensitivity: Float = 0.6f,
    val maxSessionMinutes: Int = 60,
    val autoSpeakResponses: Boolean = true,
    val requireMessageConfirmation: Boolean = true,
    val verifyAfterEveryStep: Boolean = true,
    val floatingBubbleEnabled: Boolean = false,
    val customBlockedPackages: Set<String> = emptySet(),
    val allowedAgentPackages: Set<String> = emptySet(),
    val darkThemeEnabled: Boolean = true,
    val accentId: String = "cosmic",
    val onboardingCompleted: Boolean = false
) {
    val activeReplyLanguage: ReplyLanguage
        get() = when {
            gujaratiReplyEnabled -> ReplyLanguage.GUJARATI
            hindiReplyEnabled -> ReplyLanguage.HINDI
            else -> ReplyLanguage.ENGLISH
        }

    // Legacy compatibility getter
    val voiceLocaleTag: String get() = activeReplyLanguage.tag
}

class AuraPreferences(private val context: Context) {
    private object Keys {
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val GUJARATI_REPLY = booleanPreferencesKey("gujarati_reply_enabled")
        val HINDI_REPLY = booleanPreferencesKey("hindi_reply_enabled")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_SENSITIVITY = floatPreferencesKey("wake_word_sensitivity")
        val MAX_SESSION_MINUTES = intPreferencesKey("max_session_minutes")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_responses")
        val REQUIRE_MSG_CONFIRM = booleanPreferencesKey("require_message_confirmation")
        val VERIFY_EVERY_STEP = booleanPreferencesKey("verify_after_every_step")
        val FLOATING_BUBBLE = booleanPreferencesKey("floating_bubble_enabled")
        val CUSTOM_BLOCKED_PACKAGES = stringSetPreferencesKey("custom_blocked_packages")
        val ALLOWED_AGENT_PACKAGES = stringSetPreferencesKey("allowed_agent_packages")
        val DARK_THEME = booleanPreferencesKey("dark_theme_enabled")
        val ACCENT_ID = stringPreferencesKey("accent_id")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    val settingsFlow: Flow<AuraSettingsState> = context.auraDataStore.data.map { prefs ->
        val gujOn = prefs[Keys.GUJARATI_REPLY] ?: false
        val hinOn = prefs[Keys.HINDI_REPLY] ?: false
        val activeTag = when {
            gujOn -> ReplyLanguage.GUJARATI.tag
            hinOn -> ReplyLanguage.HINDI.tag
            else -> ReplyLanguage.ENGLISH.tag
        }
        AuraSettingsState(
            ownerName = prefs[Keys.OWNER_NAME]?.takeIf { it.isNotBlank() } ?: "Parth",
            replyLanguageTag = activeTag,
            gujaratiReplyEnabled = gujOn,
            hindiReplyEnabled = hinOn,
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            wakeWordSensitivity = (prefs[Keys.WAKE_WORD_SENSITIVITY] ?: 0.6f).coerceIn(0.1f, 1.0f),
            maxSessionMinutes = (prefs[Keys.MAX_SESSION_MINUTES] ?: 60).coerceIn(5, 60),
            autoSpeakResponses = prefs[Keys.AUTO_SPEAK] ?: true,
            requireMessageConfirmation = prefs[Keys.REQUIRE_MSG_CONFIRM] ?: true,
            verifyAfterEveryStep = prefs[Keys.VERIFY_EVERY_STEP] ?: true,
            floatingBubbleEnabled = prefs[Keys.FLOATING_BUBBLE] ?: false,
            customBlockedPackages = prefs[Keys.CUSTOM_BLOCKED_PACKAGES] ?: emptySet(),
            allowedAgentPackages = prefs[Keys.ALLOWED_AGENT_PACKAGES] ?: emptySet(),
            darkThemeEnabled = prefs[Keys.DARK_THEME] ?: true,
            accentId = prefs[Keys.ACCENT_ID]?.takeIf { it.isNotBlank() } ?: "cosmic",
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false
        )
    }

    suspend fun setOwnerName(name: String) {
        context.auraDataStore.edit { it[Keys.OWNER_NAME] = name.trim().ifBlank { "Parth" } }
    }

    suspend fun setGujaratiReplyEnabled(enabled: Boolean) {
        context.auraDataStore.edit {
            it[Keys.GUJARATI_REPLY] = enabled
            if (enabled) it[Keys.HINDI_REPLY] = false
        }
    }

    suspend fun setHindiReplyEnabled(enabled: Boolean) {
        context.auraDataStore.edit {
            it[Keys.HINDI_REPLY] = enabled
            if (enabled) it[Keys.GUJARATI_REPLY] = false
        }
    }

    suspend fun setVoiceLocale(tag: String) {
        when (ReplyLanguage.fromTag(tag)) {
            ReplyLanguage.GUJARATI -> setGujaratiReplyEnabled(true)
            ReplyLanguage.HINDI -> setHindiReplyEnabled(true)
            ReplyLanguage.ENGLISH -> context.auraDataStore.edit {
                it[Keys.GUJARATI_REPLY] = false
                it[Keys.HINDI_REPLY] = false
            }
        }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setWakeWordSensitivity(sensitivity: Float) {
        context.auraDataStore.edit { it[Keys.WAKE_WORD_SENSITIVITY] = sensitivity.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setMaxSessionMinutes(minutes: Int) {
        context.auraDataStore.edit { it[Keys.MAX_SESSION_MINUTES] = minutes.coerceIn(5, 60) }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setRequireMessageConfirmation(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.REQUIRE_MSG_CONFIRM] = enabled }
    }

    suspend fun setVerifyAfterEveryStep(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.VERIFY_EVERY_STEP] = enabled }
    }

    suspend fun setFloatingBubbleEnabled(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.FLOATING_BUBBLE] = enabled }
    }

    suspend fun addCustomBlockedPackage(pkg: String) {
        val clean = pkg.trim().lowercase()
        if (clean.isEmpty()) return
        context.auraDataStore.edit { prefs ->
            val updated = (prefs[Keys.CUSTOM_BLOCKED_PACKAGES] ?: emptySet()) + clean
            prefs[Keys.CUSTOM_BLOCKED_PACKAGES] = updated
        }
    }

    suspend fun removeCustomBlockedPackage(pkg: String) {
        val clean = pkg.trim().lowercase()
        context.auraDataStore.edit { prefs ->
            val updated = (prefs[Keys.CUSTOM_BLOCKED_PACKAGES] ?: emptySet()) - clean
            prefs[Keys.CUSTOM_BLOCKED_PACKAGES] = updated
        }
    }

    suspend fun setAppAccessAllowed(pkg: String, allowed: Boolean) {
        val clean = pkg.trim().lowercase()
        if (clean.isEmpty()) return
        context.auraDataStore.edit { prefs ->
            val current = prefs[Keys.ALLOWED_AGENT_PACKAGES] ?: emptySet()
            prefs[Keys.ALLOWED_AGENT_PACKAGES] = if (allowed) current + clean else current - clean
            // Keep denylist consistent when user explicitly turns an app ON or OFF
            val blocked = prefs[Keys.CUSTOM_BLOCKED_PACKAGES] ?: emptySet()
            if (allowed) {
                prefs[Keys.CUSTOM_BLOCKED_PACKAGES] = blocked - clean
            }
        }
    }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAccentId(id: String) {
        context.auraDataStore.edit { it[Keys.ACCENT_ID] = id }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.auraDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }
}
