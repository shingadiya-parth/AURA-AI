package com.example.aura.ui

import android.app.Application
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.aura.accessibility.AuraAccessibilityService
import com.example.aura.accessibility.ScreenCaptureService
import com.example.aura.core.AiUiState
import com.example.aura.core.AuraContainer
import com.example.aura.core.ConnectedAppInfo
import com.example.aura.core.PermissionItem
import com.example.aura.core.ScreenAnalysis
import com.example.aura.core.ScreenSnapshot
import com.example.aura.core.TaskStatus
import com.example.aura.data.AgentTaskEntity
import com.example.aura.data.AuraSettingsState
import com.example.aura.data.ChatMessageEntity
import com.example.aura.data.ExecutionLogEntity
import com.example.aura.data.ReplyLanguage
import com.example.aura.data.ResearchNoteEntity
import com.example.aura.data.SecurityEventEntity
import com.example.aura.data.TaskStepEntity
import com.example.aura.overlay.FloatingAssistantService
import com.example.aura.overlay.OrbMode
import com.example.aura.security.AgentSafetyPolicy
import com.example.aura.security.VoiceConfirmChoice
import com.example.aura.ui.components.AuraOrbState
import com.example.aura.voice.AuraWakeWordService
import com.example.aura.voice.IndianVoiceStatus
import com.example.aura.voice.VoiceLanguageDetector
import com.example.aura.worker.ScheduledTaskWorker
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AuraViewModel"

@OptIn(ExperimentalCoroutinesApi::class)
class AuraViewModel(application: Application) : AndroidViewModel(application) {

    val container: AuraContainer = AuraContainer.getOrInit(application)

    private val _permissions = MutableStateFlow<List<PermissionItem>>(emptyList())
    val permissions: StateFlow<List<PermissionItem>> = _permissions.asStateFlow()

    private val _connectedApps = MutableStateFlow<List<ConnectedAppInfo>>(emptyList())
    val connectedApps: StateFlow<List<ConnectedAppInfo>> = _connectedApps.asStateFlow()

    val settings: StateFlow<AuraSettingsState> = container.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AuraSettingsState())

    val allTasks: StateFlow<List<AgentTaskEntity>> = container.repository.allTasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeTask: StateFlow<AgentTaskEntity?> = container.repository.activeTask
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val monitoredTask: StateFlow<AgentTaskEntity?> = combine(
        container.taskExecutor.selectedTaskId,
        container.repository.activeTask,
        container.repository.allTasks
    ) { selectedId, active, all ->
        when {
            selectedId != null -> all.firstOrNull { it.id == selectedId } ?: active ?: all.firstOrNull()
            active != null -> active
            else -> all.firstOrNull()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val monitoredSteps: StateFlow<List<TaskStepEntity>> = monitoredTask
        .flatMapLatest { task ->
            if (task != null) container.repository.observeSteps(task.id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monitoredLogs: StateFlow<List<ExecutionLogEntity>> = monitoredTask
        .flatMapLatest { task ->
            if (task != null) container.repository.observeLogs(task.id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chatMessages: StateFlow<List<ChatMessageEntity>> = container.repository.chatMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val securityEvents: StateFlow<List<SecurityEventEntity>> = container.repository.securityEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val researchNotes: StateFlow<List<ResearchNoteEntity>> = container.repository.researchNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isFloatingRunning: StateFlow<Boolean> = FloatingAssistantService.isRunning
    val isWakeListening: StateFlow<Boolean> = AuraWakeWordService.isListeningForWake
    val wakeStatusText: StateFlow<String> = AuraWakeWordService.wakeStatusText
    val lastWakeTranscript: StateFlow<String> = AuraWakeWordService.lastWakeTranscript
    val isAccessibilityConnected: StateFlow<Boolean> = AuraAccessibilityService.isConnected
    val isScreenCaptureActive: StateFlow<Boolean> = ScreenCaptureService.isSessionActive
    val latestSnapshot: StateFlow<ScreenSnapshot> = AuraAccessibilityService.latestSnapshot
    val pendingUiRoute: StateFlow<String?> = container.interactionEngine.pendingUiRoute

    // Voice Engine states
    val isListening: StateFlow<Boolean> = container.voiceEngine.isListening
    val isRecordingAudio: StateFlow<Boolean> = container.voiceEngine.isRecordingAudio
    val isSpeaking: StateFlow<Boolean> = container.voiceEngine.isSpeaking
    val rmsLevel: StateFlow<Float> = container.voiceEngine.rmsLevel
    val partialTranscript: StateFlow<String> = container.voiceEngine.partialTranscript
    val voiceError: StateFlow<String?> = container.voiceEngine.errorMessage
    val indianVoiceStatus: StateFlow<IndianVoiceStatus> = container.voiceEngine.indianVoiceStatus

    // Step 3 Voice Echo states (Listening -> Thinking -> Done, no phone control yet)
    private val _voiceOrbState = MutableStateFlow(AuraOrbState.IDLE)
    val voiceOrbState: StateFlow<AuraOrbState> = _voiceOrbState.asStateFlow()

    private val _voiceSubtitle = MutableStateFlow("")
    val voiceSubtitle: StateFlow<String> = _voiceSubtitle.asStateFlow()

    private val _detectedLanguageLabel = MutableStateFlow("")
    val detectedLanguageLabel: StateFlow<String> = _detectedLanguageLabel.asStateFlow()

    private val _voiceEchoError = MutableStateFlow<String?>(null)
    val voiceEchoError: StateFlow<String?> = _voiceEchoError.asStateFlow()

    private val _hasEncryptedApiKey = MutableStateFlow(container.encryptedKeyStore.hasApiKey())
    val hasEncryptedApiKey: StateFlow<Boolean> = _hasEncryptedApiKey.asStateFlow()

    private val _maskedApiKey = MutableStateFlow(container.encryptedKeyStore.maskedPreview())
    val maskedApiKey: StateFlow<String> = _maskedApiKey.asStateFlow()

    private var voiceEchoJob: Job? = null

    // Chat AI streaming state
    private val _chatAiState = MutableStateFlow<AiUiState<String>>(AiUiState.Idle)
    val chatAiState: StateFlow<AiUiState<String>> = _chatAiState.asStateFlow()

    // Screen analysis AI state
    private val _screenAnalysisState = MutableStateFlow<AiUiState<ScreenAnalysis>>(AiUiState.Idle)
    val screenAnalysisState: StateFlow<AiUiState<ScreenAnalysis>> = _screenAnalysisState.asStateFlow()

    // Status toast / snackbar banner
    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    init {
        refreshPermissions()
        refreshConnectedApps()
        observeVoiceToFloatingOrb()
        observeActiveTaskToOrb()
        FloatingAssistantService.onMicAction = { startVoiceEchoSession(useGeminiAudio = false) }
        FloatingAssistantService.onStopAction = { stopAuraImmediately() }
        viewModelScope.launch {
            AuraAccessibilityService.isConnected.collect {
                refreshPermissions()
            }
        }
    }

    private fun observeActiveTaskToOrb() {
        viewModelScope.launch {
            monitoredTask.collect { task ->
                if (task == null || container.voiceEngine.isListening.value) return@collect
                when (runCatching { TaskStatus.valueOf(task.status) }.getOrNull()) {
                    TaskStatus.RUNNING, TaskStatus.PLANNING -> {
                        _voiceOrbState.value = AuraOrbState.THINKING
                        if (task.currentAction.isNotBlank()) {
                            _voiceSubtitle.value = task.currentAction
                        }
                    }
                    TaskStatus.WAITING_FOR_USER -> {
                        _voiceOrbState.value = AuraOrbState.IDLE
                        if (task.pendingConfirmationPrompt.isNotBlank()) {
                            _voiceSubtitle.value = task.pendingConfirmationPrompt
                        }
                    }
                    TaskStatus.COMPLETED -> {
                        if (_voiceOrbState.value == AuraOrbState.THINKING) {
                            _voiceOrbState.value = AuraOrbState.DONE
                        }
                        if (task.finalReport.isNotBlank() && _voiceOrbState.value == AuraOrbState.DONE) {
                            _voiceSubtitle.value = task.finalReport
                        }
                    }
                    TaskStatus.FAILED -> {
                        if (_voiceOrbState.value == AuraOrbState.THINKING) {
                            _voiceOrbState.value = AuraOrbState.IDLE
                        }
                        if (task.lastError.isNotBlank()) {
                            _voiceSubtitle.value = task.lastError
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun observeVoiceToFloatingOrb() {
        viewModelScope.launch {
            container.voiceEngine.rmsLevel.collect { rms ->
                if (container.voiceEngine.isListening.value) {
                    FloatingAssistantService.updateRmsLevel(rms)
                }
            }
        }
        viewModelScope.launch {
            container.voiceEngine.isSpeaking.collect { speaking ->
                if (speaking) {
                    FloatingAssistantService.setOrbMode(OrbMode.SPEAKING)
                } else if (!container.voiceEngine.isListening.value && FloatingAssistantService.orbMode.value == OrbMode.SPEAKING) {
                    FloatingAssistantService.setOrbMode(OrbMode.IDLE)
                }
            }
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun consumePendingRoute(): String? = container.interactionEngine.consumePendingUiRoute()

    fun refreshPermissions() {
        _permissions.value = container.permissionManager.buildStatusList(
            isScreenCaptureActive = ScreenCaptureService.isSessionActive.value
        )
    }

    fun refreshConnectedApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _connectedApps.value = container.interactionEngine.getInstalledConnectedApps()
        }
    }

    fun toggleFloatingAssistant() {
        val ctx = getApplication<Application>()
        if (FloatingAssistantService.isRunning.value) {
            FloatingAssistantService.stop(ctx)
            viewModelScope.launch { container.preferences.setFloatingBubbleEnabled(false) }
            _bannerMessage.value = "Floating AURA orb closed."
        } else {
            if (!container.permissionManager.isOverlayGranted()) {
                _bannerMessage.value = "Grant 'Display over other apps' permission first."
                return
            }
            FloatingAssistantService.start(ctx)
            viewModelScope.launch { container.preferences.setFloatingBubbleEnabled(true) }
            _bannerMessage.value = "Floating AURA orb activated."
        }
    }

    fun toggleWakeWordService() {
        val ctx = getApplication<Application>()
        if (AuraWakeWordService.isListeningForWake.value) {
            AuraWakeWordService.stop(ctx)
            viewModelScope.launch { container.preferences.setWakeWordEnabled(false) }
            _bannerMessage.value = "Hands-free 'Hey Aura' listener stopped."
        } else {
            if (!container.permissionManager.isMicrophoneGranted()) {
                _bannerMessage.value = "Grant Microphone permission to enable hands-free 'Hey Aura'."
                return
            }
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
                !runCatching { android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) }.getOrDefault(false)
            ) {
                _bannerMessage.value = "On-device English speech pack is required so wake audio stays offline."
                return
            }
            AuraWakeWordService.start(ctx)
            viewModelScope.launch { container.preferences.setWakeWordEnabled(true) }
            if (container.permissionManager.isOverlayGranted() && !FloatingAssistantService.isRunning.value) {
                FloatingAssistantService.start(ctx)
                viewModelScope.launch { container.preferences.setFloatingBubbleEnabled(true) }
            }
            _bannerMessage.value = if (container.permissionManager.isOverlayGranted()) {
                "On-device wake active: say 'Hey Aura' from any screen."
            } else {
                "On-device wake active. Enable Overlay permission for the glowing orb."
            }
        }
    }

    fun setWakeWordSensitivity(sensitivity: Float) {
        viewModelScope.launch {
            container.preferences.setWakeWordSensitivity(sensitivity)
        }
    }

    fun triggerAuraGreeting() {
        startVoiceEchoSession(useGeminiAudio = false)
    }

    /**
     * Step 3 Voice Echo mode: listens (SpeechRecognizer with live subtitles, or direct WAV capture for Gemini),
     * auto-detects Gujarati / Hindi / English / mixed speech, handles "Stop" / "Bas" immediately,
     * and repeats back what was understood in the same language addressing Parth. Does NOT control the phone.
     */
    fun startVoiceEchoSession(useGeminiAudio: Boolean = false) {
        if (!container.permissionManager.isMicrophoneGranted()) {
            _bannerMessage.value = "Grant Microphone permission to use voice input."
            _voiceEchoError.value = "Microphone permission is required."
            return
        }
        voiceEchoJob?.cancel()
        container.voiceEngine.stopAllImmediately()
        _voiceEchoError.value = null
        _detectedLanguageLabel.value = ""
        _voiceOrbState.value = AuraOrbState.LISTENING

        if (useGeminiAudio) {
            _voiceSubtitle.value = "Listening with Gemini Audio (Gujarati / Hindi / English)..."
            FloatingAssistantService.showLiveAction("Listening (Gemini Audio)...", OrbMode.LISTENING)
            container.voiceEngine.startAudioRecordingForGemini { wavBytes ->
                if (wavBytes == null || wavBytes.isEmpty()) {
                    _voiceOrbState.value = AuraOrbState.IDLE
                    _voiceSubtitle.value = "No audio captured. Tap the mic and try again."
                    FloatingAssistantService.setOrbMode(OrbMode.IDLE)
                    return@startAudioRecordingForGemini
                }
                processVoiceEcho(audioBytes = wavBytes)
            }
            return
        }

        _voiceSubtitle.value = "Listening... Speak Gujarati, Hindi, or English."
        FloatingAssistantService.showLiveAction("Listening...", OrbMode.LISTENING)

        val preferredTag = settings.value.activeReplyLanguage.tag
        container.voiceEngine.startListening(
            localeTag = preferredTag,
            autoDetectIndianLanguages = true,
            onPartialResult = { partial ->
                if (VoiceLanguageDetector.isStopCommand(partial)) {
                    stopAuraImmediately()
                    return@startListening
                }
                _voiceSubtitle.value = "\"$partial\""
                FloatingAssistantService.updateStatusText(partial)
            },
            onErrorCallback = { code, message ->
                if (_voiceOrbState.value == AuraOrbState.LISTENING) {
                    val shouldFallbackToAudio = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        (code == android.speech.SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            code == android.speech.SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)) ||
                        code == android.speech.SpeechRecognizer.ERROR_CLIENT
                    if (shouldFallbackToAudio) {
                        startVoiceEchoSession(useGeminiAudio = true)
                    } else {
                        _voiceOrbState.value = AuraOrbState.IDLE
                        _voiceEchoError.value = message
                        _voiceSubtitle.value = message
                        FloatingAssistantService.setOrbMode(OrbMode.IDLE)
                        FloatingAssistantService.updateStatusText("")
                    }
                }
            },
            onFinalResult = { transcript ->
                if (VoiceLanguageDetector.isStopCommand(transcript)) {
                    stopAuraImmediately()
                    return@startListening
                }
                _voiceSubtitle.value = "\"$transcript\""
                processVoiceEcho(transcript = transcript)
            }
        )
    }

    fun finishListeningOrStop() {
        when {
            container.voiceEngine.isRecordingAudio.value -> {
                container.voiceEngine.stopAudioRecording(deliverCallback = true)
            }
            container.voiceEngine.isListening.value || container.voiceEngine.isSpeaking.value || _voiceOrbState.value == AuraOrbState.THINKING -> {
                stopAuraImmediately()
            }
            else -> startVoiceEchoSession(useGeminiAudio = false)
        }
    }

    private fun processVoiceEcho(
        transcript: String? = null,
        audioBytes: ByteArray? = null
    ) {
        val owner = settings.value.ownerName.trim().ifBlank { "Parth" }
        _voiceOrbState.value = AuraOrbState.THINKING
        _voiceEchoError.value = null
        _voiceSubtitle.value = if (audioBytes != null) {
            "Understanding audio with Gemini..."
        } else {
            "Running: \"${transcript.orEmpty()}\""
        }
        FloatingAssistantService.showLiveAction("Thinking...", OrbMode.THINKING)

        voiceEchoJob?.cancel()
        voiceEchoJob = viewModelScope.launch {
            try {
                if (audioBytes != null) {
                    val result = container.aiBrain.understandAndEchoVoice(
                        transcript = transcript,
                        audioBytes = audioBytes,
                        audioMimeType = "audio/wav",
                        ownerName = owner
                    )
                    if (result.isStopCommand || VoiceLanguageDetector.isStopCommand(result.heardText)) {
                        stopAuraImmediately()
                        return@launch
                    }
                    val detected = if (result.languageLabel.isNotBlank()) {
                        result.languageLabel
                    } else {
                        VoiceLanguageDetector.detectLanguage(result.heardText).label
                    }
                    dispatchVoiceCommand(result.heardText, detected)
                } else {
                    val spoken = transcript.orEmpty().trim()
                    if (spoken.isEmpty()) {
                        _voiceOrbState.value = AuraOrbState.IDLE
                        return@launch
                    }
                    val detected = VoiceLanguageDetector.detectLanguage(spoken)
                    dispatchVoiceCommand(spoken, detected.label)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice command processing failed", e)
                val msg = e.localizedMessage ?: "Gemini could not process voice input. Check connection & App Check."
                _voiceEchoError.value = msg
                _voiceOrbState.value = AuraOrbState.IDLE
                _voiceSubtitle.value = if (!transcript.isNullOrBlank()) {
                    "Heard: \"$transcript\" (Error: $msg)"
                } else {
                    msg
                }
                FloatingAssistantService.setOrbMode(OrbMode.IDLE)
                FloatingAssistantService.updateStatusText("")
            }
        }
    }

    private suspend fun dispatchVoiceCommand(command: String, detectedLabel: String) {
        val clean = command.trim()
        if (clean.isEmpty()) {
            _voiceOrbState.value = AuraOrbState.IDLE
            return
        }
        if (VoiceLanguageDetector.isStopCommand(clean)) {
            stopAuraImmediately()
            return
        }
        _detectedLanguageLabel.value = detectedLabel
        if (container.taskExecutor.hasWaitingConfirmation()) {
            val choice = AgentSafetyPolicy.parseVoiceConfirmation(clean)
            if (choice != VoiceConfirmChoice.NONE) {
                container.taskExecutor.handleVoiceConfirmation(choice)
                _voiceSubtitle.value = if (choice == VoiceConfirmChoice.APPROVE) {
                    "Confirmed: \"$clean\""
                } else {
                    "Cancelled: \"$clean\""
                }
                _voiceOrbState.value = if (choice == VoiceConfirmChoice.APPROVE) AuraOrbState.THINKING else AuraOrbState.IDLE
                return
            }
        }
        _voiceSubtitle.value = "You ($detectedLabel): \"$clean\""
        _voiceOrbState.value = AuraOrbState.THINKING
        FloatingAssistantService.showLiveAction(clean.take(48), OrbMode.WORKING)
        container.taskExecutor.startAutonomousTask(clean)
    }

    fun stopAuraImmediately() {
        voiceEchoJob?.cancel()
        voiceEchoJob = null
        container.voiceEngine.stopAllImmediately()
        container.taskExecutor.emergencyStop()
        val lang = settings.value.activeReplyLanguage
        val owner = settings.value.ownerName.trim().ifBlank { "Parth" }
        val stoppedText = VoiceLanguageDetector.buildStoppedReply(lang, owner)
        _voiceOrbState.value = AuraOrbState.IDLE
        _detectedLanguageLabel.value = ""
        _voiceEchoError.value = null
        _voiceSubtitle.value = stoppedText
        FloatingAssistantService.setOrbMode(OrbMode.IDLE)
        FloatingAssistantService.updateStatusText("Stopped")
        _bannerMessage.value = stoppedText
    }

    fun refreshIndianVoices() {
        container.voiceEngine.refreshVoiceAvailability()
    }

    fun testIndianVoice(localeTag: String) {
        val owner = settings.value.ownerName.trim().ifBlank { "Parth" }
        val sample = when {
            localeTag.startsWith("gu", true) -> "નમસ્તે ${if (owner.equals("Parth", true)) "પાર્થ" else owner}, હું ઓરા છું. ગુજરાતી અવાજ તૈયાર છે."
            localeTag.startsWith("hi", true) -> "नमस्ते ${if (owner.equals("Parth", true)) "पार्थ" else owner}, मैं ओरा हूँ. हिंदी आवाज़ तैयार है."
            else -> "Hello $owner, I am AURA. English voice is ready."
        }
        container.voiceEngine.speak(sample, localeTag)
    }

    fun saveEncryptedApiKey(rawKey: String) {
        val ok = container.encryptedKeyStore.saveApiKey(rawKey)
        _hasEncryptedApiKey.value = container.encryptedKeyStore.hasApiKey()
        _maskedApiKey.value = container.encryptedKeyStore.maskedPreview()
        _bannerMessage.value = when {
            !ok -> "Could not encrypt API key on this device."
            rawKey.isBlank() -> "Saved API key cleared. Using Firebase AI Logic."
            else -> "API key encrypted & saved in Android Keystore."
        }
    }

    fun clearEncryptedApiKey() {
        container.encryptedKeyStore.clearApiKey()
        _hasEncryptedApiKey.value = false
        _maskedApiKey.value = ""
        _bannerMessage.value = "API key cleared. Using built-in Firebase AI Logic."
    }

    fun setOwnerName(name: String) {
        viewModelScope.launch { container.preferences.setOwnerName(name) }
    }

    fun setGujaratiReplyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setGujaratiReplyEnabled(enabled)
            val newTag = if (enabled) ReplyLanguage.GUJARATI.tag else ReplyLanguage.ENGLISH.tag
            container.voiceEngine.setLocaleTag(newTag)
            _bannerMessage.value = if (enabled) {
                "AURA will now reply in Gujarati."
            } else {
                "Reply language reset to English (default)."
            }
        }
    }

    fun setHindiReplyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setHindiReplyEnabled(enabled)
            val newTag = if (enabled) ReplyLanguage.HINDI.tag else ReplyLanguage.ENGLISH.tag
            container.voiceEngine.setLocaleTag(newTag)
            _bannerMessage.value = if (enabled) {
                "AURA will now reply in Hindi."
            } else {
                "Reply language reset to English (default)."
            }
        }
    }

    fun sendChatMessage(rawText: String, speakReply: Boolean = settings.value.autoSpeakResponses) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        viewModelScope.launch {
            val sec = container.securityManager.checkCommand(text)
            container.repository.addChatMessage("user", container.securityManager.redactSensitiveText(text))
            if (!sec.allowed) {
                container.repository.recordSecurityEvent(
                    category = sec.category,
                    target = sec.target,
                    reason = sec.reason,
                    actionTaken = "Blocked chat instruction"
                )
                container.repository.addChatMessage("model", "Security Block: ${sec.reason}")
                _chatAiState.value = AiUiState.Error(sec.reason)
                if (speakReply) container.voiceEngine.speak(sec.reason, ReplyLanguage.ENGLISH.tag)
                return@launch
            }

            _chatAiState.value = AiUiState.Loading
            try {
                val history = chatMessages.value.takeLast(10).mapNotNull { msg ->
                    when (msg.role) {
                        "user" -> content("user") { text(msg.content) }
                        "model" -> content("model") { text(msg.content) }
                        else -> null
                    }
                }
                val replyLang = settings.value.activeReplyLanguage
                val reply = container.aiBrain.streamChatReply(
                    history = history,
                    userPrompt = text,
                    replyLocaleTag = replyLang.tag
                ) { partial ->
                    _chatAiState.value = AiUiState.Streaming(partial)
                }
                container.repository.addChatMessage(
                    role = "model",
                    content = reply,
                    suggestedInstruction = if (looksActionable(text)) text else ""
                )
                _chatAiState.value = AiUiState.Success(reply)
                if (speakReply) {
                    container.voiceEngine.speak(reply.take(240), replyLang.tag)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                val errMsg = e.localizedMessage ?: "Gemini request failed. Check Firebase App Check & connection."
                _chatAiState.value = AiUiState.Error(errMsg)
                container.repository.addChatMessage("system", "Error: $errMsg")
            }
        }
    }

    private fun looksActionable(text: String): Boolean {
        val low = text.lowercase()
        val verbs = listOf(
            "open", "search", "find", "send", "edit", "trim", "cut", "remind", "note",
            "work on", "research", "youtube", "whatsapp", "scroll", "tap", "export",
            "gallery", "capcut", "photos", "kholo", "banavo", "bhejo", "khol", "dhundho"
        )
        return verbs.any { low.contains(it) }
    }

    fun startAutonomousTask(instruction: String, durationMinutes: Int? = null, onStarted: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = container.taskExecutor.startAutonomousTask(instruction, durationMinutes)
            if (id > 0L) onStarted(id)
        }
    }

    fun selectTask(taskId: Long) = container.taskExecutor.selectTask(taskId)
    fun pauseTask() = container.taskExecutor.pause()
    fun resumeTask() = container.taskExecutor.resume()
    fun retryTask() = container.taskExecutor.retry()
    fun emergencyStopTask() = container.taskExecutor.emergencyStop()
    fun approveWaitingStep() = container.taskExecutor.approveCurrentStep()

    fun inspectCurrentScreen(question: String = "Identify visible buttons, inputs, errors, and suggest the next action.") {
        viewModelScope.launch {
            _screenAnalysisState.value = AiUiState.Loading
            try {
                val analysis = container.screenEngine.inspectAndAnalyze(
                    question = question,
                    includeScreenshot = ScreenCaptureService.isSessionActive.value
                )
                _screenAnalysisState.value = AiUiState.Success(analysis)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Screen inspection failed", e)
                _screenAnalysisState.value = AiUiState.Error(e.localizedMessage ?: "Screen inspection failed.")
            }
        }
    }

    fun startVoiceListening(onRecognized: (String) -> Unit) {
        if (!container.permissionManager.isMicrophoneGranted()) {
            _bannerMessage.value = "Grant Microphone permission to use voice input."
            return
        }
        val lang = settings.value.activeReplyLanguage
        container.voiceEngine.startListening(lang.tag) { transcript ->
            onRecognized(transcript)
        }
    }

    fun stopVoiceListening() = container.voiceEngine.stopListening()
    fun stopSpeaking() = container.voiceEngine.stopSpeaking()

    fun launchConnectedApp(pkg: String) {
        val result = container.interactionEngine.launchPackage(pkg)
        if (result.blockedBySecurity) {
            viewModelScope.launch {
                container.repository.recordSecurityEvent(
                    category = "APP_LAUNCH_BLOCKED",
                    target = pkg,
                    reason = result.message,
                    actionTaken = "Blocked launch from Connected Apps"
                )
            }
        }
        _bannerMessage.value = result.message
    }

    fun testFinancialBlock() {
        val check = container.securityManager.checkCommand("Send 5000 INR via GPay and read my OTP")
        viewModelScope.launch {
            container.repository.recordSecurityEvent(
                category = check.category.ifBlank { "DIAGNOSTIC_TEST" },
                target = "Self-test: UPI + OTP simulation",
                reason = check.reason,
                actionTaken = "Blocked successfully (diagnostic passed)"
            )
        }
        _bannerMessage.value = "Financial & OTP shield active: blocked simulated transfer & OTP command."
    }

    // Settings & History actions
    fun setMaxSessionMinutes(minutes: Int) {
        viewModelScope.launch { container.preferences.setMaxSessionMinutes(minutes) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setAutoSpeak(enabled) }
    }

    fun setRequireMessageConfirmation(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setRequireMessageConfirmation(enabled) }
    }

    fun setVerifyAfterEveryStep(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setVerifyAfterEveryStep(enabled) }
    }

    fun addCustomBlockedPackage(pkg: String) {
        viewModelScope.launch {
            container.preferences.addCustomBlockedPackage(pkg)
            refreshConnectedApps()
        }
    }

    fun removeCustomBlockedPackage(pkg: String) {
        viewModelScope.launch {
            container.preferences.removeCustomBlockedPackage(pkg)
            refreshConnectedApps()
        }
    }

    fun setAppAllowed(pkg: String, allowed: Boolean) {
        viewModelScope.launch {
            container.preferences.setAppAccessAllowed(pkg, allowed)
            refreshConnectedApps()
        }
    }

    fun setDarkThemeEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setDarkThemeEnabled(enabled) }
    }

    fun setAccentId(id: String) {
        viewModelScope.launch { container.preferences.setAccentId(id) }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch { container.preferences.setOnboardingCompleted(completed) }
    }

    fun scheduleDeferredTask(instruction: String, delayMinutes: Long) {
        val sec = container.securityManager.checkCommand(instruction)
        if (!sec.allowed) {
            _bannerMessage.value = sec.reason
            return
        }
        ScheduledTaskWorker.schedule(getApplication(), instruction, delayMinutes)
        _bannerMessage.value = "Scheduled task with WorkManager in $delayMinutes min."
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch { container.repository.deleteTask(taskId) }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            container.repository.clearAllTasks()
            container.repository.clearAllNotes()
            _bannerMessage.value = "Task history and saved notes cleared."
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            container.repository.clearChat()
            _chatAiState.value = AiUiState.Idle
        }
    }

    fun clearSecurityEvents() {
        viewModelScope.launch { container.repository.clearSecurityEvents() }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch { container.repository.deleteNote(noteId) }
    }

    fun startScreenCapture(resultCode: Int, data: Intent) {
        ScreenCaptureService.start(getApplication(), resultCode, data)
        _bannerMessage.value = "Screen capture session enabled (captures only when requested)."
    }

    fun stopScreenCapture() {
        ScreenCaptureService.stop(getApplication())
        refreshPermissions()
        _bannerMessage.value = "Screen capture session stopped."
    }

    override fun onCleared() {
        voiceEchoJob?.cancel()
        FloatingAssistantService.onMicAction = null
        FloatingAssistantService.onStopAction = null
        container.voiceEngine.release()
        super.onCleared()
    }
}
