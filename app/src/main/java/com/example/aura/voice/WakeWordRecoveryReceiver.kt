package com.example.aura.voice

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.aura.core.AuraContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object WakeWordNotificationHelper {
    const val CHANNEL_ID_WAKE_RECOVERY = "aura_wake_recovery"
    const val NOTIFICATION_ID_WAKE_RECOVERY = 2046

    fun ensureRecoveryChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID_WAKE_RECOVERY,
                "AURA Wake Word Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Reminds you to turn \"Hey Aura\" back on after a phone restart or system stop."
            }
            nm?.createNotificationChannel(channel)
        }
    }

    fun showResumeNotification(
        context: Context,
        message: String = "Hey Aura was stopped. Tap to turn it back on."
    ) {
        ensureRecoveryChannel(context)
        val openSettingsIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_NAVIGATE_TO, "settings")
        }
        val openPending = PendingIntent.getActivity(
            context,
            2046,
            openSettingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val resumeServiceIntent = Intent(context, AuraWakeWordService::class.java).apply {
            action = AuraWakeWordService.ACTION_START
        }
        val resumePending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                context,
                2047,
                resumeServiceIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                context,
                2047,
                resumeServiceIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_WAKE_RECOVERY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Turn \"Hey Aura\" back on")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, "Turn On", resumePending)
            .build()

        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID_WAKE_RECOVERY, notification)
        }
    }

    fun cancelResumeNotification(context: Context) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)
                ?.cancel(NOTIFICATION_ID_WAKE_RECOVERY)
        }
    }
}

/**
 * After phone restart or app update, posts a user-tappable notification to re-enable
 * the microphone foreground wake-word service (Android prohibits silently starting a
 * microphone foreground service directly from BOOT_COMPLETED).
 */
class WakeWordRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = AuraContainer.getOrInit(context.applicationContext).preferences.settingsFlow.first()
                if (prefs.wakeWordEnabled) {
                    val reason = if (action == Intent.ACTION_BOOT_COMPLETED) {
                        "Phone restarted. Tap to turn \"Hey Aura\" wake listening back on."
                    } else {
                        "AURA was updated. Tap to turn \"Hey Aura\" wake listening back on."
                    }
                    WakeWordNotificationHelper.showResumeNotification(context.applicationContext, reason)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
