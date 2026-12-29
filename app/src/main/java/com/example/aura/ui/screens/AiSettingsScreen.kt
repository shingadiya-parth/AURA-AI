package com.example.aura.ui.screens

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as LucideR
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.aura.voice.IndianVoiceStatus
import com.example.aura.data.AuraSettingsState
import com.example.aura.ui.components.AuraAmbientBackground
import com.example.aura.ui.components.AuraCard
import com.example.aura.ui.components.AuraSectionHeader
import com.example.aura.ui.components.AuraSwitch
import com.example.aura.ui.components.JarvisHudButton
import com.example.aura.ui.components.JarvisPrimaryButton
import com.example.aura.ui.components.StatusPill
import com.example.ui.theme.AuraAccent
import com.example.ui.theme.AuraThemeTokens

@Composable
fun AiSettingsScreen(
    settings: AuraSettingsState,
    isWakeListening: Boolean,
    wakeStatusText: String = "Off — no audio captured",
    indianVoiceStatus: IndianVoiceStatus,
    hasEncryptedApiKey: Boolean,
    maskedApiKey: String,
    onRefreshVoices: () -> Unit,
    onTestVoice: (String) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onSetOwnerName: (String) -> Unit,
    onSetGujaratiReply: (Boolean) -> Unit,
    onSetHindiReply: (Boolean) -> Unit,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetAccentId: (String) -> Unit,
    onToggleWakeWord: () -> Unit,
    onSetWakeSensitivity: (Float) -> Unit = {},
    onSetMaxDuration: (Int) -> Unit,
    onSetAutoSpeak: (Boolean) -> Unit,
    onSetRequireMsgConfirm: (Boolean) -> Unit,
    onSetVerifyEveryStep: (Boolean) -> Unit,
    onScheduleTask: (String, Long) -> Unit,
    onClearHistory: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSecurity: () -> Unit,
    onReplayOnboarding: () -> Unit
) {
    val aura = AuraThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var ownerDraft by remember(settings.ownerName) { mutableStateOf(settings.ownerName) }
    var apiKeyDraft by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var scheduleInstruction by remember { mutableStateOf("") }
    var delayMinutes by remember { mutableStateOf("15") }

    // Re-check installed Gujarati & Hindi TTS voices whenever returning from system voice installer
    DisposableEffect(lifecycleOwner) {
        onRefreshVoices()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefreshVoices()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val hasGujaratiVoice = if (indianVoiceStatus.isTtsReady) indianVoiceStatus.hasGujarati else null
    val hasHindiVoice = if (indianVoiceStatus.isTtsReady) indianVoiceStatus.hasHindi else null

    AuraAmbientBackground(showNebulaImage = false) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = aura.textPrimary
                    )
                    Text(
                        text = "Appearance, voices, safety, and permissions",
                        style = MaterialTheme.typography.bodySmall,
                        color = aura.textSecondary
                    )
                }
            }

            // APPEARANCE: Dark / Light + 4 Accent Color Choices
            item { AuraSectionHeader("Appearance") }
            item {
                AuraCard {
                    SettingSwitchRow(
                        title = "Dark theme",
                        subtitle = if (settings.darkThemeEnabled) "Midnight glass mode (#0B0B14)" else "Clean daylight mode",
                        checked = settings.darkThemeEnabled,
                        onCheckedChange = onSetDarkTheme,
                        switchTag = "settings_dark_theme_switch"
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Accent palette",
                        style = MaterialTheme.typography.titleSmall,
                        color = aura.textPrimary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AuraAccent.entries.forEach { preset ->
                            val selected = settings.accentId.equals(preset.id, ignoreCase = true)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSetAccentId(preset.id) }
                                    .padding(vertical = 6.dp)
                                    .testTag("accent_choice_${preset.id}"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(preset.start, preset.end)))
                                        .then(
                                            if (selected) Modifier.border(2.5.dp, aura.textPrimary, CircleShape)
                                            else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            painter = painterResource(LucideR.drawable.lucide_ic_check),
                                            contentDescription = "${preset.label} selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) aura.textPrimary else aura.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            // VOICE & WAKE
            item { AuraSectionHeader("Voice & Language") }
            item {
                AuraCard {
                    SettingSwitchRow(
                        title = "Wake on \"Hey Aura\"",
                        subtitle = if (isWakeListening) wakeStatusText else "On-device only — no audio sent until wake word is heard.",
                        checked = isWakeListening,
                        onCheckedChange = { wantOn ->
                            if (wantOn != isWakeListening) onToggleWakeWord()
                        },
                        switchTag = "settings_wake_switch"
                    )
                    Spacer(Modifier.height(10.dp))
                    val sensPercent = (settings.wakeWordSensitivity * 100).toInt()
                    val sensTier = com.example.aura.voice.WakeWordMatcher.sensitivityTierLabel(settings.wakeWordSensitivity)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Wake sensitivity: $sensPercent%",
                            style = MaterialTheme.typography.titleSmall,
                            color = aura.textPrimary
                        )
                        StatusPill(
                            label = sensTier.uppercase(),
                            color = aura.accentEnd,
                            containerColor = aura.accentEnd.copy(alpha = 0.14f)
                        )
                    }
                    Slider(
                        value = settings.wakeWordSensitivity,
                        onValueChange = { onSetWakeSensitivity(it.coerceIn(0.1f, 1.0f)) },
                        valueRange = 0.1f..1.0f,
                        steps = 8,
                        colors = SliderDefaults.colors(
                            thumbColor = aura.accentEnd,
                            activeTrackColor = aura.accentStart,
                            inactiveTrackColor = aura.cardHighest
                        ),
                        modifier = Modifier.testTag("settings_wake_sensitivity_slider")
                    )
                    Text(
                        text = "Lower = fewer false wakes near TV/music. Higher = catches softer voice.",
                        style = MaterialTheme.typography.labelSmall,
                        color = aura.textMuted
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = ownerDraft,
                        onValueChange = {
                            ownerDraft = it
                            onSetOwnerName(it)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_owner_name_input"),
                        label = { Text("Your name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = aura.accentEnd,
                            unfocusedBorderColor = aura.border,
                            focusedTextColor = aura.textPrimary,
                            unfocusedTextColor = aura.textPrimary
                        )
                    )
                    Spacer(Modifier.height(14.dp))
                    SettingSwitchRow(
                        title = "Reply in Gujarati",
                        subtitle = "Off by default. Always understands Gujarati speech.",
                        checked = settings.gujaratiReplyEnabled,
                        onCheckedChange = onSetGujaratiReply,
                        switchTag = "settings_gujarati_reply_switch"
                    )
                    Spacer(Modifier.height(12.dp))
                    SettingSwitchRow(
                        title = "Reply in Hindi",
                        subtitle = "Off by default. Always understands Hindi speech.",
                        checked = settings.hindiReplyEnabled,
                        onCheckedChange = onSetHindiReply,
                        switchTag = "settings_hindi_reply_switch"
                    )
                    Spacer(Modifier.height(12.dp))
                    SettingSwitchRow(
                        title = "Auto-speak replies (TTS)",
                        subtitle = "Read greetings and verified task results aloud.",
                        checked = settings.autoSpeakResponses,
                        onCheckedChange = onSetAutoSpeak
                    )
                    Spacer(Modifier.height(14.dp))
                    // Installed Indian Voices Helper
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = aura.cardElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(painterResource(LucideR.drawable.lucide_ic_volume_2), contentDescription = null, tint = aura.accentEnd, modifier = Modifier.size(18.dp))
                                Text("Installed Indian Voices", style = MaterialTheme.typography.titleSmall, color = aura.textPrimary, modifier = Modifier.weight(1f))
                                Surface(
                                    onClick = onRefreshVoices,
                                    shape = RoundedCornerShape(50.dp),
                                    color = aura.glass,
                                    modifier = Modifier.testTag("settings_refresh_voices_button")
                                ) {
                                    Text(
                                        text = "Recheck",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = aura.accentEnd,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(
                                    label = "GUJARATI: ${when (hasGujaratiVoice) { true -> "READY"; false -> "MISSING"; null -> "CHECK" }}",
                                    color = if (hasGujaratiVoice == true) aura.success else aura.warning,
                                    containerColor = if (hasGujaratiVoice == true) aura.successContainer else aura.warningContainer
                                )
                                StatusPill(
                                    label = "HINDI: ${when (hasHindiVoice) { true -> "READY"; false -> "MISSING"; null -> "CHECK" }}",
                                    color = if (hasHindiVoice == true) aura.success else aura.warning,
                                    containerColor = if (hasHindiVoice == true) aura.successContainer else aura.warningContainer
                                )
                            }
                            if (indianVoiceStatus.missingRequired) {
                                Text(
                                    text = "Missing Indian voice pack. Tap Install Voices -> Google Speech Services -> Gujarati / Hindi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = aura.warning
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = {
                                        val started = runCatching {
                                            context.startActivity(
                                                Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }.isSuccess
                                        if (!started) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent("com.android.settings.TTS_SETTINGS").apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("settings_install_voices_button"),
                                    shape = RoundedCornerShape(50.dp),
                                    color = aura.accentStart.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "Install Voices",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = aura.accentEnd,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                                Surface(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent("com.android.settings.TTS_SETTINGS").apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(50.dp),
                                    color = aura.glass,
                                    border = BorderStroke(1.dp, aura.border)
                                ) {
                                    Text(
                                        text = "TTS Settings",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = aura.textPrimary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = { onTestVoice("gu-IN") },
                                    modifier = Modifier.testTag("settings_test_gu_voice"),
                                    shape = RoundedCornerShape(50.dp),
                                    color = aura.glass,
                                    border = BorderStroke(1.dp, aura.border)
                                ) {
                                    Text(
                                        text = "Test Gujarati",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = aura.textSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                                Surface(
                                    onClick = { onTestVoice("hi-IN") },
                                    modifier = Modifier.testTag("settings_test_hi_voice"),
                                    shape = RoundedCornerShape(50.dp),
                                    color = aura.glass,
                                    border = BorderStroke(1.dp, aura.border)
                                ) {
                                    Text(
                                        text = "Test Hindi",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = aura.textSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // AGENT & SAFETY
            item { AuraSectionHeader("Safety & Setup") }
            item {
                AuraCard {
                    SettingSwitchRow(
                        title = "Confirm critical actions",
                        subtitle = "Ask before sending, posting, deleting, or buying.",
                        checked = settings.requireMessageConfirmation,
                        onCheckedChange = onSetRequireMsgConfirm
                    )
                    Spacer(Modifier.height(12.dp))
                    SettingSwitchRow(
                        title = "Verify screen after actions",
                        subtitle = "Check visible UI before declaring any step done.",
                        checked = settings.verifyAfterEveryStep,
                        onCheckedChange = onSetVerifyEveryStep
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Max mission duration: ${settings.maxSessionMinutes} min",
                        style = MaterialTheme.typography.titleSmall,
                        color = aura.textPrimary
                    )
                    Slider(
                        value = settings.maxSessionMinutes.toFloat(),
                        onValueChange = { onSetMaxDuration(it.toInt()) },
                        valueRange = 5f..60f,
                        steps = 10,
                        colors = SliderDefaults.colors(
                            thumbColor = aura.accentEnd,
                            activeTrackColor = aura.accentStart,
                            inactiveTrackColor = aura.cardHighest
                        ),
                        modifier = Modifier.testTag("settings_duration_slider")
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsLinkRow(
                        iconRes = LucideR.drawable.lucide_ic_smartphone,
                        tint = aura.accentEnd,
                        title = "Guided Permissions",
                        subtitle = "Accessibility, Mic, Overlay, Notifications, Battery",
                        onClick = onOpenPermissions
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsLinkRow(
                        iconRes = LucideR.drawable.lucide_ic_shield_check,
                        tint = aura.success,
                        title = "Privacy & Financial Shield",
                        subtitle = "Permanent banking/UPI lock & self-test",
                        onClick = onOpenSecurity
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsLinkRow(
                        iconRes = LucideR.drawable.lucide_ic_sparkles,
                        tint = aura.accentPink,
                        title = "Replay Onboarding",
                        subtitle = "View the welcome walkthrough again",
                        onClick = onReplayOnboarding
                    )
                }
            }

            // AI ENGINE / ENCRYPTED API KEY
            item {
                AuraCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_key_round), contentDescription = null, tint = aura.accentStart, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Gemini AI Engine", style = MaterialTheme.typography.titleMedium, color = aura.textPrimary)
                            Text(
                                if (hasEncryptedApiKey) "Custom key encrypted ($maskedApiKey)"
                                else "Firebase AI Logic + App Check active",
                                style = MaterialTheme.typography.bodySmall,
                                color = aura.textSecondary
                            )
                        }
                        StatusPill(
                            label = if (hasEncryptedApiKey) "KEY SAVED" else "ACTIVE",
                            color = aura.success,
                            containerColor = aura.successContainer
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_api_key_input"),
                        label = { Text("Optional Gemini API key") },
                        placeholder = { Text(if (hasEncryptedApiKey) maskedApiKey else "Paste key to store encrypted") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showApiKey = !showApiKey },
                                modifier = Modifier.testTag("settings_api_key_toggle_visibility")
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (showApiKey) LucideR.drawable.lucide_ic_eye_off
                                        else LucideR.drawable.lucide_ic_eye
                                    ),
                                    contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                                    tint = aura.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = aura.accentEnd,
                            unfocusedBorderColor = aura.border,
                            focusedTextColor = aura.textPrimary,
                            unfocusedTextColor = aura.textPrimary
                        )
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        JarvisPrimaryButton(
                            text = "Save Key",
                            iconRes = LucideR.drawable.lucide_ic_lock,
                            onClick = {
                                if (apiKeyDraft.isNotBlank()) {
                                    onSaveApiKey(apiKeyDraft)
                                    apiKeyDraft = ""
                                    showApiKey = false
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_save_api_key_button")
                        )
                        if (hasEncryptedApiKey) {
                            JarvisHudButton(
                                text = "Clear",
                                onClick = {
                                    apiKeyDraft = ""
                                    onClearApiKey()
                                },
                                accent = aura.error,
                                modifier = Modifier
                                    .weight(0.7f)
                                    .testTag("settings_clear_api_key_button")
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Encrypted with Android Keystore (AES-256-GCM). Never hardcoded or logged. When empty, built-in Firebase AI Logic handles Gemini automatically.",
                        style = MaterialTheme.typography.labelSmall,
                        color = aura.textMuted
                    )
                }
            }

            // SCHEDULED TASK
            item {
                AuraCard {
                    Text("Schedule Task", style = MaterialTheme.typography.titleMedium, color = aura.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = scheduleInstruction,
                        onValueChange = { scheduleInstruction = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Instruction") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = delayMinutes,
                        onValueChange = { delayMinutes = it.filter { ch -> ch.isDigit() } },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Delay (minutes)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    JarvisPrimaryButton(
                        text = "Schedule Task",
                        iconRes = LucideR.drawable.lucide_ic_clock,
                        onClick = {
                            val d = delayMinutes.toLongOrNull() ?: 15L
                            if (scheduleInstruction.isNotBlank()) {
                                onScheduleTask(scheduleInstruction.trim(), d)
                                scheduleInstruction = ""
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_schedule_button")
                    )
                }
            }

            item {
                JarvisHudButton(
                    text = "Clear Activity History & Notes",
                    onClick = onClearHistory,
                    accent = aura.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_clear_history_button")
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String? = null
) {
    val aura = AuraThemeTokens.colors
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = aura.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = aura.textSecondary)
        }
        AuraSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTag != null) Modifier.testTag(switchTag) else Modifier
        )
    }
}

@Composable
private fun SettingsLinkRow(
    iconRes: Int,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val aura = AuraThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = aura.cardElevated
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(iconRes), contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = aura.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = aura.textSecondary)
            }
            Icon(
                painterResource(LucideR.drawable.lucide_ic_chevron_right),
                contentDescription = null,
                tint = aura.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
