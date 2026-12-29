package com.example.aura.voice

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.aura.core.AuraContainer
import com.example.aura.data.ReplyLanguage
import com.example.aura.overlay.FloatingAssistantService
import com.example.aura.overlay.OrbMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "AuraWakeWord"
private const val CHANNEL_ID = "aura_wake_word"
private const val NOTIFICATION_ID = 2045
private const val COMMAND_SILENCE_TIMEOUT_MS = 4500L
private const val PAUSE_RECHECK_INTERVAL_MS = 3000L
private const val SELF_MIC_IGNORE_WINDOW_MS = 1400L

/**
 * On-device foreground wake-word service for "Hey Aura".
 *
 * Privacy guarantee: Uses Android's strictly on-device speech recognizer (API 31+, EXTRA_PREFER_OFFLINE)
 * while waiting for the wake word. Audio is NEVER sent to the internet until "Hey Aura" is heard.
 *
 * Environment guards:
 * - Pauses during phone calls (MODE_IN_CALL / MODE_IN_COMMUNICATION / MODE_RINGTONE)
 * - Pauses when another app is recording from the microphone
 * - Pauses while AURA's own TTS voice is speaking
 * - Tightens sensitivity & RMS noise gate while music is playing
 * - Returns to sleep automatically after 4.5s of silence
 * - Wakes the display when off (where Android allows) without ever bypassing the lock screen
 * - Posts a resume notification if stopped unexpectedly by Android
 */
class AuraWakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var wakeRecognizer: SpeechRecognizer? = null
    private var commandRecognizer: SpeechRecognizer? = null
    private var audioManager: AudioManager? = null
    private var recordingCallback: AudioManager.AudioRecordingCallback? = null
    private var settingsJob: Job? = null
    private var speakingJob: Job? = null

    private var active = false
    private var stoppedByUser = false
    private var awaitingCommand = false
    private var pausedReason: String? = null
    private var otherAppMicBusy = false
    private var auraSpeaking = false
    private var lastOwnMicStartMs = 0L
    private var cyclePeakRms = 0f
    private var errorBackoffMs = 500L
    private var screenWakeLock: PowerManager.WakeLock? = null

    private var ownerName = "Parth"
    private var replyLanguage = ReplyLanguage.ENGLISH
    private var wakeSensitivity = 0.6f
    private var wakeWordEnabledPref = false

    private val commandSilenceRunnable = Runnable {
        if (awaitingCommand) {
            Log.d(TAG, "Command silence timeout; returning to sleep.")
            returnToSleep("Silence timeout")
        }
    }

    private val envRecheckRunnable = object : Runnable {
        override fun run() {
            if (!active) return
            val reason = evaluatePauseReason()
            if (reason != null) {
                if (pausedReason != reason) {
                    pausedReason = reason
                    _wakeStatusText.value = reason
                    updateNotification(reason)
                    destroyRecognizers()
                }
                mainHandler.postDelayed(this, PAUSE_RECHECK_INTERVAL_MS)
            } else {
                val wasPaused = pausedReason != null
                pausedReason = null
                if (wasPaused && !awaitingCommand) {
                    _wakeStatusText.value = "Listening offline for \"Hey Aura\""
                    updateNotification("Listening offline for \"Hey Aura\"")
                    startWakeCycle()
                }
                mainHandler.postDelayed(this, PAUSE_RECHECK_INTERVAL_MS)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        audioManager = getSystemService(AudioManager::class.java)
        registerRecordingMonitor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stoppedByUser = true
            WakeWordNotificationHelper.cancelResumeNotification(this)
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }

        stoppedByUser = false
        WakeWordNotificationHelper.cancelResumeNotification(this)

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _isListeningForWake.value = false
            _wakeStatusText.value = "Microphone permission required"
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundSafely()

        // STRICT PRIVACY CHECK: Only use on-device wake recognition; never stream wake audio to the cloud.
        val onDeviceOk = checkOnDeviceSupport()
        _isOnDeviceAvailable.value = onDeviceOk
        if (!onDeviceOk) {
            val msg = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                "Android 12+ on-device speech engine required (no cloud audio sent)"
            } else {
                "Install offline English speech pack (no cloud audio sent)"
            }
            _isListeningForWake.value = false
            _wakeStatusText.value = msg
            updateNotification(msg)
            WakeWordNotificationHelper.showResumeNotification(this, msg)
            stopSelf()
            return START_NOT_STICKY
        }

        active = true
        _isListeningForWake.value = true
        _wakeStatusText.value = "Listening offline for \"Hey Aura\""
        updateNotification("Listening offline for \"Hey Aura\"")

        val container = AuraContainer.getOrInit(applicationContext)
        observeSettingsAndSpeaking(container)

        mainHandler.removeCallbacks(envRecheckRunnable)
        mainHandler.post(envRecheckRunnable)
        serviceScope.launch {
            val prefs = container.preferences.settingsFlow.first()
            ownerName = prefs.ownerName
            replyLanguage = prefs.activeReplyLanguage
            wakeSensitivity = prefs.wakeWordSensitivity
            wakeWordEnabledPref = prefs.wakeWordEnabled
            if (!prefs.wakeWordEnabled) {
                container.preferences.setWakeWordEnabled(true)
                wakeWordEnabledPref = true
            }
            mainHandler.post {
                val pause = evaluatePauseReason()
                if (pause == null) {
                    startWakeCycle()
                } else {
                    pausedReason = pause
                    _wakeStatusText.value = pause
                    updateNotification(pause)
                }
            }
        }
        return START_STICKY
    }

    private fun checkOnDeviceSupport(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(this) }.getOrDefault(false)
    }

    private fun observeSettingsAndSpeaking(container: AuraContainer) {
        settingsJob?.cancel()
        settingsJob = serviceScope.launch {
            container.preferences.settingsFlow.collect { prefs ->
                ownerName = prefs.ownerName.trim().ifBlank { "Parth" }
                replyLanguage = prefs.activeReplyLanguage
                wakeSensitivity = prefs.wakeWordSensitivity.coerceIn(0.1f, 1.0f)
                wakeWordEnabledPref = prefs.wakeWordEnabled
            }
        }

        speakingJob?.cancel()
        speakingJob = serviceScope.launch {
            container.voiceEngine.isSpeaking.collect { speaking ->
                auraSpeaking = speaking
                mainHandler.post {
                    if (!active) return@post
                    if (speaking && !awaitingCommand) {
                        pausedReason = "Paused while AURA is speaking"
                        _wakeStatusText.value = pausedReason.orEmpty()
                        destroyRecognizers()
                    } else if (!speaking && pausedReason == "Paused while AURA is speaking") {
                        mainHandler.postDelayed({
                            if (active && !auraSpeaking && !awaitingCommand && evaluatePauseReason() == null) {
                                pausedReason = null
                                _wakeStatusText.value = "Listening offline for \"Hey Aura\""
                                updateNotification("Listening offline for \"Hey Aura\"")
                                startWakeCycle()
                            }
                        }, 600L)
                    }
                }
            }
        }
    }

    private fun registerRecordingMonitor() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val cb = object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                    val elapsedSinceOwnStart = System.currentTimeMillis() - lastOwnMicStartMs
                    val ownRecognizerLikelyActive = (wakeRecognizer != null || commandRecognizer != null) &&
                        elapsedSinceOwnStart < SELF_MIC_IGNORE_WINDOW_MS
                    if (configs.isEmpty()) {
                        otherAppMicBusy = false
                    } else if (!ownRecognizerLikelyActive && pausedReason != null) {
                        otherAppMicBusy = true
                    } else if (!ownRecognizerLikelyActive && configs.size > 1) {
                        otherAppMicBusy = true
                    }
                }
            }
            recordingCallback = cb
            runCatching { am.registerAudioRecordingCallback(cb, mainHandler) }
        }
    }

    private fun isCallInProgress(): Boolean {
        val mode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }

    private fun evaluatePauseReason(): String? {
        return WakeWordMatcher.shouldPauseForEnvironment(
            isCallActive = isCallInProgress(),
            isOtherMicActive = otherAppMicBusy,
            isAuraSpeaking = auraSpeaking
        )
    }

    private fun isMusicCurrentlyPlaying(): Boolean {
        return runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)
    }

    private fun startForegroundSafely() {
        val notification = buildNotification("Listening offline for \"Hey Aura\"")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Wake word startForeground denied by system", e)
            active = false
            _isListeningForWake.value = false
            _wakeStatusText.value = "Permission or system limit stopped wake word"
            stopSelf()
        }
    }

    /**
     * Strictly on-device wake listening cycle (never sends audio to the internet).
     */
    private fun startWakeCycle() {
        if (!active || awaitingCommand) return
        val pause = evaluatePauseReason()
        if (pause != null) {
            pausedReason = pause
            _wakeStatusText.value = pause
            updateNotification(pause)
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            !runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(this) }.getOrDefault(false)
        ) {
            _isOnDeviceAvailable.value = false
            _wakeStatusText.value = "On-device speech pack unavailable"
            return
        }

        try {
            cyclePeakRms = 0f
            wakeRecognizer?.destroy()
            lastOwnMicStartMs = System.currentTimeMillis()
            wakeRecognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit

                    override fun onRmsChanged(rmsdB: Float) {
                        val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        if (norm > cyclePeakRms) cyclePeakRms = norm
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit

                    override fun onError(error: Int) {
                        if (!active || awaitingCommand) return
                        when (error) {
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                            SpeechRecognizer.ERROR_AUDIO -> {
                                otherAppMicBusy = true
                                pausedReason = "Paused — another app is using microphone"
                                _wakeStatusText.value = pausedReason.orEmpty()
                                updateNotification(pausedReason.orEmpty())
                                mainHandler.postDelayed({
                                    otherAppMicBusy = false
                                    if (active && !awaitingCommand && evaluatePauseReason() == null) {
                                        pausedReason = null
                                        _wakeStatusText.value = "Listening offline for \"Hey Aura\""
                                        updateNotification("Listening offline for \"Hey Aura\"")
                                        startWakeCycle()
                                    }
                                }, 3000L)
                            }
                            else -> {
                                val waitMs = errorBackoffMs
                                errorBackoffMs = (errorBackoffMs * 2L).coerceAtMost(4_000L)
                                mainHandler.postDelayed({ startWakeCycle() }, waitMs)
                            }
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        if (!active || awaitingCommand || auraSpeaking) return
                        errorBackoffMs = 500L
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty().trim()
                        if (partial.isBlank()) return
                        tryHandleWakePhrase(partial, isFinal = false)
                    }

                    override fun onResults(results: Bundle?) {
                        if (!active || awaitingCommand) return
                        errorBackoffMs = 500L
                        val heard = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty().trim()
                        if (heard.isNotBlank() && !auraSpeaking && tryHandleWakePhrase(heard, isFinal = true)) {
                            return
                        }
                        mainHandler.postDelayed({ startWakeCycle() }, 350L)
                    }
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            wakeRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "On-device wake cycle error", e)
            mainHandler.postDelayed({ startWakeCycle() }, 1200L)
        }
    }

    private fun tryHandleWakePhrase(transcript: String, isFinal: Boolean): Boolean {
        val musicPlaying = isMusicCurrentlyPlaying()
        val match = WakeWordMatcher.matchWakeWord(
            transcript = transcript,
            baseSensitivity = wakeSensitivity,
            isMusicActive = musicPlaying
        )
        if (!match.matched) return false

        // Reject very faint background sound using sensitivity-aware RMS noise gate
        val threshold = WakeWordMatcher.rmsEnergyThreshold(wakeSensitivity, musicPlaying)
        if (cyclePeakRms > 0f && cyclePeakRms < threshold) {
            Log.d(TAG, "Wake rejected by energy gate (peak=$cyclePeakRms < $threshold, music=$musicPlaying)")
            return false
        }

        // Only trigger full command execution on partial when a clear wake + command isn't cut off
        if (!isFinal && match.remainder.isNotBlank()) {
            summonOverlayOrFallback(match.remainder, OrbMode.LISTENING)
            return false
        }

        onWakeDetected(transcript, match.remainder)
        return true
    }

    private fun onWakeDetected(rawTranscript: String, remainder: String) {
        _lastWakeTranscript.value = rawTranscript
        destroyWakeRecognizer()
        wakeScreenIfOffWithoutBypassingLock()

        val keyguard = getSystemService(KeyguardManager::class.java)
        val isLocked = keyguard?.isKeyguardLocked == true
        if (isLocked) {
            // NEVER bypass the lock screen or execute commands while locked
            val lockMsg = "Screen locked — unlock your phone to use AURA."
            _wakeStatusText.value = lockMsg
            updateNotification(lockMsg)
            summonOverlayOrFallback("Unlock phone to continue", OrbMode.IDLE)
            mainHandler.postDelayed({ returnToSleep("Phone locked") }, 3500L)
            return
        }

        val container = AuraContainer.getOrInit(applicationContext)
        if (remainder.length >= 3) {
            // User spoke "Hey Aura open YouTube" in one breath -> run immediately!
            _wakeStatusText.value = "Running: $remainder"
            updateNotification("Running: ${remainder.take(40)}")
            summonOverlayOrFallback("\"$remainder\"", OrbMode.WORKING)
            serviceScope.launch {
                container.taskExecutor.startAutonomousTask(remainder)
            }
            mainHandler.postDelayed({ returnToSleep("Command dispatched") }, 1200L)
            return
        }

        // Pure wake word -> show glowing overlay + orb + live subtitles, then listen for command
        awaitingCommand = true
        _wakeStatusText.value = "Listening for command..."
        updateNotification("Listening for your command...")
        summonOverlayOrFallback("Yes $ownerName, listening...", OrbMode.LISTENING)

        val shortGreet = when (replyLanguage) {
            ReplyLanguage.GUJARATI -> "Bolo $ownerName?"
            ReplyLanguage.HINDI -> "Bolo $ownerName?"
            ReplyLanguage.ENGLISH -> "Yes $ownerName?"
        }
        serviceScope.launch {
            val prefs = container.preferences.settingsFlow.first()
            mainHandler.post {
                if (prefs.autoSpeakResponses) {
                    container.voiceEngine.speak(shortGreet, replyLanguage.tag) {
                        mainHandler.post { startCommandListening() }
                    }
                } else {
                    mainHandler.postDelayed({ startCommandListening() }, 120L)
                }
            }
        }
    }

    private fun startCommandListening() {
        if (!active || !awaitingCommand) return
        mainHandler.removeCallbacks(commandSilenceRunnable)
        mainHandler.postDelayed(commandSilenceRunnable, COMMAND_SILENCE_TIMEOUT_MS)

        try {
            commandRecognizer?.destroy()
            lastOwnMicStartMs = System.currentTimeMillis()
            commandRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        FloatingAssistantService.setOrbMode(OrbMode.LISTENING)
                        FloatingAssistantService.updateStatusText("Listening...")
                    }

                    override fun onBeginningOfSpeech() {
                        mainHandler.removeCallbacks(commandSilenceRunnable)
                        FloatingAssistantService.setOrbMode(OrbMode.LISTENING)
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        FloatingAssistantService.updateRmsLevel(norm)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        FloatingAssistantService.updateRmsLevel(0f)
                        mainHandler.removeCallbacks(commandSilenceRunnable)
                        mainHandler.postDelayed(commandSilenceRunnable, COMMAND_SILENCE_TIMEOUT_MS)
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit

                    override fun onError(error: Int) {
                        FloatingAssistantService.updateRmsLevel(0f)
                        returnToSleep("No command heard")
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty().trim()
                        if (partial.isNotBlank()) {
                            mainHandler.removeCallbacks(commandSilenceRunnable)
                            mainHandler.postDelayed(commandSilenceRunnable, COMMAND_SILENCE_TIMEOUT_MS)
                            FloatingAssistantService.setOrbMode(OrbMode.LISTENING)
                            FloatingAssistantService.updateStatusText("\"$partial\"")
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        mainHandler.removeCallbacks(commandSilenceRunnable)
                        FloatingAssistantService.updateRmsLevel(0f)
                        val heard = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty().trim()
                        if (heard.isBlank()) {
                            returnToSleep("Silence")
                            return
                        }
                        handleCommandTranscript(heard)
                    }
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, replyLanguage.tag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, replyLanguage.tag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            commandRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Command listener failed", e)
            returnToSleep("Command listener error")
        }
    }

    private fun handleCommandTranscript(heard: String) {
        val container = AuraContainer.getOrInit(applicationContext)
        _lastWakeTranscript.value = heard
        if (VoiceLanguageDetector.isStopCommand(heard)) {
            container.voiceEngine.stopAllImmediately()
            container.taskExecutor.emergencyStop()
            FloatingAssistantService.setOrbMode(OrbMode.IDLE)
            FloatingAssistantService.updateStatusText("Stopped")
            returnToSleep("Stopped")
            return
        }
        FloatingAssistantService.summonForWake(this, "\"$heard\"", OrbMode.WORKING)
        serviceScope.launch {
            container.taskExecutor.startAutonomousTask(heard)
        }
        returnToSleep("Command sent to agent", keepOverlayMode = true)
    }

    private fun returnToSleep(reason: String, keepOverlayMode: Boolean = false) {
        Log.d(TAG, "Returning to wake sleep: $reason")
        mainHandler.removeCallbacks(commandSilenceRunnable)
        awaitingCommand = false
        destroyCommandRecognizer()
        FloatingAssistantService.updateRmsLevel(0f)
        if (!keepOverlayMode) {
            FloatingAssistantService.setOrbMode(OrbMode.IDLE)
            FloatingAssistantService.updateStatusText("")
        }
        if (active && evaluatePauseReason() == null) {
            _wakeStatusText.value = "Listening offline for \"Hey Aura\""
            updateNotification("Listening offline for \"Hey Aura\"")
            mainHandler.postDelayed({ startWakeCycle() }, 650L)
        }
    }

    /**
     * Turns the screen on briefly when it is off (where Android allows),
     * WITHOUT ever dismissing or bypassing the lock screen.
     */
    @Suppress("DEPRECATION")
    private fun wakeScreenIfOffWithoutBypassingLock() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            if (!pm.isInteractive) {
                screenWakeLock?.let { if (it.isHeld) runCatching { it.release() } }
                val wl = pm.newWakeLock(
                    PowerManager.FULL_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                    "aura:wake_screen"
                )
                screenWakeLock = wl
                wl.acquire(4_000L)
            }
        }.onFailure { Log.w(TAG, "Screen wake unavailable: ${it.message}") }
    }

    private fun summonOverlayOrFallback(statusText: String, mode: OrbMode) {
        if (Settings.canDrawOverlays(this)) {
            FloatingAssistantService.summonForWake(this, statusText, mode)
        } else {
            val keyguard = getSystemService(KeyguardManager::class.java)
            if (keyguard?.isKeyguardLocked != true) {
                runCatching {
                    startActivity(Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra(MainActivity.EXTRA_NAVIGATE_TO, "home")
                    })
                }
            }
        }
    }

    private fun destroyWakeRecognizer() {
        runCatching { wakeRecognizer?.destroy() }
        wakeRecognizer = null
    }

    private fun destroyCommandRecognizer() {
        runCatching { commandRecognizer?.destroy() }
        commandRecognizer = null
    }

    private fun destroyRecognizers() {
        destroyWakeRecognizer()
        destroyCommandRecognizer()
    }

    private fun updateNotification(text: String) {
        runCatching {
            getSystemService(NotificationManager::class.java)
                ?.notify(NOTIFICATION_ID, buildNotification(text))
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_NAVIGATE_TO, "settings")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, AuraWakeWordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("AURA Wake Word Active")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AURA Hands-Free Wake Word",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "On-device listener for \"Hey Aura\". Audio stays offline until wake word is heard."
            }
            nm?.createNotificationChannel(channel)
        }
    }

    private fun shutdown() {
        active = false
        awaitingCommand = false
        pausedReason = null
        settingsJob?.cancel()
        speakingJob?.cancel()
        mainHandler.removeCallbacks(commandSilenceRunnable)
        mainHandler.removeCallbacks(envRecheckRunnable)
        screenWakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        screenWakeLock = null
        _isListeningForWake.value = false
        FloatingAssistantService.updateRmsLevel(0f)
        FloatingAssistantService.setOrbMode(OrbMode.IDLE)
        mainHandler.post { destroyRecognizers() }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!stoppedByUser && wakeWordEnabledPref) {
            WakeWordNotificationHelper.showResumeNotification(
                applicationContext,
                "AURA was swiped away. Tap to turn \"Hey Aura\" back on."
            )
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val shouldNotifyResume = !stoppedByUser && wakeWordEnabledPref && active
        shutdown()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            recordingCallback?.let { cb ->
                runCatching { audioManager?.unregisterAudioRecordingCallback(cb) }
            }
        }
        if (shouldNotifyResume) {
            WakeWordNotificationHelper.showResumeNotification(
                applicationContext,
                "Android stopped the wake listener. Tap to turn \"Hey Aura\" back on."
            )
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.aura.wake.START"
        const val ACTION_STOP = "com.example.aura.wake.STOP"

        private val _isListeningForWake = MutableStateFlow(false)
        val isListeningForWake: StateFlow<Boolean> = _isListeningForWake.asStateFlow()

        private val _lastWakeTranscript = MutableStateFlow("")
        val lastWakeTranscript: StateFlow<String> = _lastWakeTranscript.asStateFlow()

        private val _wakeStatusText = MutableStateFlow("Off — no audio captured")
        val wakeStatusText: StateFlow<String> = _wakeStatusText.asStateFlow()

        private val _isOnDeviceAvailable = MutableStateFlow(true)
        val isOnDeviceAvailable: StateFlow<Boolean> = _isOnDeviceAvailable.asStateFlow()

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, AuraWakeWordService::class.java).apply { action = ACTION_START }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { Log.w(TAG, "Unable to start wake service: ${it.message}") }
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, AuraWakeWordService::class.java).apply { action = ACTION_STOP }
                )
            }.onFailure {
                runCatching { context.stopService(Intent(context, AuraWakeWordService::class.java)) }
            }
        }
    }
}
