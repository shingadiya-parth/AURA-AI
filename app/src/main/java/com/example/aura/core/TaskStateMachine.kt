package com.example.aura.core

object TaskStateMachine {
    private val allowedTransitions: Map<TaskStatus, Set<TaskStatus>> = mapOf(
        TaskStatus.PENDING to setOf(
            TaskStatus.PLANNING,
            TaskStatus.RUNNING,
            TaskStatus.CANCELLED,
            TaskStatus.FAILED
        ),
        TaskStatus.PLANNING to setOf(
            TaskStatus.RUNNING,
            TaskStatus.WAITING_FOR_USER,
            TaskStatus.PAUSED,
            TaskStatus.FAILED,
            TaskStatus.CANCELLED
        ),
        TaskStatus.RUNNING to setOf(
            TaskStatus.WAITING_FOR_USER,
            TaskStatus.PAUSED,
            TaskStatus.RECOVERING,
            TaskStatus.COMPLETED,
            TaskStatus.FAILED,
            TaskStatus.CANCELLED
        ),
        TaskStatus.WAITING_FOR_USER to setOf(
            TaskStatus.RUNNING,
            TaskStatus.PAUSED,
            TaskStatus.CANCELLED,
            TaskStatus.FAILED
        ),
        TaskStatus.PAUSED to setOf(
            TaskStatus.RUNNING,
            TaskStatus.PLANNING,
            TaskStatus.CANCELLED,
            TaskStatus.FAILED
        ),
        TaskStatus.RECOVERING to setOf(
            TaskStatus.RUNNING,
            TaskStatus.WAITING_FOR_USER,
            TaskStatus.PAUSED,
            TaskStatus.FAILED,
            TaskStatus.CANCELLED
        ),
        TaskStatus.COMPLETED to emptySet(),
        TaskStatus.FAILED to setOf(TaskStatus.PENDING, TaskStatus.RUNNING, TaskStatus.CANCELLED),
        TaskStatus.CANCELLED to setOf(TaskStatus.PENDING)
    )

    fun canTransition(from: TaskStatus, to: TaskStatus): Boolean {
        if (from == to) return true
        return allowedTransitions[from]?.contains(to) == true
    }

    fun transition(from: TaskStatus, to: TaskStatus): TaskStatus {
        require(canTransition(from, to)) {
            "Invalid task state transition from ${from.name} to ${to.name}"
        }
        return to
    }
}
