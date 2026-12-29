package com.example.aura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as LucideR
import com.example.aura.ui.components.AuraAmbientBackground
import com.example.aura.ui.components.AuraCard
import com.example.aura.ui.components.AuraHeroOrb
import com.example.aura.ui.components.AuraOrbState
import com.example.aura.ui.components.JarvisHudButton
import com.example.aura.ui.components.JarvisPrimaryButton
import com.example.aura.ui.components.StatusPill
import com.example.ui.theme.AuraThemeTokens
import com.example.ui.theme.fontFamilyForText

@Composable
fun VoiceAssistantScreen(
    isListening: Boolean,
    isSpeaking: Boolean,
    orbState: AuraOrbState,
    detectedLanguageLabel: String,
    rmsLevel: Float,
    transcript: String,
    voiceError: String?,
    onStartListening: () -> Unit,
    onStartGeminiAudio: () -> Unit,
    onStopImmediately: () -> Unit
) {
    val aura = AuraThemeTokens.colors
    val activeOrbState = when {
        isListening -> AuraOrbState.LISTENING
        else -> orbState
    }

    AuraAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Voice Studio",
                    style = MaterialTheme.typography.headlineLarge,
                    color = aura.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Live Agent Mode — Gujarati, Hindi, English",
                    style = MaterialTheme.typography.bodySmall,
                    color = aura.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = if (isSpeaking) "SPEAKING" else activeOrbState.label,
                        color = when {
                            isListening || isSpeaking -> aura.accentPink
                            activeOrbState == AuraOrbState.THINKING -> aura.accentStart
                            activeOrbState == AuraOrbState.DONE -> aura.success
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

            AuraHeroOrb(
                state = activeOrbState,
                rmsLevel = rmsLevel,
                size = 250.dp,
                onClick = {
                    if (isListening || isSpeaking || activeOrbState == AuraOrbState.THINKING) {
                        onStopImmediately()
                    } else {
                        onStartListening()
                    }
                },
                modifier = Modifier.testTag("voice_orb_button")
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AuraCard {
                    val display = if (transcript.isNotBlank()) transcript
                    else "Tap the orb and speak in Gujarati, Hindi, English, or mixed.\nSay \"Stop\" or \"Bas\" anytime to stop immediately."
                    Text(
                        text = display,
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = fontFamilyForText(display)),
                        color = if (transcript.isNotBlank()) aura.textPrimary else aura.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!voiceError.isNullOrBlank()) {
                    AuraCard(containerColor = aura.errorContainer, borderColor = aura.error.copy(alpha = 0.5f)) {
                        Text(
                            text = voiceError,
                            style = MaterialTheme.typography.bodySmall,
                            color = aura.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JarvisPrimaryButton(
                        text = if (isListening) "Listening..." else "Speak",
                        iconRes = LucideR.drawable.lucide_ic_mic,
                        onClick = onStartListening,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_speak_button")
                    )
                    JarvisHudButton(
                        text = "Gemini Audio",
                        iconRes = LucideR.drawable.lucide_ic_audio_lines,
                        onClick = onStartGeminiAudio,
                        accent = aura.accentEnd,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_gemini_audio_button")
                    )
                }

                OutlinedButton(
                    onClick = onStopImmediately,
                    modifier = Modifier.testTag("voice_stop_button"),
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Icon(
                        painterResource(LucideR.drawable.lucide_ic_square),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = aura.error
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Stop / Bas", color = aura.textPrimary)
                }
            }
        }
    }
}
