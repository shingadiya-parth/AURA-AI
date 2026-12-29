package com.example.aura.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as LucideR
import com.example.aura.core.PermissionItem
import com.example.aura.core.TaskStatus
import com.example.aura.data.AgentTaskEntity
import com.example.aura.data.ReplyLanguage
import com.example.aura.ui.AuraRoutes
import com.example.aura.ui.components.AuraAmbientBackground
import com.example.aura.ui.components.AuraCard
import com.example.aura.ui.components.AuraHeroOrb
import com.example.aura.ui.components.AuraOrbState
import com.example.aura.ui.components.JarvisHudButton
import com.example.aura.ui.components.QuickActionTile
import com.example.aura.ui.components.StatusPill
import com.example.aura.ui.components.taskStatusColors
import com.example.ui.theme.AuraThemeTokens
import com.example.ui.theme.fontFamilyForText

@Composable
fun HomeDashboardScreen(
    ownerName: String,
    activeReplyLanguage: ReplyLanguage,
    activeTask: AgentTaskEntity?,
    latestTask: AgentTaskEntity?,
    permissions: List<PermissionItem>,
    isFloatingRunning: Boolean,
    isWakeListening: Boolean,
    isVoiceListening: Boolean,
    isVoiceSpeaking: Boolean,
    voiceOrbState: AuraOrbState,
    detectedLanguageLabel: String,
    rmsLevel: Float,
    liveTranscript: String,
    isAccessibilityConnected: Boolean,
    onOrbTap: () -> Unit,
    onGeminiAudioTap: () -> Unit,
    onStopVoice: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleFloating: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onOpenTask: (Long) -> Unit
) {
    val aura = AuraThemeTokens.colors
    var missionText by remember { mutableStateOf("") }
    var previewOrbState by remember { mutableStateOf<AuraOrbState?>(null) }
    val featuredTask = activeTask ?: latestTask
    val grantedCount = permissions.count { it.isGranted }

    // Derive live orb state from real voice/task signals; allow optional preview only when idle
    val activeStatus = activeTask?.let { runCatching { TaskStatus.valueOf(it.status) }.getOrNull() }
    val liveOrbState = when {
        isVoiceListening || voiceOrbState == AuraOrbState.LISTENING -> AuraOrbState.LISTENING
        voiceOrbState == AuraOrbState.THINKING -> AuraOrbState.THINKING
        voiceOrbState == AuraOrbState.DONE -> AuraOrbState.DONE
        activeStatus == TaskStatus.RUNNING || activeStatus == TaskStatus.PLANNING || activeStatus == TaskStatus.RECOVERING -> AuraOrbState.THINKING
        activeStatus == TaskStatus.COMPLETED -> AuraOrbState.DONE
        else -> previewOrbState ?: AuraOrbState.IDLE
    }

    AuraAmbientBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Premium Greeting Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hi, ${ownerName.ifBlank { "Parth" }}",
                            style = MaterialTheme.typography.headlineLarge,
                            color = aura.textPrimary
                        )
                        Text(
                            text = "AURA is ready • ${activeReplyLanguage.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = aura.textSecondary
                        )
                    }
                    Surface(
                        onClick = { onNavigate(AuraRoutes.SECURITY) },
                        modifier = Modifier.testTag("home_security_button"),
                        shape = CircleShape,
                        color = aura.glass,
                        border = BorderStroke(1.dp, aura.border)
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_shield_check),
                                contentDescription = "Safety Shield",
                                tint = aura.success,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        onClick = { onNavigate(AuraRoutes.PERMISSIONS) },
                        modifier = Modifier.testTag("home_permissions_button"),
                        shape = CircleShape,
                        color = aura.glass,
                        border = BorderStroke(1.dp, aura.border)
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_zap),
                                contentDescription = "Setup $grantedCount of ${permissions.size} ready",
                                tint = aura.accentEnd,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Status Chips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = if (isWakeListening) "WAKE ON" else "READY",
                        color = if (isWakeListening) aura.accentPink else aura.accentEnd,
                        containerColor = (if (isWakeListening) aura.accentPink else aura.accentEnd).copy(alpha = if (aura.isDark) 0.16f else 0.12f)
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill(
                        label = if (isAccessibilityConnected) "CONTROL READY" else "SHIELD LOCKED",
                        color = aura.success,
                        containerColor = aura.successContainer
                    )
                }
            }

            // Hero 4-State Animated AURA Orb
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AuraHeroOrb(
                        state = liveOrbState,
                        rmsLevel = rmsLevel,
                        size = 228.dp,
                        onClick = {
                            if (isVoiceListening || voiceOrbState == AuraOrbState.THINKING || isVoiceSpeaking) {
                                onStopVoice()
                            } else {
                                previewOrbState = null
                                onOrbTap()
                            }
                        },
                        modifier = Modifier.testTag("jarvis_reactor_orb")
                    )
                    Spacer(Modifier.height(10.dp))
                    // Compact 4-state preview selector chips (Idle / Listening / Thinking / Done)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AuraOrbState.entries.forEach { stateOption ->
                            val selected = liveOrbState == stateOption
                            Surface(
                                onClick = {
                                    previewOrbState = if (stateOption == AuraOrbState.IDLE) null else stateOption
                                },
                                shape = RoundedCornerShape(50.dp),
                                color = if (selected) aura.accentStart.copy(alpha = if (aura.isDark) 0.25f else 0.16f) else aura.glass,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) aura.accentEnd else aura.border
                                )
                            ) {
                                Text(
                                    text = stateOption.label.lowercase().replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) (if (aura.isDark) Color.White else aura.accentStart) else aura.textSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Live Subtitle / Voice Transcript Glass Card
            item {
                val subtitleText = when {
                    liveTranscript.isNotBlank() -> liveTranscript
                    isVoiceListening -> "Listening... Speak Gujarati, Hindi, or English."
                    liveOrbState == AuraOrbState.THINKING -> "Understanding your speech..."
                    liveOrbState == AuraOrbState.DONE -> "Done! Tap mic to speak again."
                    else -> "Tap the mic or orb — speak Gujarati, Hindi, or English to control apps."
                }
                AuraCard(padding = 14.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (detectedLanguageLabel.isNotBlank() || liveOrbState != AuraOrbState.IDLE || isVoiceSpeaking) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(
                                    label = if (isVoiceSpeaking) "SPEAKING" else liveOrbState.label,
                                    color = when {
                                        isVoiceListening || isVoiceSpeaking -> aura.accentPink
                                        liveOrbState == AuraOrbState.THINKING -> aura.accentStart
                                        liveOrbState == AuraOrbState.DONE -> aura.success
                                        else -> aura.accentEnd
                                    },
                                    containerColor = aura.cardElevated
                                )
                                if (detectedLanguageLabel.isNotBlank()) {
                                    StatusPill(
                                        label = detectedLanguageLabel.uppercase(),
                                        color = aura.accentEnd,
                                        containerColor = aura.accentEnd.copy(alpha = 0.14f)
                                    )
                                }
                            }
                        }
                        AnimatedContent(
                            targetState = subtitleText,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "home_subtitle"
                        ) { txt ->
                            Text(
                                text = txt,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = fontFamilyForText(txt)
                                ),
                                color = if (isVoiceListening || isVoiceSpeaking || liveOrbState == AuraOrbState.DONE || liveOrbState == AuraOrbState.THINKING) aura.textPrimary else aura.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = onGeminiAudioTap,
                                modifier = Modifier.testTag("home_gemini_audio_button"),
                                shape = RoundedCornerShape(50.dp),
                                color = aura.accentStart.copy(alpha = if (aura.isDark) 0.18f else 0.12f),
                                border = BorderStroke(1.dp, aura.accentStart.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(LucideR.drawable.lucide_ic_audio_lines),
                                        contentDescription = null,
                                        tint = aura.accentEnd,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Gemini Audio",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = aura.textPrimary
                                    )
                                }
                            }
                            if (isVoiceListening || isVoiceSpeaking || liveOrbState == AuraOrbState.THINKING) {
                                Surface(
                                    onClick = onStopVoice,
                                    modifier = Modifier.testTag("home_stop_voice_button"),
                                    shape = RoundedCornerShape(50.dp),
                                    color = aura.errorContainer,
                                    border = BorderStroke(1.dp, aura.error.copy(alpha = 0.5f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(LucideR.drawable.lucide_ic_square),
                                            contentDescription = "Stop",
                                            tint = aura.error,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Stop / Bas",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = aura.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Dual Pill Controls: Wake "Aura" & Floating Orb
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JarvisHudButton(
                        text = if (isWakeListening) "Wake ON" else "Wake \"Aura\"",
                        onClick = onToggleWakeWord,
                        iconRes = LucideR.drawable.lucide_ic_audio_lines,
                        accent = aura.accentPink,
                        active = isWakeListening,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("wake_word_toggle")
                    )
                    JarvisHudButton(
                        text = if (isFloatingRunning) "Orb ON" else "Float Orb",
                        onClick = onToggleFloating,
                        iconRes = LucideR.drawable.lucide_ic_orbit,
                        accent = aura.accentEnd,
                        active = isFloatingRunning,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("floating_bubble_toggle")
                    )
                }
            }

            // Glass Command Bar
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = aura.glass,
                    border = BorderStroke(1.2.dp, aura.primaryGradient)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = missionText,
                            onValueChange = { missionText = it },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_command_input"),
                            placeholder = {
                                Text(
                                    "Ask AURA to do anything...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = aura.textMuted
                                )
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                cursorColor = aura.accentEnd,
                                focusedTextColor = aura.textPrimary,
                                unfocusedTextColor = aura.textPrimary
                            )
                        )
                        // Dedicated Mic / Stop button right on Home command bar
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isVoiceListening || isVoiceSpeaking) {
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            listOf(aura.accentPink, aura.error)
                                        )
                                    } else {
                                        aura.primaryGradient
                                    }
                                )
                        ) {
                            IconButton(
                                onClick = {
                                    if (isVoiceListening || isVoiceSpeaking || voiceOrbState == AuraOrbState.THINKING) {
                                        onStopVoice()
                                    } else {
                                        previewOrbState = null
                                        onOrbTap()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("home_mic_button")
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (isVoiceListening || isVoiceSpeaking) LucideR.drawable.lucide_ic_square
                                        else LucideR.drawable.lucide_ic_mic
                                    ),
                                    contentDescription = if (isVoiceListening || isVoiceSpeaking) "Stop voice" else "Speak to AURA",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (missionText.isNotBlank()) aura.primaryGradient
                                    else androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        listOf(aura.cardElevated, aura.cardElevated)
                                    )
                                )
                        ) {
                            IconButton(
                                onClick = {
                                    val cmd = missionText.trim()
                                    if (cmd.isNotEmpty()) {
                                        missionText = ""
                                        onSubmitCommand(cmd)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("home_command_send")
                            ) {
                                Icon(
                                    painter = painterResource(LucideR.drawable.lucide_ic_send),
                                    contentDescription = "Run command",
                                    tint = if (missionText.isNotBlank()) Color.White else aura.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Suggestion Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Open YouTube and play lofi music",
                        "Search Chrome for weather today",
                        "Open Developer options"
                    ).forEach { chip ->
                        Surface(
                            onClick = { onSubmitCommand(chip) },
                            shape = RoundedCornerShape(50.dp),
                            color = aura.glass,
                            border = BorderStroke(1.dp, aura.border)
                        ) {
                            Text(
                                text = chip,
                                style = MaterialTheme.typography.labelMedium,
                                color = aura.textSecondary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Featured Active / Recent Mission Card
            if (featuredTask != null) {
                item {
                    val status = runCatching { TaskStatus.valueOf(featuredTask.status) }.getOrDefault(TaskStatus.PENDING)
                    val (fg, bg) = taskStatusColors(status)
                    AuraCard(borderColor = fg.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = if (status == TaskStatus.COMPLETED) "VERIFIED" else status.label.uppercase(),
                                color = fg,
                                containerColor = bg
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "${featuredTask.progressPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = fg
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = featuredTask.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = aura.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = featuredTask.finalReport.ifBlank { featuredTask.currentAction },
                            style = MaterialTheme.typography.bodySmall,
                            color = aura.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!status.isTerminal) {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { featuredTask.progressPercent / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = fg,
                                trackColor = aura.cardHighest
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            onClick = { onOpenTask(featuredTask.id) },
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("open_active_task_button"),
                            shape = RoundedCornerShape(50.dp),
                            color = fg.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text("Live Monitor", style = MaterialTheme.typography.labelLarge, color = fg)
                                Icon(
                                    painter = painterResource(LucideR.drawable.lucide_ic_arrow_right),
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Secondary Quick Access Tiles
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        iconRes = LucideR.drawable.lucide_ic_message_square,
                        label = "Chat",
                        accent = aura.accentStart,
                        testTag = "tile_chat",
                        onClick = { onNavigate(AuraRoutes.CHAT) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        iconRes = LucideR.drawable.lucide_ic_activity,
                        label = "Monitor",
                        accent = aura.accentEnd,
                        testTag = "tile_monitor",
                        onClick = { onNavigate(AuraRoutes.MONITOR) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        iconRes = LucideR.drawable.lucide_ic_mic,
                        label = "Voice",
                        accent = aura.accentPink,
                        testTag = "tile_voice",
                        onClick = { onNavigate(AuraRoutes.VOICE) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        iconRes = LucideR.drawable.lucide_ic_shield,
                        label = "Safety",
                        accent = aura.success,
                        testTag = "tile_security",
                        onClick = { onNavigate(AuraRoutes.SECURITY) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
