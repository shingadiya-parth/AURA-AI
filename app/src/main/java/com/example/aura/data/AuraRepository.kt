package com.example.aura.data

import kotlinx.coroutines.flow.Flow

class AuraRepository(private val dao: AuraDao) {
    val allTasks: Flow<List<AgentTaskEntity>> = dao.observeAllTasks()
    val activeTask: Flow<AgentTaskEntity?> = dao.observeActiveTask()
    val chatMessages: Flow<List<ChatMessageEntity>> = dao.observeChatMessages()
    val securityEvents: Flow<List<SecurityEventEntity>> = dao.observeSecurityEvents()
    val researchNotes: Flow<List<ResearchNoteEntity>> = dao.observeResearchNotes()

    fun observeTask(taskId: Long): Flow<AgentTaskEntity?> = dao.observeTask(taskId)
    fun observeSteps(taskId: Long): Flow<List<TaskStepEntity>> = dao.observeStepsForTask(taskId)
    fun observeLogs(taskId: Long): Flow<List<ExecutionLogEntity>> = dao.observeLogsForTask(taskId)

    suspend fun getTask(taskId: Long): AgentTaskEntity? = dao.getTaskById(taskId)
    suspend fun getSteps(taskId: Long): List<TaskStepEntity> = dao.getStepsForTask(taskId)

    suspend fun createTask(task: AgentTaskEntity): Long = dao.insertTask(task)
    suspend fun updateTask(task: AgentTaskEntity) = dao.updateTask(task)
    suspend fun deleteTask(taskId: Long) = dao.deleteTaskById(taskId)
    suspend fun clearAllTasks() = dao.clearAllTasks()

    suspend fun replaceSteps(taskId: Long, steps: List<TaskStepEntity>) {
        dao.deleteStepsForTask(taskId)
        dao.insertSteps(steps)
    }

    suspend fun updateStep(step: TaskStepEntity) = dao.updateStep(step)

    suspend fun addLog(taskId: Long, level: String, message: String, toolName: String = "") {
        dao.insertLog(
            ExecutionLogEntity(
                taskId = taskId,
                level = level,
                message = message,
                toolName = toolName
            )
        )
    }

    suspend fun addChatMessage(role: String, content: String, suggestedInstruction: String = ""): Long {
        return dao.insertChatMessage(
            ChatMessageEntity(
                role = role,
                content = content,
                suggestedInstruction = suggestedInstruction
            )
        )
    }

    suspend fun clearChat() = dao.clearChatMessages()

    suspend fun recordSecurityEvent(category: String, target: String, reason: String, actionTaken: String) {
        dao.insertSecurityEvent(
            SecurityEventEntity(
                category = category,
                target = target,
                reason = reason,
                actionTaken = actionTaken
            )
        )
    }

    suspend fun clearSecurityEvents() = dao.clearSecurityEvents()

    suspend fun addNote(title: String, body: String, sourceTaskId: Long = 0): Long {
        return dao.insertNote(
            ResearchNoteEntity(
                title = title,
                body = body,
                sourceTaskId = sourceTaskId
            )
        )
    }

    suspend fun deleteNote(noteId: Long) = dao.deleteNoteById(noteId)
    suspend fun clearAllNotes() = dao.clearAllNotes()
}
