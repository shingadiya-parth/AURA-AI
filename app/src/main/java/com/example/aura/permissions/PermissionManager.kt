package com.example.aura.permissions

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.aura.accessibility.AuraAccessibilityService
import com.example.aura.core.PermissionItem
import com.example.aura.core.PermissionKind

class PermissionManager(private val context: Context) {

    fun isMicrophoneGranted(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isNotificationsGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isCameraGranted(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isOverlayGranted(): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun isAccessibilityGranted(): Boolean {
        if (AuraAccessibilityService.isConnected.value) return true
        val expectedComponent = ComponentName(context, AuraAccessibilityService::class.java)
            .flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(":").any {
            it.equals(expectedComponent, ignoreCase = true)
        }
    }

    fun isBatteryOptimizationIgnored(): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun buildStatusList(isScreenCaptureActive: Boolean): List<PermissionItem> {
        return listOf(
            PermissionItem(
                kind = PermissionKind.MICROPHONE,
                title = "Microphone",
                rationale = "Used only when you tap the mic button for Android SpeechRecognizer voice commands.",
                howToEnable = "Tap Grant to allow audio recording while using the app.",
                isGranted = isMicrophoneGranted()
            ),
            PermissionItem(
                kind = PermissionKind.NOTIFICATIONS,
                title = "Notifications",
                rationale = "Displays visible foreground controls (Pause, Resume, Emergency Stop) for active tasks and the floating bubble.",
                howToEnable = "Tap Grant to allow notifications on Android 13+.",
                isGranted = isNotificationsGranted()
            ),
            PermissionItem(
                kind = PermissionKind.ACCESSIBILITY,
                title = "Accessibility Service",
                rationale = "Allows reading visible UI elements and performing permitted taps, scrolls, text entry, and Back navigation. Financial & OTP screens are always blocked.",
                howToEnable = "Open Accessibility Settings → Downloaded apps → AURA AI Phone Agent → Turn On.",
                isGranted = isAccessibilityGranted()
            ),
            PermissionItem(
                kind = PermissionKind.OVERLAY,
                title = "Display Over Other Apps",
                rationale = "Enables the glowing wake overlay and floating AURA orb while you use other apps.",
                howToEnable = "Open Overlay Settings → Toggle 'Allow display over other apps' on.",
                isGranted = isOverlayGranted()
            ),
            PermissionItem(
                kind = PermissionKind.BATTERY_OPTIMIZATION,
                title = "Battery Optimization Exemption",
                rationale = "Keeps the foreground wake-word listener responsive without the system putting AURA to sleep.",
                howToEnable = "Open Battery Settings → Set AURA to Unrestricted.",
                isGranted = isBatteryOptimizationIgnored()
            ),
            PermissionItem(
                kind = PermissionKind.SCREEN_CAPTURE,
                title = "Screen Capture (Session)",
                rationale = "Uses Android MediaProjection with explicit per-session user consent so Gemini can visually analyze the current screen when requested.",
                howToEnable = "Tap Enable Session and approve the Android system screen-sharing dialog.",
                isGranted = isScreenCaptureActive,
                isOptional = true
            ),
            PermissionItem(
                kind = PermissionKind.MEDIA_PICKER,
                title = "Media & File Access",
                rationale = "Uses the zero-permission Android Photo Picker and Storage Access Framework so AURA never requests broad storage access.",
                howToEnable = "Ready automatically whenever you import a video or select a file.",
                isGranted = true
            ),
            PermissionItem(
                kind = PermissionKind.CAMERA,
                title = "Camera (Optional)",
                rationale = "Optional visual capture permission for future camera-assisted tasks. Never used in the background.",
                howToEnable = "Tap Grant only if you want camera-based input.",
                isGranted = isCameraGranted(),
                isOptional = true
            )
        )
    }

    fun accessibilitySettingsIntent(): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun overlaySettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun appNotificationSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            appDetailsSettingsIntent()
        }
    }

    fun batteryOptimizationSettingsIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun appDetailsSettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openIntentSafely(intent: Intent): Boolean {
        val launched = runCatching {
            context.startActivity(intent)
        }.isSuccess
        if (launched) return true
        return runCatching {
            context.startActivity(appDetailsSettingsIntent())
        }.isSuccess
    }
}
