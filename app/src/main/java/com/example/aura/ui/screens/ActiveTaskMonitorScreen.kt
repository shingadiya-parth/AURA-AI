package com.example.aura.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import com.composables.icons.lucide.R as LucideR
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.aura.core.StepStatus
import com.example.aura.core.TaskStatus
import com.example.aura.data.AgentTaskEntity
import com.example.aura.data.ExecutionLogEntity
import com.example.aura.data.TaskStepEntity
import com.example.aura.ui.components.AuraCard
import com.example.aura.ui.components.StatusPill
import com.example.aura.ui.components.formatDurationMs
import com.example.aura.ui.components.taskStatusColors
import com.example.ui.theme.AuraCyanGlow
import com.example.ui.theme.AuraElectricBlue
import com.example.ui.theme.AuraError
import com.example.ui.theme.AuraErrorContainer
import com.example.ui.theme.AuraSuccess
import com.example.ui.theme.AuraWarning
import com.example.ui.theme.AuraWarningContainer
import kotlinx.coroutines.delay

@Composable
fun ActiveTaskMonitorScreen(
    task: AgentTaskEntity?,
    steps: List<TaskStepEntity>,
    logs: List<ExecutionLogEntity>,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onEmergencyStop: () -> Unit,
    onApproveStep: () -> Unit,
    onStartQuickTask: () -> Unit
) {
    val status = task?.let {
        runCatching { TaskStatus.valueOf(it.status) }.getOrDefault(TaskStatus.PENDING)
    }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(task?.id, status) {
        if (task == null || status == null || status.isTerminal) {
            nowMs = System.currentTimeMillis()
            return@LaunchedEffect
        }
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    if (task == null || status == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            AuraCard {
                Text(
                    text = "No Active Task",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Start a multi-step task from Home, Chat, or Voice to track live execution, checkpoints, logs, and time remaining.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onStartQuickTask,
                    modifier = Modifier.testTag("monitor_go_home_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = AuraElectricBlue, contentColor = Color(0xFF041028)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Go to Dashboard")
                }
            }
        }
        return
    }

    val (fg, bg) = taskStatusColors(status)
    val remainingMs = (task.deadlineMs - nowMs).coerceAtLeast(0L)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Active Task Monitor",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Progress Ring + Session Countdown Card
        item {
            AuraCard(borderColor = fg.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(modifier = Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                        val track = MaterialTheme.colorScheme.surfaceContainerHighest
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = track,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = fg,
                                startAngle = -90f,
                                sweepAngle = 3.6f * task.progressPercent.coerceIn(0, 100),
                                useCenter = false,
                                style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "${task.progressPercent}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = fg
                        )
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(label = status.label.uppercase(), color = fg, containerColor = bg)
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Time remaining: ${formatDurationMs(remainingMs)} / ${task.maxDurationMinutes}:00",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = task.currentAction,
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraCyanGlow
                )
                if (task.lastError.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = task.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = AuraError
                    )
                }
            }
        }

        // Prominent JARVIS Final Mission Result Display
        if (task.finalReport.isNotBlank()) {
            item {
                AuraCard(
                    containerColor = Color(0xFF1A1506),
                    borderColor = com.example.ui.theme.AuraVioletAccent
                ) {
                    StatusPill(
                        label = "FINAL MISSION RESULT",
                        color = com.example.ui.theme.AuraVioletAccent,
                        containerColor = Color(0xFF332604)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = task.finalReport,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // User confirmation banner when waiting
        if (status == TaskStatus.WAITING_FOR_USER && task.pendingConfirmationPrompt.isNotBlank()) {
            item {
                AuraCard(containerColor = AuraWarningContainer, borderColor = AuraWarning) {
                    Text(
                        text = "Action Requires Your Approval",
                        style = MaterialTheme.typography.titleSmall,
                        color = AuraWarning
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = task.pendingConfirmationPrompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onApproveStep,
                            modifier = Modifier.testTag("approve_step_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = AuraSuccess, contentColor = Color(0xFF041028)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Approve & Continue")
                        }
                        OutlinedButton(
                            onClick = onEmergencyStop,
                            modifier = Modifier.testTag("deny_step_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        // Control Bar: Pause / Resume / Retry / Emergency Stop
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (status == TaskStatus.RUNNING || status == TaskStatus.PLANNING || status == TaskStatus.RECOVERING) {
                    OutlinedButton(
                        onClick = onPause,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("task_pause_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_pause), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pause")
                    }
                } else if (status == TaskStatus.PAUSED) {
                    Button(
                        onClick = onResume,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("task_resume_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraElectricBlue, contentColor = Color(0xFF041028)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Resume")
                    }
                } else if (status == TaskStatus.FAILED || status == TaskStatus.CANCELLED) {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("task_retry_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraElectricBlue, contentColor = Color(0xFF041028)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_refresh_cw), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry")
                    }
                }

                if (!status.isTerminal) {
                    Button(
                        onClick = onEmergencyStop,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("task_emergency_stop_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraError, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_square), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop")
                    }
                }
            }
        }

        // Execution Steps Timeline
        item {
            Text(
                text = "Execution Plan (${steps.size} steps)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        items(steps, key = { "step_${it.id}" }) { step ->
            val st = runCatching { StepStatus.valueOf(step.status) }.getOrDefault(StepStatus.PENDING)
            val iconColor = when (st) {
                StepStatus.COMPLETED -> AuraSuccess
                StepStatus.FAILED, StepStatus.BLOCKED -> AuraError
                StepStatus.WAITING, StepStatus.RETRYING -> AuraWarning
                StepStatus.RUNNING -> AuraCyanGlow
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, iconColor.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(
                            when (st) {
                                StepStatus.COMPLETED -> LucideR.drawable.lucide_ic_circle_check
                                StepStatus.BLOCKED -> LucideR.drawable.lucide_ic_shield
                                StepStatus.FAILED -> LucideR.drawable.lucide_ic_circle_alert
                                else -> LucideR.drawable.lucide_ic_play
                            }
                        ),
                        contentDescription = st.label,
                        tint = iconColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${step.orderIndex + 1}. ${step.title}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${step.toolName} · ${st.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = iconColor
                        )
                        if (step.resultMessage.isNotBlank()) {
                            Text(
                                text = step.resultMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (step.verificationNote.isNotBlank()) {
                            Text(
                                text = "Verify: ${step.verificationNote}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AuraSuccess
                            )
                        }
                    }
                }
            }
        }

        // Execution Logs
        item {
            Text(
                text = "Execution Logs",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        items(logs.take(40), key = { "log_${it.id}" }) { log ->
            val logColor = when (log.level) {
                "ERROR", "SECURITY" -> AuraError
                "WARN" -> AuraWarning
                "VERIFY" -> AuraSuccess
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (log.level == "SECURITY") AuraErrorContainer else MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "[${log.level}]",
                        style = MaterialTheme.typography.labelSmall,
                        color = logColor
                    )
                    Text(
                        text = log.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
