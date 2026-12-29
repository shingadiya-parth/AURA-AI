package com.example.aura.execution

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import com.example.aura.accessibility.AuraAccessibilityService
import com.example.aura.accessibility.ScreenCaptureService
import com.example.aura.ai.AuraAiBrain
import com.example.aura.core.AuraContainer
import com.example.aura.core.AuraTools
import com.example.aura.core.StepStatus
import com.example.aura.core.TaskStatus
import com.example.aura.core.ToolResult
import com.example.aura.data.AgentTaskEntity
import com.example.aura.data.AuraPreferences
import com.example.aura.data.AuraRepository
import com.example.aura.data.ReplyLanguage
import com.example.aura.data.TaskStepEntity
import com.example.aura.interaction.AndroidInteractionEngine
import com.example.aura.overlay.FloatingAssistantService
import com.example.aura.overlay.OrbMode
import com.example.aura.research.ResearchModeExecutor
import com.example.aura.research.ResearchPolicy
import com.example.aura.security.AgentSafetyPolicy
import com.example.aura.security.SecurityManager
import com.example.aura.security.VoiceConfirmChoice
import com.example.aura.voice.VoiceLanguageDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val TAG = "TaskExecutor"
private const val MAX_REACTIVE_STEPS = 30

private data class InstantAction(
    val title: String,
    val narration: String,
    val isMediaPlayback: Boolean = false,
    val run: suspend () -> Pair<Boolean, String>
)

class TaskExecutor(
    private val context: Context,
    private val repository: AuraRepository,
    private val preferences: AuraPreferences,
    private val aiBrain: AuraAiBrain,
    private val interactionEngine: AndroidInteractionEngine,
    private val securityManager: SecurityManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val researchExecutor = ResearchModeExecutor(
        context = context,
        repository = repository,
        aiBrain = aiBrain,
        interactionEngine = interactionEngine,
        securityManager = securityManager
    )
    private var executionJob: Job? = null

    private val _selectedTaskId = MutableStateFlow<Long?>(null)
    val selectedTaskId: StateFlow<Long?> = _selectedTaskId.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _lastTaskContext = MutableStateFlow("")
    val lastTaskContext: StateFlow<String> = _lastTaskContext.asStateFlow()

    private val _isMediaSessionActive = MutableStateFlow(false)
    val isMediaSessionActive: StateFlow<Boolean> = _isMediaSessionActive.asStateFlow()

    @Volatile
    private var pendingConfirmTaskId: Long? = null

    @Volatile
    private var pendingConfirmLocaleTag: String = ReplyLanguage.ENGLISH.tag

    fun selectTask(taskId: Long) {
        _selectedTaskId.value = taskId
    }

    fun hasWaitingConfirmation(): Boolean = pendingConfirmTaskId != null

    private fun showBubble(text: String, mode: OrbMode = OrbMode.WORKING) {
        if (Settings.canDrawOverlays(context)) {
            FloatingAssistantService.summonForWake(context, text, mode)
            FloatingAssistantService.showLiveAction(text, mode)
        }
    }

    private fun showResultBubble(text: String) {
        if (Settings.canDrawOverlays(context)) {
            FloatingAssistantService.showLiveResult(text)
        }
    }

    private fun speakNonBlocking(text: String, localeTag: String, enabled: Boolean) {
        if (!enabled || text.isBlank()) return
        AuraContainer.getOrNull()?.voiceEngine?.speak(text.take(240), localeTag)
    }

    private fun localizeName(ownerName: String, lang: ReplyLanguage): String {
        val clean = ownerName.trim().ifBlank { "Parth" }
        return when {
            lang == ReplyLanguage.GUJARATI && clean.equals("Parth", true) -> "પાર્થ"
            lang == ReplyLanguage.HINDI && clean.equals("Parth", true) -> "पार्थ"
            else -> clean
        }
    }

    private fun buildLocalizedDone(lang: ReplyLanguage, ownerName: String, summary: String): String {
        val name = localizeName(ownerName, lang)
        return when (lang) {
            ReplyLanguage.GUJARATI -> "$name, કામ પૂરું થઈ ગયું: $summary"
            ReplyLanguage.HINDI -> "$name, काम पूरा हो गया: $summary"
            ReplyLanguage.ENGLISH -> "Done, $name. $summary"
        }
    }

    private fun buildLocalizedConfirmPrompt(lang: ReplyLanguage, ownerName: String, reason: String, actionTitle: String): String {
        val name = localizeName(ownerName, lang)
        return when (lang) {
            ReplyLanguage.GUJARATI -> "$name, $reason માટે મંજૂરી આપશો? ($actionTitle). હા અથવા ના કહો."
            ReplyLanguage.HINDI -> "$name, क्या मैं $reason के लिए आगे बढ़ूँ? ($actionTitle). हाँ या नहीं कहें."
            ReplyLanguage.ENGLISH -> "$name, should I go ahead with $reason: $actionTitle? Say yes or no."
        }
    }

    private fun buildLocalizedPasswordPrompt(lang: ReplyLanguage, ownerName: String): String {
        val name = localizeName(ownerName, lang)
        return when (lang) {
            ReplyLanguage.GUJARATI -> "$name, અહીં પાસવર્ડ, PIN અથવા OTP જરૂરી છે. સુરક્ષા માટે તમે જાતે ટાઇપ કરો, હું રોકાઈ છું."
            ReplyLanguage.HINDI -> "$name, यहाँ पासवर्ड, PIN या OTP चाहिए। सुरक्षा के लिए कृपया खुद टाइप करें, मैं रुक गई हूँ।"
            ReplyLanguage.ENGLISH -> "$name, this step needs a password, PIN, or OTP. I have paused so you can type it safely."
        }
    }

    private fun buildLocalizedFailureAskPrompt(lang: ReplyLanguage, ownerName: String, lastMsg: String): String {
        val name = localizeName(ownerName, lang)
        return when (lang) {
            ReplyLanguage.GUJARATI -> "$name, મેં બે રસ્તા અજમાવ્યા પણ કામ ન થયું ($lastMsg). આગળ શું કરું?"
            ReplyLanguage.HINDI -> "$name, मैंने दूसरा तरीका भी आजमाया पर नहीं हुआ ($lastMsg). आगे क्या करूँ?"
            ReplyLanguage.ENGLISH -> "$name, I tried another way too, but it did not work ($lastMsg). How would you like to proceed?"
        }
    }

    private fun buildLocalizedCancelled(lang: ReplyLanguage, ownerName: String): String {
        val name = localizeName(ownerName, lang)
        return when (lang) {
            ReplyLanguage.GUJARATI -> "ઠીક છે $name, આ કામ રદ કર્યું."
            ReplyLanguage.HINDI -> "ठीक है $name, यह काम रद्द कर दिया।"
            ReplyLanguage.ENGLISH -> "Cancelled, $name."
        }
    }

    fun stopMediaPlayback() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
            }
        }.onFailure { Log.w(TAG, "Media pause key failed: ${it.message}") }
        _isMediaSessionActive.value = false
    }

    private fun isNeutralPackage(pkg: String): Boolean {
        val low = pkg.trim().lowercase()
        return low.isBlank() ||
            low == context.packageName.lowercase() ||
            low.contains("launcher") ||
            low == "com.android.systemui"
    }

    suspend fun startAutonomousTask(instruction: String, customDurationMinutes: Int? = null): Long {
        val rawClean = instruction.trim()
        if (rawClean.isEmpty()) return -1L

        val followUp = AgentSafetyPolicy.parseFollowUpCommand(rawClean)
        val previousContext = _lastTaskContext.value
        val activeInstruction = followUp.nextInstruction.trim()

        if (followUp.shouldStopPrevious) {
            stopMediaPlayback()
            executionJob?.cancel()
            pendingConfirmTaskId = null
            _selectedTaskId.value?.let { prevId ->
                val prevTask = repository.getTask(prevId)
                if (prevTask != null && !(runCatching { TaskStatus.valueOf(prevTask.status) }.getOrDefault(TaskStatus.PENDING)).isTerminal) {
                    repository.updateTask(
                        prevTask.copy(
                            status = TaskStatus.CANCELLED.name,
                            currentAction = "Stopped for follow-up",
                            pendingConfirmationPrompt = "",
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    repository.addLog(prevId, "INFO", "Stopped previous task for follow-up: $activeInstruction")
                }
            }
        }

        if (activeInstruction.isEmpty()) {
            emergencyStop()
            return -1L
        }

        // Permanent financial & OTP guard FIRST
        val sec = securityManager.checkCommand(activeInstruction)
        if (!sec.allowed) {
            val blockedId = repository.createTask(
                AgentTaskEntity(
                    title = activeInstruction.take(48),
                    instruction = securityManager.redactSensitiveText(activeInstruction),
                    status = TaskStatus.FAILED.name,
                    currentAction = "Blocked by Financial & OTP Protection",
                    lastError = sec.reason
                )
            )
            repository.addLog(blockedId, "SECURITY", sec.reason)
            repository.recordSecurityEvent(
                category = sec.category,
                target = sec.target,
                reason = sec.reason,
                actionTaken = "Refused autonomous task creation"
            )
            _selectedTaskId.value = blockedId
            _lastError.value = sec.reason
            val prefs = preferences.settingsFlow.first()
            val detected = VoiceLanguageDetector.detectLanguage(activeInstruction)
            showResultBubble("Blocked: ${sec.reason}")
            speakNonBlocking(sec.reason, detected.replyLanguage.tag, prefs.autoSpeakResponses)
            return blockedId
        }

        val prefs = preferences.settingsFlow.first()
        val detected = VoiceLanguageDetector.detectLanguage(activeInstruction)
        val replyLocaleTag = detected.replyLanguage.tag
        val maxMinutes = (customDurationMinutes ?: prefs.maxSessionMinutes).coerceIn(5, 60)
        val now = System.currentTimeMillis()
        val taskId = repository.createTask(
            AgentTaskEntity(
                title = activeInstruction.take(52),
                instruction = activeInstruction,
                status = TaskStatus.RUNNING.name,
                currentAction = "Acting on it...",
                maxDurationMinutes = maxMinutes,
                startedAtMs = now,
                updatedAtMs = now,
                deadlineMs = now + maxMinutes * 60_000L,
                progressPercent = 10
            )
        )
        _selectedTaskId.value = taskId
        _isPaused.value = false
        _lastError.value = null
        pendingConfirmTaskId = null
        _lastTaskContext.value = buildString {
            if (previousContext.isNotBlank()) append("Previous: $previousContext | ")
            append("Current: $activeInstruction")
        }.take(240)

        if (followUp.shouldStopPrevious) {
            repository.addLog(taskId, "INFO", "Follow-up task started after stopping previous task/media.")
        }

        val researchReq = ResearchPolicy.parseResearchCommand(activeInstruction)
        executionJob?.cancel()
        executionJob = scope.launch {
            if (researchReq != null) {
                researchExecutor.runResearch(
                    taskId = taskId,
                    request = researchReq,
                    ownerName = prefs.ownerName.trim().ifBlank { "Parth" },
                    detectedLang = detected.replyLanguage,
                    replyLocaleTag = replyLocaleTag,
                    autoSpeak = prefs.autoSpeakResponses,
                    isPaused = { _isPaused.value },
                    showBubble = ::showBubble,
                    showResultBubble = ::showResultBubble,
                    speakNonBlocking = ::speakNonBlocking,
                    pauseForUser = ::pauseForUser,
                    completeTask = ::completeTask,
                    failTask = ::failTask
                )
            } else {
                runInstantOrReactive(
                    taskId = taskId,
                    instruction = activeInstruction,
                    ownerName = prefs.ownerName.trim().ifBlank { "Parth" },
                    detectedLang = detected.replyLanguage,
                    replyLocaleTag = replyLocaleTag,
                    previousTaskContext = previousContext,
                    autoSpeak = prefs.autoSpeakResponses,
                    requireMsgConfirm = prefs.requireMessageConfirmation
                )
            }
        }
        return taskId
    }

    /**
     * Fast Android intents and direct Accessibility controls (<300ms) for simple tasks.
     * Strictly enforces App Access opt-in allowlist for app/browser/YouTube launches.
     */
    private fun matchInstantAction(instruction: String): InstantAction? {
        val low = instruction.trim().lowercase()
        val isCompound = listOf(" and ", " then ", " after ", " aur ", " pachi ", " પછી ", " और ").any { it in low }
        if (isCompound) return null

        val a11y = AuraAccessibilityService.instance

        // Fullscreen / Expand video command
        if (low.contains("full screen") || low.contains("fullscreen") || low.contains("full-screen") ||
            low.contains("bada screen") || low.contains("moti screen") || low.contains("ફુલ સ્ક્રીન")
        ) {
            if (a11y != null) {
                return InstantAction(
                    title = "Enter Full Screen",
                    narration = "Switching to full screen...",
                    run = {
                        a11y.tapByAnyKeyword(
                            listOf("full screen", "fullscreen", "enter fullscreen", "expand", "maximize", "full_screen")
                        )
                    }
                )
            }
        }

        // Back / Home / Scroll
        if (low == "back" || low == "go back" || low == "press back" || low == "pachhad" || low == "peeche jao") {
            if (a11y != null) return InstantAction("Press Back", "Going back...") { a11y.pressBackGlobal() }
        }
        if (low == "home" || low == "go home" || low == "home screen") {
            if (a11y != null) return InstantAction("Go Home", "Returning to Home...") { a11y.pressHomeGlobal() }
        }
        if (low.contains("scroll down") || low == "niche jao" || low == "neeche") {
            if (a11y != null) return InstantAction("Scroll Down", "Scrolling down...") { a11y.scroll("down") }
        }
        if (low.contains("scroll up") || low == "upar jao" || low == "upar") {
            if (a11y != null) return InstantAction("Scroll Up", "Scrolling up...") { a11y.scroll("up") }
        }

        // Media quick controls
        if (low == "skip ad" || low == "skip") {
            if (a11y != null) return InstantAction("Skip Ad", "Skipping...") { a11y.tapByAnyKeyword(listOf("skip ad", "skip ads", "skip")) }
        }
        if (low == "pause" || low == "pause video" || low == "pause music" || low == "stop video" || low == "stop music") {
            return InstantAction("Pause Media", "Pausing media...") {
                stopMediaPlayback()
                if (a11y != null) a11y.tapByAnyKeyword(listOf("pause", "stop"))
                true to "Paused media playback."
            }
        }
        if (low == "play" || low == "resume" || low == "play video") {
            if (a11y != null) return InstantAction("Play Media", "Playing...", isMediaPlayback = true) { a11y.tapByAnyKeyword(listOf("play", "resume")) }
        }

        // Instant open URL ("open google.com", "go to https://example.com")
        val urlMatch = Regex("^(?:open|go to|visit|navigate to)\\s+(https?://\\S+|[a-z0-9-]+\\.(?:com|org|net|in|io|dev|co)(?:/\\S*)?)$").find(low)
        if (urlMatch != null) {
            val rawUrl = urlMatch.groupValues[1].trim()
            val fullUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
            return InstantAction(
                title = "Open URL: $rawUrl",
                narration = "Opening $rawUrl...",
                run = {
                    val res = interactionEngine.executeTool(
                        taskId = 0L,
                        toolName = AuraTools.NAVIGATE_TO_URL,
                        argsJson = JSONObject().put("url", fullUrl).toString(),
                        enforceAppAccess = true
                    )
                    res.success to res.message
                }
            )
        }

        // Instant YouTube play or search
        val ytPlayMatch = Regex("^(?:play\\s+)(.+?)(?:\\s+on\\s+youtube)$|^youtube\\s+(?:pe|par|ma)\\s+(.+?)\\s+(?:play|vagad|lagao|bajao)$").find(low)
        if (ytPlayMatch != null) {
            val q = (ytPlayMatch.groupValues[1].ifBlank { ytPlayMatch.groupValues[2] }).trim()
            if (q.isNotBlank()) {
                return InstantAction(
                    title = "YouTube: $q",
                    narration = "Opening YouTube for \"$q\"...",
                    isMediaPlayback = true,
                    run = {
                        val res = interactionEngine.executeTool(
                            taskId = 0L,
                            toolName = AuraTools.SEARCH_WEB,
                            argsJson = JSONObject().put("query", q).put("platform", "youtube").toString(),
                            enforceAppAccess = true
                        )
                        res.success to res.message
                    }
                )
            }
        }

        val ytMatch = Regex("(?:search\\s+(?:on\\s+)?youtube\\s+(?:for\\s+)?|youtube\\s+(?:pe|par|ma|search)\\s+)(.+)").find(low)
        if (ytMatch != null) {
            val q = ytMatch.groupValues[1].replace(Regex("\\b(search|karo|kar|play|lagao|kholo)\\b"), "").trim()
            if (q.isNotBlank()) {
                return InstantAction(
                    title = "YouTube Search: $q",
                    narration = "Searching YouTube for \"$q\"...",
                    isMediaPlayback = AgentSafetyPolicy.isMediaPlaybackGoal(low),
                    run = {
                        val res = interactionEngine.executeTool(
                            taskId = 0L,
                            toolName = AuraTools.SEARCH_WEB,
                            argsJson = JSONObject().put("query", q).put("platform", "youtube").toString(),
                            enforceAppAccess = true
                        )
                        res.success to res.message
                    }
                )
            }
        }

        // Instant Google search
        val gMatch = Regex("(?:search\\s+(?:on\\s+)?google\\s+(?:for\\s+)?|google\\s+(?:pe|par|ma|search)\\s+)(.+)").find(low)
        if (gMatch != null) {
            val q = gMatch.groupValues[1].replace(Regex("\\b(search|karo|kar|dikhao)\\b"), "").trim()
            if (q.isNotBlank()) {
                return InstantAction(
                    title = "Google Search: $q",
                    narration = "Searching Google for \"$q\"...",
                    run = {
                        val res = interactionEngine.executeTool(
                            taskId = 0L,
                            toolName = AuraTools.SEARCH_WEB,
                            argsJson = JSONObject().put("query", q).put("platform", "google").toString(),
                            enforceAppAccess = true
                        )
                        res.success to res.message
                    }
                )
            }
        }

        // Instant single-app launch ("open YouTube", "open Chrome", "CapCut kholo")
        val openMatch = Regex("^(?:open|launch|start)\\s+([a-z0-9 ]{2,22})$|^([a-z0-9 ]{2,22})\\s+(?:kholo|khol|open karo|chalu karo)$").find(low)
        if (openMatch != null) {
            val appName = (openMatch.groupValues[1].ifBlank { openMatch.groupValues[2] }).trim()
            if (appName.isNotBlank() && !appName.contains(".")) {
                return InstantAction(
                    title = "Open $appName",
                    narration = "Opening $appName...",
                    run = {
                        val res = interactionEngine.executeTool(
                            taskId = 0L,
                            toolName = AuraTools.OPEN_APP,
                            argsJson = JSONObject().put("appName", appName).toString(),
                            enforceAppAccess = true
                        )
                        res.success to res.message
                    }
                )
            }
        }

        return null
    }

    private suspend fun runInstantOrReactive(
        taskId: Long,
        instruction: String,
        ownerName: String,
        detectedLang: ReplyLanguage,
        replyLocaleTag: String,
        previousTaskContext: String,
        autoSpeak: Boolean,
        requireMsgConfirm: Boolean
    ) {
        try {
            // 1. Fast-path Android intents for simple tasks
            val instant = matchInstantAction(instruction)
            if (instant != null) {
                showBubble(instant.narration, OrbMode.WORKING)
                val step = TaskStepEntity(
                    taskId = taskId,
                    orderIndex = 0,
                    title = instant.title,
                    toolName = "instant_intent",
                    argsJson = "{}",
                    expectedOutcome = instant.narration,
                    status = StepStatus.RUNNING.name
                )
                repository.replaceSteps(taskId, listOf(step))
                val (ok, msg) = instant.run()
                delay(450L)
                val verifySnap = AuraAccessibilityService.instance?.refreshSnapshot()
                val verificationNote = if (verifySnap != null) {
                    "Verified screen: ${verifySnap.packageName.ifBlank { "unknown" }} (${verifySnap.elements.size} elements)"
                } else {
                    "Intent dispatched (Accessibility unavailable for visual verify)"
                }
                val updated = repository.getSteps(taskId).firstOrNull()
                if (updated != null) {
                    repository.updateStep(
                        updated.copy(
                            status = if (ok) StepStatus.COMPLETED.name else StepStatus.FAILED.name,
                            resultMessage = msg,
                            verificationNote = verificationNote,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
                repository.addLog(taskId, if (ok) "INFO" else "WARN", "$msg • $verificationNote", "instant_intent")

                if (ok) {
                    if (instant.isMediaPlayback) {
                        _isMediaSessionActive.value = true
                    }
                    // For "play ... on youtube" when we only opened search, continue into the agent loop so it can actually tap the video!
                    val isSearchOnlyPlay = instant.isMediaPlayback && instruction.lowercase().startsWith("play ") && instruction.lowercase().contains("youtube")
                    if (!isSearchOnlyPlay) {
                        val doneMsg = buildLocalizedDone(detectedLang, ownerName, msg)
                        completeTask(taskId, doneMsg, replyLocaleTag, autoSpeak)
                        return
                    }
                    repository.addLog(taskId, "INFO", "YouTube opened; entering live loop to start playback.")
                } else {
                    // Stop immediately if blocked by App Access or security policy
                    val lowerMsg = msg.lowercase()
                    if (lowerMsg.contains("blocked") || lowerMsg.contains("turned off") || lowerMsg.contains("turn it on") || lowerMsg.contains("app access")) {
                        pauseForUser(taskId, msg, replyLocaleTag, autoSpeak, "App access required")
                        return
                    }
                    repository.addLog(taskId, "INFO", "Instant shortcut missed ($msg); switching to live screen agent.")
                }
            }

            // 2. Real-time Observe -> Decide -> Execute -> Verify Loop (max 30 steps)
            showBubble("Reading live screen...", OrbMode.THINKING)
            val recentHistory = mutableListOf<String>()
            val collectedSteps = repository.getSteps(taskId).toMutableList()
            val allowedApps = interactionEngine.getInstalledConnectedApps()
                .filter { !it.isFinancialBlocked && securityManager.isAppControlAllowed(it.packageName).allowed }
                .map { it.appName }

            var consecutiveFailures = 0
            var previousNeedsScreenshot = false
            var retryHint = ""

            for (turn in 0 until MAX_REACTIVE_STEPS) {
                val freshTask = repository.getTask(taskId) ?: return
                if (freshTask.status == TaskStatus.CANCELLED.name) return
                if (_isPaused.value || freshTask.status == TaskStatus.PAUSED.name) {
                    showBubble("Paused", OrbMode.IDLE)
                    return
                }

                // Observe live screen state
                val a11y = AuraAccessibilityService.instance
                val snapshot = a11y?.refreshSnapshot()
                if (snapshot?.isBlockedFinancialScreen == true) {
                    val reason = snapshot.blockReason.ifBlank { "Protected banking/OTP screen detected." }
                    repository.addLog(taskId, "SECURITY", reason)
                    failTask(taskId, reason)
                    showResultBubble("Stopped: $reason")
                    speakNonBlocking(reason, replyLocaleTag, autoSpeak)
                    return
                }

                val fgPkg = snapshot?.packageName.orEmpty()
                if (!isNeutralPackage(fgPkg)) {
                    val fgCheck = securityManager.isAppControlAllowed(fgPkg)
                    if (!fgCheck.allowed) {
                        val msg = fgCheck.reason
                        repository.addLog(taskId, if (fgCheck.category == "APP_ACCESS_DISABLED") "WARN" else "SECURITY", msg)
                        if (fgCheck.category == "APP_ACCESS_DISABLED") {
                            pauseForUser(taskId, msg, replyLocaleTag, autoSpeak, "App access OFF")
                        } else {
                            failTask(taskId, msg)
                            showResultBubble("Blocked: $msg")
                            speakNonBlocking(msg, replyLocaleTag, autoSpeak)
                        }
                        return
                    }
                }

                val rawScreenSummary = snapshot?.toCompactSummary(36)
                    ?: "Accessibility disabled or screen not readable yet."

                // Use screenshot ONLY when screen text is insufficient or recovery needs visual context
                val needShot = snapshot == null || snapshot.elements.size < 4 || previousNeedsScreenshot || consecutiveFailures >= 1
                val optionalShot = if (needShot && ScreenCaptureService.isSessionActive.value) {
                    repository.addLog(taskId, "INFO", "Screenshot attached (screen text insufficient).")
                    ScreenCaptureService.instance?.captureSingleFrame()
                } else {
                    null
                }

                // Ask Gemini for ONE next action as JSON
                val decision = aiBrain.decideNextAction(
                    instruction = instruction,
                    foregroundPackage = fgPkg,
                    screenSummary = rawScreenSummary,
                    installedApps = allowedApps,
                    recentActions = recentHistory,
                    localeTag = replyLocaleTag,
                    ownerName = ownerName,
                    previousTaskContext = previousTaskContext,
                    retryHint = retryHint,
                    optionalScreenshot = optionalShot
                )
                previousNeedsScreenshot = decision.needsScreenshot

                if (decision.keepMediaPlaying || AgentSafetyPolicy.isMediaPlaybackGoal(instruction)) {
                    _isMediaSessionActive.value = true
                }

                val progress = ((turn + 1).toFloat() / MAX_REACTIVE_STEPS * 80f + 12f).toInt().coerceIn(12, 95)
                if (decision.narration.isNotBlank()) {
                    showBubble(decision.narration, OrbMode.WORKING)
                    repository.updateTask(
                        freshTask.copy(
                            currentAction = decision.narration,
                            progressPercent = progress,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    TaskExecutionService.updateProgress(context, "AURA Acting ($progress%)", decision.narration, progress)
                }

                // Password / PIN / OTP pause — NEVER type secrets
                if (decision.needsUserInput ||
                    (decision.tool == AuraTools.TYPE_TEXT && AgentSafetyPolicy.isPasswordOrOtpPrompt("${decision.argsJson} ${decision.narration}"))
                ) {
                    val prompt = decision.spokenReply.ifBlank { buildLocalizedPasswordPrompt(detectedLang, ownerName) }
                    repository.addLog(taskId, "SECURITY", "Paused for manual password/PIN/OTP entry.")
                    pauseForUser(taskId, prompt, replyLocaleTag, autoSpeak, "Waiting for you to type")
                    return
                }

                // Final completion check — ALWAYS verify live screen before saying "done"
                if (decision.isDone || decision.tool == "done") {
                    val verifySnap = a11y?.refreshSnapshot()
                    val verifyLine = if (verifySnap != null) {
                        "Verified final screen: ${verifySnap.packageName.ifBlank { "unknown" }} (${verifySnap.elements.size} elements)"
                    } else {
                        "Completed without live accessibility snapshot"
                    }
                    repository.addLog(taskId, "INFO", verifyLine)
                    val finalMsg = decision.spokenReply.ifBlank {
                        buildLocalizedDone(detectedLang, ownerName, decision.narration.ifBlank { "Task completed." })
                    }
                    completeTask(taskId, finalMsg, replyLocaleTag, autoSpeak)
                    return
                }

                if (decision.tool == "ask_user") {
                    val prompt = decision.spokenReply.ifBlank { decision.narration }
                    pauseForUser(taskId, prompt, replyLocaleTag, autoSpeak, "Waiting for your input")
                    return
                }

                // Voice confirmation gate BEFORE sending, posting, deleting, buying, installing, or changing security settings
                val confirmReason = AgentSafetyPolicy.requiresConfirmation(
                    toolName = decision.tool,
                    argsJson = decision.argsJson,
                    narration = decision.narration,
                    aiRequiresConfirmation = decision.requiresConfirmation || (requireMsgConfirm && decision.tool == AuraTools.SEND_MESSAGE),
                    aiReason = decision.confirmationReason
                )
                if (confirmReason != null) {
                    val actionTitle = decision.narration.ifBlank { decision.tool }
                    val step = TaskStepEntity(
                        taskId = taskId,
                        orderIndex = collectedSteps.size,
                        title = actionTitle,
                        toolName = decision.tool,
                        argsJson = decision.argsJson,
                        expectedOutcome = "User approves $confirmReason",
                        status = StepStatus.WAITING.name,
                        requiresConfirmation = true
                    )
                    collectedSteps.add(step)
                    repository.replaceSteps(taskId, collectedSteps)
                    val prompt = decision.spokenReply.ifBlank {
                        buildLocalizedConfirmPrompt(detectedLang, ownerName, confirmReason, actionTitle)
                    }
                    pendingConfirmTaskId = taskId
                    pendingConfirmLocaleTag = replyLocaleTag
                    repository.addLog(taskId, "INFO", "Asking voice confirmation before $confirmReason: $actionTitle", decision.tool)
                    pauseForUser(taskId, prompt, replyLocaleTag, autoSpeak, "Waiting for voice confirmation")
                    return
                }

                // Execute EXACTLY ONE action
                val step = TaskStepEntity(
                    taskId = taskId,
                    orderIndex = collectedSteps.size,
                    title = decision.narration.ifBlank { decision.tool },
                    toolName = decision.tool,
                    argsJson = decision.argsJson,
                    expectedOutcome = decision.verificationCheck.ifBlank { decision.narration.ifBlank { "Action succeeds" } },
                    status = StepStatus.RUNNING.name
                )
                collectedSteps.add(step)
                repository.replaceSteps(taskId, collectedSteps)

                val result: ToolResult = interactionEngine.executeTool(
                    taskId = taskId,
                    toolName = decision.tool,
                    argsJson = decision.argsJson,
                    enforceAppAccess = true
                )

                // Short crisp settle wait so screen transitions are visible for verification
                delay(if (decision.tool == AuraTools.OPEN_APP || decision.tool == AuraTools.SEARCH_WEB || decision.tool == AuraTools.NAVIGATE_TO_URL) 650L else 350L)

                val afterSnap = a11y?.refreshSnapshot()
                val afterPkg = afterSnap?.packageName.orEmpty().ifBlank { "unknown" }
                val afterCount = afterSnap?.elements?.size ?: 0
                val verifyNote = "Screen: ${fgPkg.ifBlank { "unknown" }} -> $afterPkg ($afterCount elements)"

                if (result.blockedBySecurity) {
                    val lastIdx = collectedSteps.lastIndex
                    collectedSteps[lastIdx] = step.copy(
                        status = StepStatus.BLOCKED.name,
                        resultMessage = result.message,
                        verificationNote = verifyNote
                    )
                    repository.replaceSteps(taskId, collectedSteps)
                    repository.addLog(taskId, "SECURITY", result.message, decision.tool)
                    failTask(taskId, result.message)
                    showResultBubble("Blocked: ${result.message}")
                    speakNonBlocking(result.message, replyLocaleTag, autoSpeak)
                    return
                }

                val lastIdx = collectedSteps.lastIndex
                collectedSteps[lastIdx] = step.copy(
                    status = if (result.success) StepStatus.COMPLETED.name else StepStatus.FAILED.name,
                    resultMessage = result.message,
                    verificationNote = verifyNote,
                    updatedAtMs = System.currentTimeMillis()
                )
                repository.replaceSteps(taskId, collectedSteps)
                repository.addLog(
                    taskId,
                    if (result.success) "INFO" else "WARN",
                    "${result.message} • $verifyNote",
                    decision.tool
                )
                recentHistory.add(
                    "Turn ${turn + 1}: ${decision.tool}(${decision.argsJson}) -> ${if (result.success) "OK" else "FAIL"}: ${result.message.take(90)} | $verifyNote"
                )

                if (result.requiresUserAction) {
                    pauseForUser(taskId, result.message, replyLocaleTag, autoSpeak, "User action required")
                    return
                }

                if (result.success) {
                    consecutiveFailures = 0
                    retryHint = ""
                } else {
                    consecutiveFailures += 1
                    if (consecutiveFailures == 2) {
                        retryHint = "The last 2 attempts failed (${result.message}). Try a completely different way: scroll to reveal the control, use a different keyword, go back, or launch via intent."
                        previousNeedsScreenshot = true
                        repository.addLog(taskId, "INFO", "2 consecutive failures; trying another way.")
                    } else if (consecutiveFailures >= 3) {
                        val askPrompt = buildLocalizedFailureAskPrompt(detectedLang, ownerName, result.message.take(80))
                        repository.addLog(taskId, "WARN", "Paused after 3 failures to ask $ownerName.")
                        pauseForUser(taskId, askPrompt, replyLocaleTag, autoSpeak, "Needs your help")
                        return
                    }
                }
            }

            val summary = buildLocalizedDone(
                detectedLang,
                ownerName,
                "Reached the 30-step safety limit after ${collectedSteps.size} actions. Please check the screen."
            )
            completeTask(taskId, summary, replyLocaleTag, autoSpeak)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Reactive task failed", e)
            val err = e.localizedMessage ?: "Failed to execute command."
            failTask(taskId, err)
            showResultBubble("Error: ${err.take(90)}")
        }
    }

    private suspend fun pauseForUser(
        taskId: Long,
        prompt: String,
        localeTag: String,
        autoSpeak: Boolean,
        actionLabel: String
    ) {
        val task = repository.getTask(taskId) ?: return
        repository.updateTask(
            task.copy(
                status = TaskStatus.WAITING_FOR_USER.name,
                pendingConfirmationPrompt = prompt,
                currentAction = actionLabel,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        showResultBubble(prompt)
        speakNonBlocking(prompt, localeTag, autoSpeak)
        TaskExecutionService.dismiss(context)
    }

    private suspend fun completeTask(taskId: Long, finalReport: String, localeTag: String, autoSpeak: Boolean) {
        val task = repository.getTask(taskId) ?: return
        repository.updateTask(
            task.copy(
                status = TaskStatus.COMPLETED.name,
                progressPercent = 100,
                currentAction = "Done",
                pendingConfirmationPrompt = "",
                finalReport = finalReport,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        repository.addLog(taskId, "INFO", "Completed: $finalReport")
        showResultBubble(finalReport)
        speakNonBlocking(finalReport, localeTag, autoSpeak)
        TaskExecutionService.dismiss(context)
    }

    private suspend fun failTask(taskId: Long, reason: String) {
        _lastError.value = reason
        val task = repository.getTask(taskId)
        if (task != null) {
            repository.updateTask(
                task.copy(
                    status = TaskStatus.FAILED.name,
                    lastError = reason,
                    currentAction = "Stopped",
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
        TaskExecutionService.dismiss(context)
    }

    fun handleVoiceConfirmation(choice: VoiceConfirmChoice): Boolean {
        val taskId = pendingConfirmTaskId ?: return false
        return when (choice) {
            VoiceConfirmChoice.APPROVE -> {
                pendingConfirmTaskId = null
                approveCurrentStep(taskId)
                true
            }
            VoiceConfirmChoice.DENY -> {
                pendingConfirmTaskId = null
                denyCurrentStep(taskId)
                true
            }
            VoiceConfirmChoice.NONE -> false
        }
    }

    fun approveCurrentStep(taskId: Long? = _selectedTaskId.value) {
        val id = taskId ?: return
        pendingConfirmTaskId = null
        scope.launch {
            val prefs = preferences.settingsFlow.first()
            val ownerName = prefs.ownerName.trim().ifBlank { "Parth" }
            val localeTag = pendingConfirmLocaleTag.ifBlank { prefs.activeReplyLanguage.tag }
            val lang = when {
                localeTag.startsWith("gu", true) -> ReplyLanguage.GUJARATI
                localeTag.startsWith("hi", true) -> ReplyLanguage.HINDI
                else -> ReplyLanguage.ENGLISH
            }
            val waiting = repository.getSteps(id).firstOrNull { it.status == StepStatus.WAITING.name }
            if (waiting != null) {
                showBubble("Executing approved action...", OrbMode.WORKING)
                val res = interactionEngine.executeTool(id, waiting.toolName, waiting.argsJson, enforceAppAccess = true)
                delay(450L)
                val verifySnap = AuraAccessibilityService.instance?.refreshSnapshot()
                val verifyNote = if (verifySnap != null) {
                    "Verified screen: ${verifySnap.packageName} (${verifySnap.elements.size} elements)"
                } else {
                    "Action dispatched"
                }
                repository.updateStep(
                    waiting.copy(
                        isConfirmedByUser = true,
                        status = if (res.success) StepStatus.COMPLETED.name else StepStatus.FAILED.name,
                        resultMessage = res.message,
                        verificationNote = verifyNote,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                repository.addLog(id, "INFO", "User approved: ${res.message} • $verifyNote", waiting.toolName)
                val doneMsg = buildLocalizedDone(lang, ownerName, res.message)
                completeTask(id, doneMsg, localeTag, prefs.autoSpeakResponses)
            }
        }
    }

    fun denyCurrentStep(taskId: Long? = _selectedTaskId.value) {
        val id = taskId ?: return
        pendingConfirmTaskId = null
        scope.launch {
            val prefs = preferences.settingsFlow.first()
            val ownerName = prefs.ownerName.trim().ifBlank { "Parth" }
            val localeTag = pendingConfirmLocaleTag.ifBlank { prefs.activeReplyLanguage.tag }
            val lang = when {
                localeTag.startsWith("gu", true) -> ReplyLanguage.GUJARATI
                localeTag.startsWith("hi", true) -> ReplyLanguage.HINDI
                else -> ReplyLanguage.ENGLISH
            }
            val task = repository.getTask(id) ?: return@launch
            val waiting = repository.getSteps(id).firstOrNull { it.status == StepStatus.WAITING.name }
            if (waiting != null) {
                repository.updateStep(waiting.copy(status = StepStatus.SKIPPED.name, resultMessage = "Cancelled by user"))
            }
            val cancelMsg = buildLocalizedCancelled(lang, ownerName)
            repository.updateTask(
                task.copy(
                    status = TaskStatus.CANCELLED.name,
                    currentAction = "Cancelled",
                    pendingConfirmationPrompt = "",
                    finalReport = cancelMsg,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            repository.addLog(id, "INFO", "User declined confirmation prompt.")
            showResultBubble(cancelMsg)
            speakNonBlocking(cancelMsg, localeTag, prefs.autoSpeakResponses)
            TaskExecutionService.dismiss(context)
        }
    }

    fun pause(taskId: Long? = _selectedTaskId.value) {
        _isPaused.value = true
        executionJob?.cancel()
        val id = taskId ?: return
        scope.launch {
            val task = repository.getTask(id) ?: return@launch
            if (!(runCatching { TaskStatus.valueOf(task.status) }.getOrDefault(TaskStatus.PENDING)).isTerminal) {
                repository.updateTask(task.copy(status = TaskStatus.PAUSED.name, currentAction = "Paused", updatedAtMs = System.currentTimeMillis()))
            }
            showBubble("Paused", OrbMode.IDLE)
            TaskExecutionService.dismiss(context)
        }
    }

    fun resume(taskId: Long? = _selectedTaskId.value) {
        val id = taskId ?: return
        scope.launch {
            val task = repository.getTask(id) ?: return@launch
            startAutonomousTask(task.instruction, task.maxDurationMinutes)
        }
    }

    fun retry(taskId: Long? = _selectedTaskId.value) {
        val id = taskId ?: return
        scope.launch {
            val task = repository.getTask(id) ?: return@launch
            startAutonomousTask(task.instruction, task.maxDurationMinutes)
        }
    }

    fun emergencyStop(taskId: Long? = _selectedTaskId.value) {
        _isPaused.value = true
        pendingConfirmTaskId = null
        executionJob?.cancel()
        stopMediaPlayback()
        TaskExecutionService.dismiss(context)
        showBubble("Stopped", OrbMode.IDLE)
        val id = taskId ?: return
        scope.launch {
            val task = repository.getTask(id) ?: return@launch
            if (!(runCatching { TaskStatus.valueOf(task.status) }.getOrDefault(TaskStatus.PENDING)).isTerminal) {
                repository.updateTask(
                    task.copy(
                        status = TaskStatus.CANCELLED.name,
                        currentAction = "Emergency stopped",
                        pendingConfirmationPrompt = "",
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                repository.addLog(id, "WARN", "Emergency Stop activated by user.")
            }
        }
    }
}
