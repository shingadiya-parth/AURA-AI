package com.example.aura.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val instruction: String,
    val objective: String = "",
    val summary: String = "",
    val status: String = "PENDING",
    val progressPercent: Int = 0,
    val currentAction: String = "",
    val currentStepIndex: Int = 0,
    val totalSteps: Int = 0,
    val maxDurationMinutes: Int = 60,
    val startedAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val deadlineMs: Long = System.currentTimeMillis() + 60L * 60_000L,
    val lastError: String = "",
    val pendingConfirmationPrompt: String = "",
    val finalReport: String = ""
)

@Entity(
    tableName = "task_steps",
    foreignKeys = [
        ForeignKey(
            entity = AgentTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("taskId")]
)
data class TaskStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val orderIndex: Int,
    val title: String,
    val toolName: String,
    val argsJson: String,
    val expectedOutcome: String,
    val requiresConfirmation: Boolean = false,
    val isConfirmedByUser: Boolean = false,
    val status: String = "PENDING",
    val attempts: Int = 0,
    val resultMessage: String = "",
    val verificationNote: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "execution_logs",
    foreignKeys = [
        ForeignKey(
            entity = AgentTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("taskId")]
)
data class ExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val level: String, // INFO, WARN, ERROR, SECURITY, VERIFY
    val message: String,
    val toolName: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // user, model, system
    val content: String,
    val suggestedInstruction: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "security_events")
data class SecurityEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val target: String,
    val reason: String,
    val actionTaken: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "research_notes")
data class ResearchNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val sourceTaskId: Long = 0,
    val createdAtMs: Long = System.currentTimeMillis()
)
