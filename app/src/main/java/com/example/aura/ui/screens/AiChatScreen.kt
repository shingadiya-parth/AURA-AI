package com.example.aura.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.composables.icons.lucide.R as LucideR
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.aura.core.AiUiState
import com.example.aura.core.ScreenAnalysis
import com.example.aura.data.ChatMessageEntity
import com.example.aura.ui.components.AuraCard
import com.example.ui.theme.AuraCyanGlow
import com.example.ui.theme.AuraElectricBlue
import com.example.ui.theme.AuraError
import com.example.ui.theme.AuraErrorContainer
import com.example.ui.theme.AuraVioletAccent

@Composable
fun AiChatScreen(
    messages: List<ChatMessageEntity>,
    chatAiState: AiUiState<String>,
    screenAnalysisState: AiUiState<ScreenAnalysis>,
    onSendMessage: (String) -> Unit,
    onRunAsTask: (String) -> Unit,
    onInspectScreen: () -> Unit,
    onClearChat: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, chatAiState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Chat",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Powered by Gemini via Firebase AI Logic",
                    style = MaterialTheme.typography.labelSmall,
                    color = AuraCyanGlow
                )
            }
            OutlinedButton(
                onClick = onInspectScreen,
                modifier = Modifier.testTag("chat_inspect_screen_button"),
                border = BorderStroke(1.dp, AuraVioletAccent.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(painterResource(LucideR.drawable.lucide_ic_eye), contentDescription = null, modifier = Modifier.size(16.dp), tint = AuraVioletAccent)
                Spacer(Modifier.width(6.dp))
                Text("Screen", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(
                onClick = onClearChat,
                modifier = Modifier.testTag("clear_chat_button")
            ) {
                Icon(painterResource(LucideR.drawable.lucide_ic_trash_2), contentDescription = "Clear chat", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }

        // Optional live screen analysis summary card
        if (screenAnalysisState !is AiUiState.Idle) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                when (screenAnalysisState) {
                    is AiUiState.Loading -> AuraCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AuraCyanGlow)
                            Text("Analyzing visible screen & UI nodes...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    is AiUiState.Success -> AuraCard(borderColor = if (screenAnalysisState.data.isFinancialOrOtp) AuraError else AuraCyanGlow.copy(alpha = 0.45f)) {
                        Text(
                            text = "Screen: ${screenAnalysisState.data.screenType}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (screenAnalysisState.data.isFinancialOrOtp) AuraError else AuraCyanGlow
                        )
                        Text(
                            text = screenAnalysisState.data.screenSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (screenAnalysisState.data.suggestedNextStep.isNotBlank()) {
                            Text(
                                text = "Next: ${screenAnalysisState.data.suggestedNextStep}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    is AiUiState.Error -> AuraCard(containerColor = AuraErrorContainer, borderColor = AuraError) {
                        Text(screenAnalysisState.message, style = MaterialTheme.typography.bodySmall, color = AuraError)
                    }
                    else -> Unit
                }
            }
        }

        // Chat stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty() && chatAiState is AiUiState.Idle) {
                item {
                    AuraCard(borderColor = AuraElectricBlue.copy(alpha = 0.3f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(painterResource(LucideR.drawable.lucide_ic_sparkles), contentDescription = null, tint = AuraElectricBlue, modifier = Modifier.size(20.dp))
                            Text("What should AURA handle?", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Ask for advice, inspect your screen, or convert any instruction into an autonomous multi-step task.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        listOf(
                            "Open YouTube and search Android Media3 tutorials",
                            "Plan a 30-minute research session on Jetpack Compose",
                            "Draft a WhatsApp message to Mom saying I'll arrive at 7 PM"
                        ).forEach { prompt ->
                            Surface(
                                onClick = { onSendMessage(prompt) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AuraCyanGlow,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                val isSystem = msg.role == "system"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (isUser) 18.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 18.dp
                        ),
                        color = when {
                            isUser -> AuraElectricBlue.copy(alpha = 0.22f)
                            isSystem -> AuraErrorContainer
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isUser -> AuraElectricBlue.copy(alpha = 0.55f)
                                isSystem -> AuraError.copy(alpha = 0.5f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                            }
                        ),
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = msg.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSystem) AuraError else MaterialTheme.colorScheme.onSurface
                            )
                            if (msg.suggestedInstruction.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = { onRunAsTask(msg.suggestedInstruction) },
                                    modifier = Modifier.testTag("run_as_task_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AuraVioletAccent,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(painterResource(LucideR.drawable.lucide_ic_play), contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Run as Autonomous Task", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            if (chatAiState is AiUiState.Loading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AuraElectricBlue)
                        Text("Thinking with Gemini...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (chatAiState is AiUiState.Streaming) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, AuraCyanGlow.copy(alpha = 0.4f)),
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Text(
                            text = chatAiState.partial,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }

        // Bottom input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field"),
                placeholder = { Text("Message AURA AI...") },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AuraElectricBlue,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
            Surface(
                onClick = {
                    val trimmed = input.trim()
                    if (trimmed.isNotEmpty() && chatAiState !is AiUiState.Loading) {
                        input = ""
                        onSendMessage(trimmed)
                    }
                },
                modifier = Modifier
                    .size(52.dp)
                    .testTag("chat_send_button"),
                shape = RoundedCornerShape(16.dp),
                color = if (input.isNotBlank()) AuraElectricBlue else MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_send),
                        contentDescription = "Send message",
                        modifier = Modifier.size(18.dp),
                        tint = if (input.isNotBlank()) Color(0xFF041028) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
