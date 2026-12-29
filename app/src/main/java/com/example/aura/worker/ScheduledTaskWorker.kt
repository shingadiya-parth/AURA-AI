package com.example.aura.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.aura.core.AuraContainer
import java.util.concurrent.TimeUnit

class ScheduledTaskWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val instruction = inputData.getString(KEY_INSTRUCTION)?.trim().orEmpty()
        if (instruction.isEmpty()) return Result.failure()

        val container = AuraContainer.getOrInit(applicationContext)
        val security = container.securityManager.checkCommand(instruction)
        if (!security.allowed) {
            container.repository.recordSecurityEvent(
                category = security.category,
                target = security.target,
                reason = security.reason,
                actionTaken = "Blocked scheduled task before execution"
            )
            return Result.failure()
        }

        container.repository.addNote(
            title = "Scheduled Task Ready",
            body = "Instruction: $instruction\nStatus: Queued for interactive confirmation when you open AURA AI."
        )
        return Result.success()
    }

    companion object {
        const val KEY_INSTRUCTION = "instruction"

        fun schedule(context: Context, instruction: String, delayMinutes: Long) {
            val data = Data.Builder()
                .putString(KEY_INSTRUCTION, instruction)
                .build()
            val request = OneTimeWorkRequestBuilder<ScheduledTaskWorker>()
                .setInputData(data)
                .setInitialDelay(delayMinutes.coerceIn(1, 1440), TimeUnit.MINUTES)
                .addTag("aura_scheduled_task")
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
