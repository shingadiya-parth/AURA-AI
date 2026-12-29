package com.example.aura.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AuraDao {
    // Tasks
    @Query("SELECT * FROM agent_tasks ORDER BY updatedAtMs DESC")
    fun observeAllTasks(): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_tasks WHERE id = :taskId")
    fun observeTask(taskId: Long): Flow<AgentTaskEntity?>

    @Query("SELECT * FROM agent_tasks WHERE id = :taskId")
    suspend fun getTaskById(taskId: Long): AgentTaskEntity?

    @Query("SELECT * FROM agent_tasks WHERE status IN ('PLANNING','RUNNING','WAITING_FOR_USER','PAUSED','RECOVERING') ORDER BY updatedAtMs DESC LIMIT 1")
    fun observeActiveTask(): Flow<AgentTaskEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: AgentTaskEntity): Long

    @Update
    suspend fun updateTask(task: AgentTaskEntity)

    @Query("DELETE FROM agent_tasks WHERE id = :taskId")
    suspend fun deleteTaskById(taskId: Long)

    @Query("DELETE FROM agent_tasks")
    suspend fun clearAllTasks()

    // Steps
    @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY orderIndex ASC")
    fun observeStepsForTask(taskId: Long): Flow<List<TaskStepEntity>>

    @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY orderIndex ASC")
    suspend fun getStepsForTask(taskId: Long): List<TaskStepEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(steps: List<TaskStepEntity>)

    @Update
    suspend fun updateStep(step: TaskStepEntity)

    @Query("DELETE FROM task_steps WHERE taskId = :taskId")
    suspend fun deleteStepsForTask(taskId: Long)

    // Logs
    @Query("SELECT * FROM execution_logs WHERE taskId = :taskId ORDER BY timestampMs DESC LIMIT 150")
    fun observeLogsForTask(taskId: Long): Flow<List<ExecutionLogEntity>>

    @Insert
    suspend fun insertLog(log: ExecutionLogEntity)

    // Chat
    @Query("SELECT * FROM chat_messages ORDER BY timestampMs ASC")
    fun observeChatMessages(): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insertChatMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearChatMessages()

    // Security events
    @Query("SELECT * FROM security_events ORDER BY timestampMs DESC LIMIT 100")
    fun observeSecurityEvents(): Flow<List<SecurityEventEntity>>

    @Insert
    suspend fun insertSecurityEvent(event: SecurityEventEntity)

    @Query("DELETE FROM security_events")
    suspend fun clearSecurityEvents()

    // Research notes
    @Query("SELECT * FROM research_notes ORDER BY createdAtMs DESC")
    fun observeResearchNotes(): Flow<List<ResearchNoteEntity>>

    @Insert
    suspend fun insertNote(note: ResearchNoteEntity): Long

    @Query("DELETE FROM research_notes WHERE id = :noteId")
    suspend fun deleteNoteById(noteId: Long)

    @Query("DELETE FROM research_notes")
    suspend fun clearAllNotes()
}
