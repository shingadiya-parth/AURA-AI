package com.example.aura.core

import android.net.Uri

enum class TaskStatus(val label: String, val isTerminal: Boolean) {
    PENDING("Pending", false),
    PLANNING("Planning", false),
    RUNNING("Running", false),
    WAITING_FOR_USER("Waiting for User", false),
    PAUSED("Paused", false),
    RECOVERING("Recovering", false),
    COMPLETED("Completed", true),
    FAILED("Failed", true),
    CANCELLED("Cancelled", true)
}

enum class StepStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Running"),
    WAITING("Needs Confirmation"),
    RETRYING("Retrying"),
    COMPLETED("Done"),
    FAILED("Failed"),
    BLOCKED("Blocked"),
    SKIPPED("Skipped")
}

object AuraTools {
    const val OPEN_APP = "open_app"
    const val FIND_INSTALLED_APP = "find_installed_app"
    const val GET_SCREEN_CONTENT = "get_screen_content"
    const val CAPTURE_SCREEN = "capture_screen"
    const val TAP_ELEMENT = "tap_element"
    const val LONG_PRESS_ELEMENT = "long_press_element"
    const val SCROLL_SCREEN = "scroll_screen"
    const val SWIPE_SCREEN = "swipe_screen"
    const val TYPE_TEXT = "type_text"
    const val PRESS_BACK = "press_back"
    const val PRESS_HOME = "press_home"
    const val NAVIGATE_TO_URL = "navigate_to_url"
    const val SEARCH_WEB = "search_web"
    const val SELECT_FILE = "select_file"
    const val EDIT_VIDEO = "edit_video"
    const val TRIM_VIDEO = "trim_video"
    const val EXPORT_VIDEO = "export_video"
    const val SEND_MESSAGE = "send_message"
    const val CREATE_REMINDER = "create_reminder"
    const val CREATE_NOTE = "create_note"
    const val GET_TASK_STATUS = "get_task_status"

    val ALL = listOf(
        OPEN_APP,
        FIND_INSTALLED_APP,
        GET_SCREEN_CONTENT,
        CAPTURE_SCREEN,
        TAP_ELEMENT,
        LONG_PRESS_ELEMENT,
        SCROLL_SCREEN,
        SWIPE_SCREEN,
        TYPE_TEXT,
        PRESS_BACK,
        PRESS_HOME,
        NAVIGATE_TO_URL,
        SEARCH_WEB,
        SELECT_FILE,
        EDIT_VIDEO,
        TRIM_VIDEO,
        EXPORT_VIDEO,
        SEND_MESSAGE,
        CREATE_REMINDER,
        CREATE_NOTE,
        GET_TASK_STATUS
    )
}

data class PlannedStep(
    val orderIndex: Int,
    val title: String,
    val toolName: String,
    val argsJson: String,
    val expectedOutcome: String,
    val requiresConfirmation: Boolean = false
)

data class TaskPlan(
    val objective: String,
    val summary: String,
    val estimatedMinutes: Int,
    val steps: List<PlannedStep>
)

data class ToolResult(
    val success: Boolean,
    val toolName: String,
    val message: String,
    val outputData: String = "",
    val requiresUserAction: Boolean = false,
    val blockedBySecurity: Boolean = false,
    val verificationNote: String = ""
)

data class SecurityCheckResult(
    val allowed: Boolean,
    val category: String = "",
    val reason: String = "",
    val target: String = ""
)

data class ScreenElement(
    val text: String,
    val contentDescription: String,
    val className: String,
    val viewId: String,
    val boundsLeft: Int,
    val boundsTop: Int,
    val boundsRight: Int,
    val boundsBottom: Int,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isPassword: Boolean
) {
    val displayLabel: String
        get() = when {
            isPassword -> "[Protected password field]"
            text.isNotBlank() -> text
            contentDescription.isNotBlank() -> contentDescription
            viewId.isNotBlank() -> viewId.substringAfterLast("/")
            else -> className.substringAfterLast(".")
        }

    val centerX: Int get() = (boundsLeft + boundsRight) / 2
    val centerY: Int get() = (boundsTop + boundsBottom) / 2
}

data class ScreenSnapshot(
    val packageName: String = "",
    val timestampMs: Long = 0L,
    val elements: List<ScreenElement> = emptyList(),
    val isBlockedFinancialScreen: Boolean = false,
    val blockReason: String = ""
) {
    fun toCompactSummary(maxItems: Int = 45): String {
        if (isBlockedFinancialScreen) {
            return "BLOCKED: Financial/OTP screen detected ($blockReason). Contents withheld."
        }
        if (elements.isEmpty()) {
            return "Package: ${packageName.ifBlank { "unknown" }} | No accessible UI elements available."
        }
        return buildString {
            appendLine("Foreground package: $packageName")
            elements.take(maxItems).forEachIndexed { idx, el ->
                if (!el.isPassword) {
                    val flags = buildList {
                        if (el.isClickable) add("click")
                        if (el.isEditable) add("input")
                        if (el.isScrollable) add("scroll")
                    }.joinToString(",")
                    val safeText = el.displayLabel.take(90)
                    appendLine("[$idx] $safeText (${el.className.substringAfterLast('.')}${if (flags.isNotEmpty()) ":$flags" else ""})")
                }
            }
        }
    }
}

data class ScreenAnalysis(
    val screenSummary: String,
    val screenType: String,
    val detectedActions: List<String>,
    val detectedErrors: List<String>,
    val isFinancialOrOtp: Boolean,
    val suggestedNextStep: String
)

enum class PermissionKind {
    MICROPHONE,
    NOTIFICATIONS,
    ACCESSIBILITY,
    OVERLAY,
    BATTERY_OPTIMIZATION,
    SCREEN_CAPTURE,
    MEDIA_PICKER,
    CAMERA
}

data class PermissionItem(
    val kind: PermissionKind,
    val title: String,
    val rationale: String,
    val howToEnable: String,
    val isGranted: Boolean,
    val isOptional: Boolean = false
)

data class ConnectedAppInfo(
    val appName: String,
    val packageName: String,
    val category: String,
    val isFinancialBlocked: Boolean,
    val supportsDirectIntent: Boolean
)

data class VideoClipItem(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = durationMs
)

data class VideoCutSegment(
    val startMs: Long,
    val endMs: Long
)

enum class VideoQualityPreset(val label: String, val width: Int, val height: Int) {
    SD_480("480p", 854, 480),
    HD_720("720p HD", 1280, 720),
    FULL_HD_1080("1080p FHD", 1920, 1080)
}

data class VideoEditPlan(
    val summary: String,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val cutSegments: List<VideoCutSegment> = emptyList(),
    val overlayText: String = "",
    val subtitlesText: String = "",
    val reelsVerticalPreset: Boolean = false,
    val extractAudioOnly: Boolean = false,
    val mutedOriginalAudio: Boolean = false,
    val qualityPreset: VideoQualityPreset = VideoQualityPreset.HD_720
)

sealed interface AiUiState<out T> {
    data object Idle : AiUiState<Nothing>
    data object Loading : AiUiState<Nothing>
    data class Streaming(val partial: String) : AiUiState<Nothing>
    data class Success<T>(val data: T) : AiUiState<T>
    data class Error(val message: String) : AiUiState<Nothing>
}
