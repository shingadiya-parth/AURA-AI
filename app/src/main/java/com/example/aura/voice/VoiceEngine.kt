package com.example.aura.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.sqrt

private const val TAG = "VoiceEngine"
private const val AUDIO_SAMPLE_RATE = 16000
private const val MAX_AUDIO_RECORD_MS = 10_000L

data class IndianVoiceStatus(
    val hasGujarati: Boolean = false,
    val hasHindi: Boolean = false,
    val hasEnglishIndia: Boolean = false,
    val isTtsReady: Boolean = false
) {
    val missingRequired: Boolean get() = isTtsReady && (!hasGujarati || !hasHindi)
}

class VoiceEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentLocaleTag: String = "en-IN"
    private var pendingSpeakDone: (() -> Unit)? = null

    @Volatile
    private var recordingActive = false
    private var activeAudioRecord: AudioRecord? = null
    private var recordingThread: Thread? = null
    private var recordingCallback: ((ByteArray?) -> Unit)? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isRecordingAudio = MutableStateFlow(false)
    val isRecordingAudio: StateFlow<Boolean> = _isRecordingAudio.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _finalTranscript = MutableStateFlow("")
    val finalTranscript: StateFlow<String> = _finalTranscript.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _lastErrorCode = MutableStateFlow<Int?>(null)
    val lastErrorCode: StateFlow<Int?> = _lastErrorCode.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _indianVoiceStatus = MutableStateFlow(IndianVoiceStatus())
    val indianVoiceStatus: StateFlow<IndianVoiceStatus> = _indianVoiceStatus.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        mainHandler.post {
            try {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        applyTtsLocale(currentLocaleTag)
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                _isSpeaking.value = false
                                val cb = pendingSpeakDone
                                pendingSpeakDone = null
                                mainHandler.post { cb?.invoke() }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                _isSpeaking.value = false
                                val cb = pendingSpeakDone
                                pendingSpeakDone = null
                                mainHandler.post { cb?.invoke() }
                            }
                        })
                        ttsReady = true
                        refreshVoiceAvailability()
                        Log.d(TAG, "TTS ready locale=$currentLocaleTag")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "TTS init error", e)
            }
        }
    }

    fun refreshVoiceAvailability() {
        val engine = tts ?: return
        if (!ttsReady) return
        val voices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
        val hasGu = voices.any { it.locale.language.equals("gu", ignoreCase = true) } ||
            engine.isLanguageAvailable(Locale.forLanguageTag("gu-IN")) >= TextToSpeech.LANG_AVAILABLE
        val hasHi = voices.any { it.locale.language.equals("hi", ignoreCase = true) } ||
            engine.isLanguageAvailable(Locale.forLanguageTag("hi-IN")) >= TextToSpeech.LANG_AVAILABLE
        val hasEnIn = voices.any {
            it.locale.language.equals("en", ignoreCase = true) && it.locale.country.equals("IN", ignoreCase = true)
        } || engine.isLanguageAvailable(Locale.forLanguageTag("en-IN")) >= TextToSpeech.LANG_AVAILABLE
        _indianVoiceStatus.value = IndianVoiceStatus(
            hasGujarati = hasGu,
            hasHindi = hasHi,
            hasEnglishIndia = hasEnIn,
            isTtsReady = true
        )
    }

    fun setLocaleTag(tag: String) {
        currentLocaleTag = tag
        if (ttsReady) {
            mainHandler.post { applyTtsLocale(tag) }
        }
    }

    private fun applyTtsLocale(tag: String): Boolean {
        val engine = tts ?: return false
        val desired = Locale.forLanguageTag(tag)
        val desiredResult = engine.setLanguage(desired)
        if (desiredResult != TextToSpeech.LANG_MISSING_DATA && desiredResult != TextToSpeech.LANG_NOT_SUPPORTED) {
            // Prefer a matching non-network voice when available for lower latency
            val matchingVoice = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
                .firstOrNull {
                    it.locale.language.equals(desired.language, ignoreCase = true) &&
                        !it.isNetworkConnectionRequired
                }
            if (matchingVoice != null) {
                runCatching { engine.voice = matchingVoice }
            }
            return true
        }
        val enInResult = engine.setLanguage(Locale("en", "IN"))
        if (enInResult == TextToSpeech.LANG_MISSING_DATA || enInResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
        return false
    }

    fun startListening(
        localeTag: String = currentLocaleTag,
        autoDetectIndianLanguages: Boolean = true,
        onPartialResult: (String) -> Unit = {},
        onErrorCallback: (Int, String) -> Unit = { _, _ -> },
        onFinalResult: (String) -> Unit = {}
    ) {
        currentLocaleTag = localeTag
        mainHandler.post {
            _errorMessage.value = null
            _lastErrorCode.value = null
            stopAudioRecording(deliverCallback = false)
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                val msg = "Speech recognition service is not available. Trying Gemini audio..."
                _errorMessage.value = msg
                _lastErrorCode.value = SpeechRecognizer.ERROR_CLIENT
                onErrorCallback(SpeechRecognizer.ERROR_CLIENT, msg)
                return@post
            }
            try {
                stopSpeaking()
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _isListening.value = true
                            _partialTranscript.value = ""
                        }

                        override fun onBeginningOfSpeech() {
                            _isListening.value = true
                        }

                        override fun onRmsChanged(rmsdB: Float) {
                            _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        }

                        override fun onBufferReceived(buffer: ByteArray?) = Unit

                        override fun onEndOfSpeech() {
                            _isListening.value = false
                            _rmsLevel.value = 0f
                        }

                        override fun onError(error: Int) {
                            _isListening.value = false
                            _rmsLevel.value = 0f
                            _lastErrorCode.value = error
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during recognition."
                                SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched. Try speaking clearly or use Gemini Audio."
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer is busy. Please try again."
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out with no speech."
                                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                                    "Language pack not installed. Switching to Gemini Audio..."
                                else -> "Speech recognition error ($error)."
                            }
                            _errorMessage.value = msg
                            onErrorCallback(error, msg)
                        }

                        override fun onResults(results: Bundle?) {
                            _isListening.value = false
                            _rmsLevel.value = 0f
                            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val text = list?.firstOrNull().orEmpty().trim()
                            if (text.isNotBlank()) {
                                _finalTranscript.value = text
                                _partialTranscript.value = text
                                onFinalResult(text)
                            } else {
                                onErrorCallback(SpeechRecognizer.ERROR_NO_MATCH, "No speech detected.")
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val text = list?.firstOrNull().orEmpty().trim()
                            if (text.isNotBlank()) {
                                _partialTranscript.value = text
                                onPartialResult(text)
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    if (autoDetectIndianLanguages && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                            arrayListOf("en-IN", "gu-IN", "hi-IN")
                        )
                    }
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed starting SpeechRecognizer", e)
                _isListening.value = false
                val msg = e.localizedMessage ?: "Could not start voice input."
                _errorMessage.value = msg
                onErrorCallback(SpeechRecognizer.ERROR_CLIENT, msg)
            }
        }
    }

    /**
     * Records a short mono 16kHz PCM WAV clip for direct Gemini multimodal audio understanding
     * (great for mixed Gujarati/Hindi/English speech or devices without SpeechRecognizer language packs).
     */
    @SuppressLint("MissingPermission")
    fun startAudioRecordingForGemini(
        maxDurationMs: Long = MAX_AUDIO_RECORD_MS,
        onComplete: (ByteArray?) -> Unit
    ) {
        stopListening()
        stopSpeaking()
        stopAudioRecording(deliverCallback = false)

        _errorMessage.value = null
        _partialTranscript.value = ""
        recordingCallback = onComplete

        val minBuffer = AudioRecord.getMinBufferSize(
            AUDIO_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            _errorMessage.value = "Audio recorder is not available on this device."
            onComplete(null)
            return
        }

        val bufferSize = (minBuffer * 2).coerceAtLeast(AUDIO_SAMPLE_RATE / 2)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                AUDIO_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (e: Exception) {
            Log.e(TAG, "AudioRecord creation failed", e)
            _errorMessage.value = "Could not access microphone for Gemini Audio."
            onComplete(null)
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            _errorMessage.value = "Microphone initialization failed."
            onComplete(null)
            return
        }

        activeAudioRecord = recorder
        recordingActive = true
        _isListening.value = true
        _isRecordingAudio.value = true

        recordingThread = Thread {
            val pcmOut = ByteArrayOutputStream()
            val readBuf = ByteArray(bufferSize)
            val startMs = System.currentTimeMillis()
            var hasLoudFrame = false
            var lastLoudMs = startMs

            try {
                recorder.startRecording()
                while (recordingActive && (System.currentTimeMillis() - startMs) < maxDurationMs) {
                    val read = recorder.read(readBuf, 0, readBuf.size)
                    if (read > 0) {
                        pcmOut.write(readBuf, 0, read)
                        val rms = computeNormalizedRms(readBuf, read)
                        _rmsLevel.value = rms
                        val now = System.currentTimeMillis()
                        if (rms > 0.14f) {
                            hasLoudFrame = true
                            lastLoudMs = now
                        } else if (hasLoudFrame && (now - lastLoudMs) > 1400L && (now - startMs) > 1200L) {
                            // Auto-stop shortly after the user finishes speaking
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "AudioRecord loop error", e)
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                if (activeAudioRecord === recorder) activeAudioRecord = null
                val wasCancelled = recordingCallback == null
                val cb = recordingCallback
                recordingCallback = null
                recordingActive = false
                _isListening.value = false
                _isRecordingAudio.value = false
                _rmsLevel.value = 0f

                val pcmBytes = pcmOut.toByteArray()
                val wavBytes = if (!wasCancelled && pcmBytes.size > 3200) {
                    wrapPcmAsWav(pcmBytes, AUDIO_SAMPLE_RATE, 1, 16)
                } else {
                    null
                }
                if (cb != null) {
                    mainHandler.post { cb(wavBytes) }
                }
            }
        }.apply {
            name = "AuraGeminiAudioRecorder"
            start()
        }
    }

    fun stopAudioRecording(deliverCallback: Boolean = true) {
        if (!deliverCallback) {
            recordingCallback = null
        }
        recordingActive = false
        _isRecordingAudio.value = false
        if (!deliverCallback) {
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    private fun computeNormalizedRms(buffer: ByteArray, readBytes: Int): Float {
        var sumSq = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < readBytes) {
            val low = buffer[i].toInt() and 0xFF
            val high = buffer[i + 1].toInt()
            val sample = (high shl 8) or low
            val norm = sample / 32768.0
            sumSq += norm * norm
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        return (sqrt(sumSq / samples).toFloat() * 4.2f).coerceIn(0f, 1f)
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // AudioFormat = PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcmData.size)
        return header.array() + pcmData
    }

    fun stopListening() {
        stopAudioRecording(deliverCallback = true)
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            if (!_isRecordingAudio.value) {
                _isListening.value = false
                _rmsLevel.value = 0f
            }
        }
    }

    fun stopAllImmediately() {
        stopAudioRecording(deliverCallback = false)
        mainHandler.post {
            pendingSpeakDone = null
            try {
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _isRecordingAudio.value = false
            _isSpeaking.value = false
            _rmsLevel.value = 0f
        }
    }

    fun speak(text: String, localeTag: String = currentLocaleTag, onDone: (() -> Unit)? = null) {
        val clean = text.trim()
        if (clean.isEmpty() || !ttsReady) {
            onDone?.invoke()
            return
        }
        mainHandler.post {
            try {
                applyTtsLocale(localeTag)
                pendingSpeakDone = onDone
                _isSpeaking.value = true
                tts?.speak(
                    clean.take(500),
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "aura_tts_${System.currentTimeMillis()}"
                )
            } catch (e: Exception) {
                Log.e(TAG, "TTS speak failed", e)
                _isSpeaking.value = false
                onDone?.invoke()
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            pendingSpeakDone = null
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
            _isSpeaking.value = false
        }
    }

    fun clearTranscript() {
        _partialTranscript.value = ""
        _finalTranscript.value = ""
        _errorMessage.value = null
        _lastErrorCode.value = null
    }

    fun createInstallTtsDataIntent(): Intent =
        Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun createTtsSettingsIntent(): Intent =
        Intent("com.android.settings.TTS_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun release() {
        stopAudioRecording(deliverCallback = false)
        mainHandler.post {
            speechRecognizer?.destroy()
            speechRecognizer = null
            tts?.stop()
            tts?.shutdown()
            tts = null
            ttsReady = false
        }
    }
}
