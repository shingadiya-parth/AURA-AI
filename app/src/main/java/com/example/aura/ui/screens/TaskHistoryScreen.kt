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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as LucideR
import com.example.aura.core.TaskStatus
import com.example.aura.data.AgentTaskEntity
import com.example.aura.data.ResearchNoteEntity
import com.example.aura.data.SecurityEventEntity
import com.example.aura.ui.components.AuraAmbientBackground
import com.example.aura.ui.components.AuraCard
import com.example.aura.ui.components.StatusPill
import com.example.aura.ui.components.taskStatusColors
import com.example.ui.theme.AuraThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TaskHistoryScreen(
    tasks: List<AgentTaskEntity>,
    notes: List<ResearchNoteEntity>,
    securityEvents: List<SecurityEventEntity> = emptyList(),
    onOpenTask: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onClearAll: () -> Unit,
    onClearSecurityEvents: () -> Unit = {}
) {
    val aura = AuraThemeTokens.colors
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showClearDialog by remember { mutableStateOf(false) }
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = aura.card,
            title = { Text("Clear activity history?", color = aura.textPrimary) },
            text = {
                Text(
                    "This permanently removes saved local tasks, notes, and logs.",
                    color = aura.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        if (selectedTab == 2) onClearSecurityEvents() else onClearAll()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = aura.error)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = aura.textSecondary)
                }
            }
        )
    }

    AuraAmbientBackground(showNebulaImage = false) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Activity",
                        style = MaterialTheme.typography.headlineLarge,
                        color = aura.textPrimary
                    )
                    Text(
                        text = "${tasks.size} tasks • ${notes.size} reports • ${securityEvents.size} blocks",
                        style = MaterialTheme.typography.bodySmall,
                        color = aura.textSecondary
                    )
                }
                IconButton(
                    onClick = { showClearDialog = true },
                    modifier = Modifier.testTag("clear_all_history_button")
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_trash_2),
                        contentDescription = "Clear activity history",
                        modifier = Modifier.size(20.dp),
                        tint = aura.error
                    )
                }
            }

            // Segmented Glass Tab Selector
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                shape = RoundedCornerShape(16.dp),
                color = aura.card,
                border = BorderStroke(1.dp, aura.border)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Tasks", "Reports", "Safety").forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) aura.primaryGradient
                                    else androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        listOf(Color.Transparent, Color.Transparent)
                                    )
                                )
                        ) {
                            Surface(
                                onClick = { selectedTab = idx },
                                color = Color.Transparent,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) Color.White else aura.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        if (tasks.isEmpty()) {
                            item {
                                EmptyActivityCard(
                                    iconRes = LucideR.drawable.lucide_ic_history,
                                    title = "No tasks yet",
                                    body = "Give AURA a voice or text command from Home to track steps, results, and timing here."
                                )
                            }
                        } else {
                            items(tasks, key = { "task_${it.id}" }) { task ->
                                val status = runCatching { TaskStatus.valueOf(task.status) }.getOrDefault(TaskStatus.PENDING)
                                val (fg, bg) = taskStatusColors(status)
                                Surface(
                                    onClick = { onOpenTask(task.id) },
                                    shape = RoundedCornerShape(20.dp),
                                    color = aura.glass,
                                    border = BorderStroke(1.dp, aura.border)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(fg.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(
                                                    if (status == TaskStatus.COMPLETED) LucideR.drawable.lucide_ic_check
                                                    else LucideR.drawable.lucide_ic_activity
                                                ),
                                                contentDescription = null,
                                                tint = fg,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = task.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = aura.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${formatter.format(Date(task.updatedAtMs))} • ${task.progressPercent}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = aura.textSecondary
                                            )
                                            StatusPill(label = status.label, color = fg, containerColor = bg)
                                        }
                                        IconButton(
                                            onClick = { onDeleteTask(task.id) },
                                            modifier = Modifier.testTag("delete_task_${task.id}")
                                        ) {
                                            Icon(
                                                painter = painterResource(LucideR.drawable.lucide_ic_trash_2),
                                                contentDescription = "Delete task",
                                                modifier = Modifier.size(18.dp),
                                                tint = aura.textMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (notes.isEmpty()) {
                            item {
                                EmptyActivityCard(
                                    iconRes = LucideR.drawable.lucide_ic_file_text,
                                    title = "No saved notes",
                                    body = "Research summaries and notes saved by AURA will appear here with sources."
                                )
                            }
                        } else {
                            items(notes, key = { "note_${it.id}" }) { note ->
                                AuraCard {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Icon(
                                            painter = painterResource(LucideR.drawable.lucide_ic_file_text),
                                            contentDescription = null,
                                            tint = aura.accentEnd,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(note.title, style = MaterialTheme.typography.titleSmall, color = aura.textPrimary)
                                            Spacer(Modifier.height(4.dp))
                                            Text(note.body, style = MaterialTheme.typography.bodySmall, color = aura.textSecondary)
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                formatter.format(Date(note.createdAtMs)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = aura.textMuted
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, note.title)
                                                    putExtra(Intent.EXTRA_TEXT, "${note.title}\n\n${note.body}")
                                                }
                                                runCatching {
                                                    context.startActivity(Intent.createChooser(sendIntent, "Share report"))
                                                }
                                            },
                                            modifier = Modifier.testTag("share_note_${note.id}")
                                        ) {
                                            Icon(
                                                painter = painterResource(LucideR.drawable.lucide_ic_share_2),
                                                contentDescription = "Share report",
                                                modifier = Modifier.size(18.dp),
                                                tint = aura.accentEnd
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteNote(note.id) },
                                            modifier = Modifier.testTag("delete_note_${note.id}")
                                        ) {
                                            Icon(
                                                painter = painterResource(LucideR.drawable.lucide_ic_trash_2),
                                                contentDescription = "Delete report",
                                                modifier = Modifier.size(18.dp),
                                                tint = aura.textMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (securityEvents.isEmpty()) {
                            item {
                                EmptyActivityCard(
                                    iconRes = LucideR.drawable.lucide_ic_shield_check,
                                    title = "No blocked events",
                                    body = "Financial, banking, UPI, and OTP protection events are logged here automatically."
                                )
                            }
                        } else {
                            items(securityEvents, key = { "sec_${it.id}" }) { event ->
                                AuraCard(containerColor = aura.errorContainer, borderColor = aura.error.copy(alpha = 0.45f)) {
                                    StatusPill(label = event.category, color = aura.error, containerColor = aura.error.copy(alpha = 0.14f))
                                    Spacer(Modifier.height(6.dp))
                                    Text(event.target, style = MaterialTheme.typography.titleSmall, color = aura.textPrimary)
                                    Text(event.reason, style = MaterialTheme.typography.bodySmall, color = aura.textSecondary)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Action: ${event.actionTaken}", style = MaterialTheme.typography.labelSmall, color = aura.success)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyActivityCard(iconRes: Int, title: String, body: String) {
    val aura = AuraThemeTokens.colors
    AuraCard(padding = 24.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(aura.accentStart.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = aura.accentEnd,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = aura.textPrimary)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = aura.textSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
