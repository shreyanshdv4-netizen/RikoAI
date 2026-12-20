package com.riko.ai.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import com.riko.ai.network.RikoAiClient
import java.util.Locale

/**
 * Coordinates Android SpeechRecognizer and human-like TextToSpeech with:
 * 1. Continuous Conversation Mode (repetitive listening after every Riko reply without re-clicking mic)
 * 2. Human Turn-Waiting ([RikoTurnDetector] buffers mid-sentence breath pauses until the question finishes)
 * 3. Always-on "Riko" wake-word detection (works in foreground & [com.riko.ai.service.RikoBackgroundService])
 * 4. Throttled amplitude updates & debounced binder calls for zero lag
 */
class RikoVoiceEngine(
    private val context: Context,
    private val onWakeWordTriggered: () -> Unit,
    private val onActiveListeningChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onAmplitudeChanged: (Float) -> Unit,
    private val onCommandFinalized: (command: String, viaWakeWord: Boolean) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onConversationAutoPaused: () -> Unit,
    private val onVoiceError: (String) -> Unit
) {
    private enum class ListenMode {
        NONE,
        PASSIVE_WAKE,
        ACTIVE_COMMAND
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false

    private var listenMode: ListenMode = ListenMode.NONE
    private var wakeWordStandbyEnabled: Boolean = true
    private var conversationModeEnabled: Boolean = true
    private var conversationSessionActive: Boolean = false
    private var consecutiveSilentTurns: Int = 0

    private var isCurrentlySpeaking: Boolean = false
    private var isBusyThinking: Boolean = false

    private var wakeTriggeredInCurrentUtterance: Boolean = false
    private var activeSessionFromWakeWord: Boolean = false
    private var latestPartialText: String = ""

    // Human turn-waiting buffer for mid-question pauses
    private var bufferedQuestionPrefix: String = ""
    private var waitingForQuestionContinuation: Boolean = false

    // Throttling timestamp to prevent UI lag from 50Hz RMS callbacks
    private var lastAmplitudeDispatchMs: Long = 0L

    private val startScheduledListenerRunnable = Runnable {
        if (isCurrentlySpeaking || isBusyThinking || !hasMicPermission()) return@Runnable
        if (listenMode != ListenMode.NONE) return@Runnable

        if (conversationModeEnabled && conversationSessionActive) {
            startRecognizerInternal(
                targetMode = ListenMode.ACTIVE_COMMAND,
                fromWake = activeSessionFromWakeWord,
                keepBuffer = waitingForQuestionContinuation
            )
        } else if (wakeWordStandbyEnabled) {
            startRecognizerInternal(
                targetMode = ListenMode.PASSIVE_WAKE,
                fromWake = false,
                keepBuffer = false
            )
        }
    }

    init {
        initHumanTts()
    }

    private fun initHumanTts() {
        textToSpeech = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val tts = textToSpeech ?: return@TextToSpeech
                val localeResult = tts.setLanguage(Locale.getDefault())
                if (localeResult == TextToSpeech.LANG_MISSING_DATA ||
                    localeResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    tts.setLanguage(Locale.US)
                }

                // Select highest-quality local offline English voice for zero-lag human speech
                runCatching {
                    val targetLang = tts.voice?.locale?.language ?: "en"
                    val bestVoice = tts.voices
                        ?.filter { v ->
                            !v.isNetworkConnectionRequired &&
                                v.locale.language.equals(targetLang, ignoreCase = true)
                        }
                        ?.maxByOrNull { v ->
                            var score = v.quality
                            if (v.quality >= Voice.QUALITY_HIGH) score += 200
                            if (!v.features.contains("legacySetLanguageVoice")) score += 50
                            score
                        }
                    if (bestVoice != null) {
                        tts.voice = bestVoice
                    }
                }

                // Natural warm human cadence
                tts.setSpeechRate(0.99f)
                tts.setPitch(1.02f)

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
                            // Repetitive listening: automatically re-open mic right after Riko finishes talking!
                            scheduleNextListenWindow(delayMs = 340L)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            isCurrentlySpeaking = false
                            onSpeakingChanged(false)
                            scheduleNextListenWindow(delayMs = 450L)
                        }
                    }
                })
                ttsReady = true
            }
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun setConversationModeEnabled(enabled: Boolean) {
        conversationModeEnabled = enabled
        if (!enabled) {
            conversationSessionActive = false
            bufferedQuestionPrefix = ""
            waitingForQuestionContinuation = false
            if (listenMode == ListenMode.ACTIVE_COMMAND) {
                stopRecognizerInternal()
                onActiveListeningChanged(false)
                scheduleNextListenWindow(delayMs = 300L)
            }
        }
    }

    fun isConversationSessionActive(): Boolean = conversationSessionActive

    fun setWakeWordStandbyEnabled(enabled: Boolean) {
        wakeWordStandbyEnabled = enabled
        mainHandler.removeCallbacks(startScheduledListenerRunnable)
        if (enabled) {
            if (listenMode == ListenMode.NONE && !isCurrentlySpeaking && !isBusyThinking) {
                scheduleNextListenWindow(delayMs = 220L)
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
            scheduleNextListenWindow(delayMs = 350L)
        }
    }

    /**
     * Starts immediate active voice capture. When [conversationModeEnabled] is true,
     * this also activates repetitive back-and-forth conversation so the user doesn't
     * have to tap the mic again after Riko responds.
     */
    fun startActiveVoiceCapture(fromWakeWord: Boolean = false) {
        if (!hasMicPermission()) {
            onVoiceError("Microphone permission is needed so Riko AI can hear you.")
            return
        }
        stopSpeaking()
        mainHandler.removeCallbacks(startScheduledListenerRunnable)
        conversationSessionActive = conversationModeEnabled
        consecutiveSilentTurns = 0
        bufferedQuestionPrefix = ""
        waitingForQuestionContinuation = false

        // Short 130ms binder gap avoids SpeechRecognizer stutter on Android 12-15
        stopRecognizerInternal()
        mainHandler.postDelayed({
            if (!isBusyThinking && !isCurrentlySpeaking) {
                startRecognizerInternal(
                    targetMode = ListenMode.ACTIVE_COMMAND,
                    fromWake = fromWakeWord,
                    keepBuffer = false
                )
            }
        }, 130L)
    }

    /**
     * Ends active repetitive listening and returns to passive "Riko" wake-word standby.
     */
    fun stopActiveListeningAndResumeStandby() {
        conversationSessionActive = false
        consecutiveSilentTurns = 0
        bufferedQuestionPrefix = ""
        waitingForQuestionContinuation = false
        stopRecognizerInternal()
        onActiveListeningChanged(false)
        scheduleNextListenWindow(delayMs = 450L)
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
            scheduleNextListenWindow(delayMs = 450L)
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

    fun onForegroundOrServiceActive() {
        if (hasMicPermission() && listenMode == ListenMode.NONE && !isCurrentlySpeaking && !isBusyThinking) {
            scheduleNextListenWindow(delayMs = 300L)
        }
    }

    fun pauseAllListening() {
        mainHandler.removeCallbacks(startScheduledListenerRunnable)
        conversationSessionActive = false
        bufferedQuestionPrefix = ""
        waitingForQuestionContinuation = false
        stopRecognizerInternal()
        onActiveListeningChanged(false)
    }

    fun destroy() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
    }

    fun scheduleNextListenWindow(delayMs: Long) {
        mainHandler.removeCallbacks(startScheduledListenerRunnable)
        if (!isCurrentlySpeaking && !isBusyThinking && hasMicPermission()) {
            if ((conversationModeEnabled && conversationSessionActive) || wakeWordStandbyEnabled) {
                mainHandler.postDelayed(startScheduledListenerRunnable, delayMs)
            }
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            return null
        }
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(recognitionListener)
            }
        }
        return speechRecognizer
    }

    private fun startRecognizerInternal(
        targetMode: ListenMode,
        fromWake: Boolean,
        keepBuffer: Boolean
    ) {
        stopRecognizerInternal()
        val recognizer = ensureRecognizer()
        if (recognizer == null) {
            if (targetMode == ListenMode.ACTIVE_COMMAND) {
                onVoiceError("Speech recognition service is unavailable on this device.")
            }
            return
        }

        listenMode = targetMode
        wakeTriggeredInCurrentUtterance = false
        activeSessionFromWakeWord = fromWake
        latestPartialText = ""
        if (!keepBuffer) {
            bufferedQuestionPrefix = ""
            waitingForQuestionContinuation = false
        }

        if (targetMode == ListenMode.ACTIVE_COMMAND) {
            onActiveListeningChanged(true)
            if (keepBuffer && bufferedQuestionPrefix.isNotBlank()) {
                onPartialTranscript("$bufferedQuestionPrefix …")
            } else {
                onPartialTranscript("")
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)

            if (targetMode == ListenMode.PASSIVE_WAKE) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    1100L
                )
            } else {
                // Generous human turn-waiting silence windows so Riko never cuts off your question!
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2900L)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    2300L
                )
            }
        }

        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            listenMode = ListenMode.NONE
            resetRecognizerInstance()
            scheduleNextListenWindow(delayMs = 1200L)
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
                val now = SystemClock.uptimeMillis()
                // Throttle to ~11fps max to keep CPU & UI 100% lag-free
                if (now - lastAmplitudeDispatchMs >= 90L) {
                    lastAmplitudeDispatchMs = now
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.22f, 1.0f)
                    onAmplitudeChanged(normalized)
                }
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
                error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_SERVER
            ) {
                resetRecognizerInstance()
            }

            if (failedMode == ListenMode.PASSIVE_WAKE) {
                if (hadWake) {
                    val cmd = RikoWakeWordMatcher.extractCommandAfterWakeWord(fallbackPartial)
                    if (cmd.isNotBlank()) {
                        conversationSessionActive = conversationModeEnabled
                        onActiveListeningChanged(false)
                        onCommandFinalized(cmd, true)
                        return
                    }
                    conversationSessionActive = conversationModeEnabled
                    mainHandler.postDelayed({
                        startRecognizerInternal(
                            targetMode = ListenMode.ACTIVE_COMMAND,
                            fromWake = true,
                            keepBuffer = false
                        )
                    }, 140L)
                    return
                }
                val backoff = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1400L else 550L
                scheduleNextListenWindow(delayMs = backoff)
            } else if (failedMode == ListenMode.ACTIVE_COMMAND) {
                // If we were waiting for the user to finish a mid-sentence pause and they stopped talking,
                // combine and submit their buffered question right away!
                val combined = RikoTurnDetector.combineBufferedParts(
                    bufferedQuestionPrefix,
                    fallbackPartial
                )
                if (combined.isNotBlank()) {
                    bufferedQuestionPrefix = ""
                    waitingForQuestionContinuation = false
                    consecutiveSilentTurns = 0
                    onActiveListeningChanged(false)
                    onCommandFinalized(combined, activeSessionFromWakeWord)
                    return
                }

                // In Conversation Mode, automatically keep listening through silent pauses without clicking mic!
                if (conversationModeEnabled && conversationSessionActive &&
                    (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_CLIENT)
                ) {
                    consecutiveSilentTurns++
                    if (consecutiveSilentTurns <= MAX_SILENT_CONVERSATION_CYCLES) {
                        scheduleNextListenWindow(delayMs = 280L)
                        return
                    } else {
                        // Gently rest into "Riko" wake-word standby after ~45s of total silence
                        conversationSessionActive = false
                        consecutiveSilentTurns = 0
                        onActiveListeningChanged(false)
                        onConversationAutoPaused()
                        scheduleNextListenWindow(delayMs = 500L)
                        return
                    }
                }

                onActiveListeningChanged(false)
                scheduleNextListenWindow(delayMs = 600L)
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
                    conversationSessionActive = conversationModeEnabled
                    consecutiveSilentTurns = 0
                    val command = RikoWakeWordMatcher.extractCommandAfterWakeWord(matchedCandidate)
                    if (command.isNotBlank()) {
                        if (RikoTurnDetector.seemsIncompleteQuestion(command)) {
                            // User said "Riko can you..." and paused mid-thought -> wait for the rest!
                            bufferedQuestionPrefix = command
                            waitingForQuestionContinuation = true
                            mainHandler.postDelayed({
                                startRecognizerInternal(
                                    targetMode = ListenMode.ACTIVE_COMMAND,
                                    fromWake = true,
                                    keepBuffer = true
                                )
                            }, 140L)
                        } else {
                            onActiveListeningChanged(false)
                            onCommandFinalized(command, true)
                        }
                    } else {
                        mainHandler.postDelayed({
                            startRecognizerInternal(
                                targetMode = ListenMode.ACTIVE_COMMAND,
                                fromWake = true,
                                keepBuffer = false
                            )
                        }, 140L)
                    }
                } else {
                    scheduleNextListenWindow(delayMs = 300L)
                }
            } else if (finishedMode == ListenMode.ACTIVE_COMMAND) {
                if (topText.isNotBlank()) {
                    consecutiveSilentTurns = 0
                    val stripped = if (!waitingForQuestionContinuation &&
                        RikoWakeWordMatcher.containsWakeWord(topText)
                    ) {
                        RikoWakeWordMatcher.extractCommandAfterWakeWord(topText).ifBlank { topText }
                    } else {
                        topText
                    }

                    val combined = RikoTurnDetector.combineBufferedParts(
                        bufferedQuestionPrefix,
                        stripped
                    )

                    // Wait for user to finish question if this was a mid-sentence breath pause!
                    if (!waitingForQuestionContinuation &&
                        RikoTurnDetector.seemsIncompleteQuestion(combined)
                    ) {
                        bufferedQuestionPrefix = combined
                        waitingForQuestionContinuation = true
                        onPartialTranscript("$combined …")
                        mainHandler.postDelayed({
                            startRecognizerInternal(
                                targetMode = ListenMode.ACTIVE_COMMAND,
                                fromWake = wasFromWake,
                                keepBuffer = true
                            )
                        }, 140L)
                        return
                    }

                    bufferedQuestionPrefix = ""
                    waitingForQuestionContinuation = false
                    onActiveListeningChanged(false)
                    onCommandFinalized(combined, wasFromWake)
                } else if (bufferedQuestionPrefix.isNotBlank()) {
                    val flushed = bufferedQuestionPrefix
                    bufferedQuestionPrefix = ""
                    waitingForQuestionContinuation = false
                    onActiveListeningChanged(false)
                    onCommandFinalized(flushed, wasFromWake)
                } else {
                    if (conversationModeEnabled && conversationSessionActive) {
                        scheduleNextListenWindow(delayMs = 280L)
                    } else {
                        onActiveListeningChanged(false)
                        scheduleNextListenWindow(delayMs = 450L)
                    }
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
                    conversationSessionActive = conversationModeEnabled
                    onWakeWordTriggered()
                    onActiveListeningChanged(true)
                }
                if (wakeTriggeredInCurrentUtterance) {
                    val afterWake = RikoWakeWordMatcher.extractCommandAfterWakeWord(partial)
                    onPartialTranscript(afterWake.ifEmpty { "Riko…" })
                }
            } else if (listenMode == ListenMode.ACTIVE_COMMAND) {
                consecutiveSilentTurns = 0
                val display = RikoTurnDetector.combineBufferedParts(
                    bufferedQuestionPrefix,
                    partial
                )
                onPartialTranscript(display)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    companion object {
        private const val MAX_SILENT_CONVERSATION_CYCLES = 6
    }
}
