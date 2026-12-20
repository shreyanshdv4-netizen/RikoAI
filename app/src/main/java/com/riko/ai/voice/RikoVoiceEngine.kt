package com.riko.ai.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.riko.ai.network.RikoAiClient
import java.util.Locale

/**
 * Coordinates Android SpeechRecognizer (both continuous passive "Riko" wake-word
 * listening and active voice command capture) and Android TextToSpeech output.
 */
class RikoVoiceEngine(
    private val context: Context,
    private val onWakeWordTriggered: () -> Unit,
    private val onActiveListeningChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onAmplitudeChanged: (Float) -> Unit,
    private val onCommandFinalized: (command: String, viaWakeWord: Boolean) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onVoiceError: (String) -> Unit
) {
    private enum class ListenMode {
        NONE,
        PASSIVE_WAKE,
        ACTIVE_COMMAND
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false

    private var listenMode: ListenMode = ListenMode.NONE
    private var wakeWordStandbyEnabled: Boolean = true
    private var isCurrentlySpeaking: Boolean = false
    private var isBusyThinking: Boolean = false

    private var wakeTriggeredInCurrentUtterance: Boolean = false
    private var activeSessionFromWakeWord: Boolean = false
    private var latestPartialText: String = ""

    private val restartWakeRunnable = Runnable {
        if (wakeWordStandbyEnabled &&
            !isCurrentlySpeaking &&
            !isBusyThinking &&
            listenMode == ListenMode.NONE &&
            hasMicPermission()
        ) {
            startRecognizerInternal(ListenMode.PASSIVE_WAKE, fromWake = false)
        }
    }

    init {
        initTts()
    }

    private fun initTts() {
        textToSpeech = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val tts = textToSpeech ?: return@TextToSpeech
                val localeResult = tts.setLanguage(Locale.getDefault())
                if (localeResult == TextToSpeech.LANG_MISSING_DATA ||
                    localeResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    tts.setLanguage(Locale.US)
                }
                tts.setSpeechRate(1.03f)
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            isCurrentlySpeaking = true
                            onSpeakingChanged(true)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            isCurrentlySpeaking = false
                            onSpeakingChanged(false)
                            schedulePassiveWakeIfNeeded(delayMs = 450L)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            isCurrentlySpeaking = false
                            onSpeakingChanged(false)
                            schedulePassiveWakeIfNeeded(delayMs = 550L)
                        }
                    }
                })
                ttsReady = true
            }
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun setWakeWordStandbyEnabled(enabled: Boolean) {
        wakeWordStandbyEnabled = enabled
        mainHandler.removeCallbacks(restartWakeRunnable)
        if (enabled) {
            if (listenMode == ListenMode.NONE && !isCurrentlySpeaking && !isBusyThinking) {
                schedulePassiveWakeIfNeeded(delayMs = 200L)
            }
        } else if (listenMode == ListenMode.PASSIVE_WAKE) {
            stopRecognizerInternal()
        }
    }

    fun setThinkingState(thinking: Boolean) {
        isBusyThinking = thinking
        if (thinking) {
            stopRecognizerInternal()
        } else if (!isCurrentlySpeaking) {
            schedulePassiveWakeIfNeeded(delayMs = 450L)
        }
    }

    /**
     * Starts immediate active voice capture (e.g., user tapped the Riko orb, mic button,
     * floating ball, or said the "Riko" wake word).
     */
    fun startActiveVoiceCapture(fromWakeWord: Boolean = false) {
        if (!hasMicPermission()) {
            onVoiceError("Microphone permission is needed so Riko AI can hear you.")
            return
        }
        stopSpeaking()
        mainHandler.removeCallbacks(restartWakeRunnable)
        startRecognizerInternal(ListenMode.ACTIVE_COMMAND, fromWake = fromWakeWord)
    }

    fun stopActiveListeningAndResumeStandby() {
        stopRecognizerInternal()
        onActiveListeningChanged(false)
        schedulePassiveWakeIfNeeded(delayMs = 500L)
    }

    fun speakReply(rawText: String): Boolean {
        val cleanSpeech = RikoAiClient.cleanForSpeech(rawText)
        if (!ttsReady || cleanSpeech.isBlank()) {
            return false
        }
        stopRecognizerInternal()
        isCurrentlySpeaking = true
        onSpeakingChanged(true)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val res = textToSpeech?.speak(
            cleanSpeech,
            TextToSpeech.QUEUE_FLUSH,
            params,
            "riko_voice_${System.currentTimeMillis()}"
        )
        if (res == TextToSpeech.ERROR) {
            isCurrentlySpeaking = false
            onSpeakingChanged(false)
            schedulePassiveWakeIfNeeded(delayMs = 500L)
            return false
        }
        return true
    }

    fun stopSpeaking() {
        if (isCurrentlySpeaking) {
            textToSpeech?.stop()
            isCurrentlySpeaking = false
            onSpeakingChanged(false)
        }
    }

    fun onAppResumed() {
        if (wakeWordStandbyEnabled && hasMicPermission() && listenMode == ListenMode.NONE) {
            schedulePassiveWakeIfNeeded(delayMs = 350L)
        }
    }

    fun onAppPaused() {
        mainHandler.removeCallbacks(restartWakeRunnable)
        stopRecognizerInternal()
    }

    fun destroy() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching {
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
    }

    private fun schedulePassiveWakeIfNeeded(delayMs: Long) {
        mainHandler.removeCallbacks(restartWakeRunnable)
        if (wakeWordStandbyEnabled && !isCurrentlySpeaking && !isBusyThinking && hasMicPermission()) {
            mainHandler.postDelayed(restartWakeRunnable, delayMs)
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            return null
        }
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(recognitionListener)
            }
        }
        return speechRecognizer
    }

    private fun startRecognizerInternal(targetMode: ListenMode, fromWake: Boolean) {
        stopRecognizerInternal()
        val recognizer = ensureRecognizer()
        if (recognizer == null) {
            if (targetMode == ListenMode.ACTIVE_COMMAND) {
                onVoiceError("Google Speech Recognition service is unavailable on this device.")
            }
            return
        }

        listenMode = targetMode
        wakeTriggeredInCurrentUtterance = false
        activeSessionFromWakeWord = fromWake
        latestPartialText = ""

        if (targetMode == ListenMode.ACTIVE_COMMAND) {
            onActiveListeningChanged(true)
            onPartialTranscript("")
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (targetMode == ListenMode.PASSIVE_WAKE) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    900L
                )
            } else {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    1200L
                )
            }
        }

        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            listenMode = ListenMode.NONE
            if (targetMode == ListenMode.ACTIVE_COMMAND) {
                onActiveListeningChanged(false)
                onVoiceError("Could not start microphone listener.")
            } else {
                schedulePassiveWakeIfNeeded(delayMs = 1500L)
            }
        }
    }

    private fun stopRecognizerInternal() {
        val current = listenMode
        listenMode = ListenMode.NONE
        if (current != ListenMode.NONE) {
            runCatching { speechRecognizer?.cancel() }
        }
    }

    private fun resetRecognizerInstance() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            if (listenMode == ListenMode.ACTIVE_COMMAND || wakeTriggeredInCurrentUtterance) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.22f, 1.0f)
                onAmplitudeChanged(normalized)
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            val failedMode = listenMode
            val hadWake = wakeTriggeredInCurrentUtterance
            val fallbackPartial = latestPartialText.trim()
            listenMode = ListenMode.NONE

            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_CLIENT
            ) {
                resetRecognizerInstance()
            }

            if (failedMode == ListenMode.PASSIVE_WAKE) {
                if (hadWake) {
                    val cmd = RikoWakeWordMatcher.extractCommandAfterWakeWord(fallbackPartial)
                    if (cmd.isNotBlank()) {
                        onActiveListeningChanged(false)
                        onCommandFinalized(cmd, true)
                        return
                    }
                    // User said "Riko" then paused -> immediately listen for their command!
                    startRecognizerInternal(ListenMode.ACTIVE_COMMAND, fromWake = true)
                    return
                }
                val backoff = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1600L else 650L
                schedulePassiveWakeIfNeeded(delayMs = backoff)
            } else if (failedMode == ListenMode.ACTIVE_COMMAND) {
                if (fallbackPartial.isNotBlank()) {
                    onActiveListeningChanged(false)
                    onCommandFinalized(fallbackPartial, activeSessionFromWakeWord)
                    return
                }
                onActiveListeningChanged(false)
                if (error != SpeechRecognizer.ERROR_NO_MATCH &&
                    error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT &&
                    error != SpeechRecognizer.ERROR_CLIENT
                ) {
                    onVoiceError("Voice capture interrupted (code $error). Tap the Riko orb to retry.")
                }
                schedulePassiveWakeIfNeeded(delayMs = 600L)
            }
        }

        override fun onResults(results: Bundle?) {
            val finishedMode = listenMode
            val hadWake = wakeTriggeredInCurrentUtterance
            val wasFromWake = activeSessionFromWakeWord
            listenMode = ListenMode.NONE

            val candidates = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                .orEmpty()
            val topText = candidates.firstOrNull()?.trim().orEmpty().ifEmpty {
                latestPartialText.trim()
            }

            if (finishedMode == ListenMode.PASSIVE_WAKE) {
                val matchedCandidate = candidates.firstOrNull {
                    RikoWakeWordMatcher.containsWakeWord(it)
                } ?: topText.takeIf { hadWake || RikoWakeWordMatcher.containsWakeWord(it) }

                if (matchedCandidate != null) {
                    if (!hadWake) {
                        onWakeWordTriggered()
                    }
                    val command = RikoWakeWordMatcher.extractCommandAfterWakeWord(matchedCandidate)
                    if (command.isNotBlank()) {
                        onActiveListeningChanged(false)
                        onCommandFinalized(command, true)
                    } else {
                        // User just said "Riko" -> stay popped up at bottom-center and capture their question!
                        startRecognizerInternal(ListenMode.ACTIVE_COMMAND, fromWake = true)
                    }
                } else {
                    schedulePassiveWakeIfNeeded(delayMs = 350L)
                }
            } else if (finishedMode == ListenMode.ACTIVE_COMMAND) {
                onActiveListeningChanged(false)
                if (topText.isNotBlank()) {
                    // Strip leading "Riko" if the user repeated the wake word in active mode
                    val cleaned = if (RikoWakeWordMatcher.containsWakeWord(topText)) {
                        RikoWakeWordMatcher.extractCommandAfterWakeWord(topText).ifBlank { topText }
                    } else {
                        topText
                    }
                    onCommandFinalized(cleaned, wasFromWake)
                } else {
                    schedulePassiveWakeIfNeeded(delayMs = 500L)
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isEmpty()) return
            latestPartialText = partial

            if (listenMode == ListenMode.PASSIVE_WAKE) {
                if (!wakeTriggeredInCurrentUtterance &&
                    RikoWakeWordMatcher.containsWakeWord(partial)
                ) {
                    wakeTriggeredInCurrentUtterance = true
                    onWakeWordTriggered()
                    onActiveListeningChanged(true)
                }
                if (wakeTriggeredInCurrentUtterance) {
                    val afterWake = RikoWakeWordMatcher.extractCommandAfterWakeWord(partial)
                    onPartialTranscript(afterWake.ifEmpty { "Riko…" })
                }
            } else if (listenMode == ListenMode.ACTIVE_COMMAND) {
                onPartialTranscript(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
