package com.riko.ai.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.riko.ai.control.RikoDeviceController
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.model.RikoMessage
import com.riko.ai.network.RikoAiClient
import com.riko.ai.network.RikoKeyStore
import com.riko.ai.overlay.FloatingAssistantService
import com.riko.ai.viewmodel.RikoScreen
import com.riko.ai.viewmodel.RikoUiState
import com.riko.ai.voice.RikoVoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Application-scoped singleton coordinating Riko's Voice Engine, Conversation Mode,
 * Background Service lifecycle, Device Command Controller, and Gemini 4 AI Client.
 *
 * Keeps live voice amplitude in a dedicated [voiceAmplitude] flow read strictly inside
 * GPU Canvas DrawScope so surrounding Compose screens experience zero recomposition lag.
 */
object RikoAssistantCoordinator {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val aiClient = RikoAiClient()

    private val _uiState = MutableStateFlow(RikoUiState())
    val uiState: StateFlow<RikoUiState> = _uiState.asStateFlow()

    // Separate lightweight float flow read ONLY inside Canvas DrawScope -> 0 UI recompositions!
    private val _voiceAmplitude = MutableStateFlow(0.55f)
    val voiceAmplitude: StateFlow<Float> = _voiceAmplitude.asStateFlow()

    private var appContext: Context? = null
    private var voiceEngine: RikoVoiceEngine? = null
    private var deviceController: RikoDeviceController? = null

    private var requestJob: Job? = null
    private var autoHideWakeBallJob: Job? = null
    private var nextMessageId = 2L
    private var isActivityVisible = false

    fun initialize(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (deviceController == null) {
            deviceController = RikoDeviceController(app)
        }
        val micGranted = ContextCompat.checkSelfPermission(
            app,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        _uiState.update { it.copy(micPermissionGranted = micGranted) }

        if (voiceEngine == null) {
            voiceEngine = RikoVoiceEngine(
                context = app,
                onWakeWordTriggered = {
                    onWakeWordDetected()
                },
                onActiveListeningChanged = { active ->
                    onActiveListeningChangedInternal(active)
                },
                onPartialTranscript = { partial ->
                    _uiState.update {
                        it.copy(
                            livePartialTranscript = partial,
                            wakeBallCaption = if (partial.isNotBlank()) "“$partial”" else it.wakeBallCaption
                        )
                    }
                },
                onAmplitudeChanged = { amp ->
                    _voiceAmplitude.value = amp
                },
                onCommandFinalized = { command, viaWake ->
                    processFinalizedUserCommand(command, viaWake)
                },
                onSpeakingChanged = { speaking ->
                    onTtsSpeakingChangedInternal(speaking)
                },
                onConversationAutoPaused = {
                    _uiState.update {
                        it.copy(
                            conversationActive = false,
                            wakeBallCaption = "Paused active mic — say “Riko” anytime to resume"
                        )
                    }
                },
                onVoiceError = { msg ->
                    if (isActivityVisible) {
                        Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            ).apply {
                setConversationModeEnabled(_uiState.value.conversationModeEnabled)
                setWakeWordStandbyEnabled(_uiState.value.wakeWordEnabled)
            }
        }
    }

    fun navigateToDashboard() {
        _uiState.update { it.copy(currentScreen = RikoScreen.DASHBOARD) }
    }

    fun navigateToWelcome() {
        _uiState.update { it.copy(currentScreen = RikoScreen.WELCOME) }
    }

    fun setShowApiKeyDialog(show: Boolean) {
        _uiState.update { it.copy(showApiKeyDialog = show) }
    }

    fun setMicPermissionGranted(granted: Boolean) {
        _uiState.update { it.copy(micPermissionGranted = granted) }
        if (granted) {
            voiceEngine?.onForegroundOrServiceActive()
            if (_uiState.value.backgroundServiceEnabled) {
                appContext?.let { startBackgroundServiceSafely(it) }
            }
        }
    }

    fun setAssistantStateManual(newState: RikoAssistantState) {
        requestJob?.cancel()
        _voiceAmplitude.value = when (newState) {
            RikoAssistantState.IDLE -> 0.38f
            RikoAssistantState.LISTENING -> 0.82f
            RikoAssistantState.THINKING -> 0.65f
            RikoAssistantState.SPEAKING -> 0.90f
        }
        _uiState.update { it.copy(assistantState = newState) }
    }

    fun toggleFloatingBall(enabled: Boolean) {
        _uiState.update {
            it.copy(
                floatingBallEnabled = enabled,
                floatingBallExpanded = if (!enabled) false else it.floatingBallExpanded
            )
        }
    }

    fun setFloatingBallExpanded(expanded: Boolean) {
        _uiState.update { it.copy(floatingBallExpanded = expanded) }
    }

    fun setConversationModeEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                conversationModeEnabled = enabled,
                conversationActive = if (!enabled) false else it.conversationActive
            )
        }
        voiceEngine?.setConversationModeEnabled(enabled)
        if (enabled && voiceEngine?.hasMicPermission() == true) {
            startInteractiveVoiceTurn(fromWakeWord = false)
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        _uiState.update { it.copy(wakeWordEnabled = enabled) }
        voiceEngine?.setWakeWordStandbyEnabled(enabled)
    }

    fun setBackgroundControlEnabled(context: Context, enabled: Boolean) {
        _uiState.update { it.copy(backgroundServiceEnabled = enabled) }
        if (enabled) {
            startBackgroundServiceSafely(context.applicationContext)
        } else {
            runCatching {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, RikoBackgroundService::class.java)
                )
            }
        }
    }

    fun startBackgroundServiceSafely(context: Context) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return

        val intent = Intent(context, RikoBackgroundService::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    fun resetConversationHistory() {
        voiceEngine?.stopSpeaking()
        aiClient.resetConversation()
        _uiState.update { it.copy(messages = RikoUiState.defaultMessages()) }
    }

    fun onWakeWordDetected() {
        autoHideWakeBallJob?.cancel()
        _voiceAmplitude.value = 0.85f
        _uiState.update {
            it.copy(
                wakePopBallVisible = true,
                floatingBallExpanded = false,
                conversationActive = it.conversationModeEnabled,
                assistantState = RikoAssistantState.LISTENING,
                livePartialTranscript = "",
                wakeBallCaption = "I'm listening — go ahead…"
            )
        }
        syncSystemOverlay(state = RikoAssistantState.LISTENING, popBottomCenter = true)
    }

    fun dismissWakePopBall() {
        autoHideWakeBallJob?.cancel()
        voiceEngine?.stopSpeaking()
        voiceEngine?.stopActiveListeningAndResumeStandby()
        _uiState.update {
            it.copy(
                wakePopBallVisible = false,
                conversationActive = false,
                livePartialTranscript = ""
            )
        }
    }

    fun startInteractiveVoiceTurn(fromWakeWord: Boolean = false) {
        if (fromWakeWord) {
            onWakeWordDetected()
        } else {
            _uiState.update {
                it.copy(conversationActive = it.conversationModeEnabled)
            }
        }
        voiceEngine?.startActiveVoiceCapture(fromWakeWord = fromWakeWord)
    }

    fun handleOrbOrMicTap(): Boolean {
        val engine = voiceEngine ?: return false
        if (!engine.hasMicPermission()) return false

        when (_uiState.value.assistantState) {
            RikoAssistantState.SPEAKING -> {
                // Human barge-in: interrupt Riko speaking and immediately listen!
                engine.stopSpeaking()
                startInteractiveVoiceTurn(fromWakeWord = false)
            }
            RikoAssistantState.LISTENING -> {
                engine.stopActiveListeningAndResumeStandby()
                _uiState.update { it.copy(conversationActive = false) }
            }
            else -> {
                startInteractiveVoiceTurn(fromWakeWord = false)
            }
        }
        return true
    }

    fun onActivityResumed(context: Context) {
        isActivityVisible = true
        initialize(context)
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        setMicPermissionGranted(granted)
        voiceEngine?.onForegroundOrServiceActive()
    }

    fun onActivityPaused() {
        isActivityVisible = false
        // Keep Riko listening in the background when Background Control Service is active!
        if (!_uiState.value.backgroundServiceEnabled) {
            voiceEngine?.pauseAllListening()
        }
    }

    private fun onActiveListeningChangedInternal(active: Boolean) {
        if (active) {
            autoHideWakeBallJob?.cancel()
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.LISTENING,
                    conversationActive = it.conversationModeEnabled &&
                        (voiceEngine?.isConversationSessionActive() == true || it.conversationActive),
                    wakeBallCaption = if (it.wakePopBallVisible && it.livePartialTranscript.isBlank()) {
                        "Listening… take your time"
                    } else {
                        it.wakeBallCaption
                    }
                )
            }
            syncSystemOverlay(state = RikoAssistantState.LISTENING, popBottomCenter = false)
        } else if (_uiState.value.assistantState == RikoAssistantState.LISTENING) {
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.IDLE,
                    livePartialTranscript = ""
                )
            }
            syncSystemOverlay(state = RikoAssistantState.IDLE, popBottomCenter = false)
        }
    }

    private fun onTtsSpeakingChangedInternal(speaking: Boolean) {
        if (speaking) {
            autoHideWakeBallJob?.cancel()
            _voiceAmplitude.value = 0.90f
            _uiState.update { it.copy(assistantState = RikoAssistantState.SPEAKING) }
            syncSystemOverlay(state = RikoAssistantState.SPEAKING, popBottomCenter = false)
        } else {
            _voiceAmplitude.value = 0.40f
            _uiState.update { it.copy(assistantState = RikoAssistantState.IDLE) }
            syncSystemOverlay(state = RikoAssistantState.IDLE, popBottomCenter = false)
            // Only auto-dismiss the bottom-center ball if continuous Conversation Mode isn't waiting for next turn
            if (_uiState.value.wakePopBallVisible &&
                voiceEngine?.isConversationSessionActive() != true
            ) {
                scheduleWakeBallAutoDismiss(delayMs = 4200L)
            }
        }
    }

    fun processFinalizedUserCommand(
        rawPrompt: String,
        viaWakeWord: Boolean = false
    ) {
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty()) return
        val ctx = appContext ?: return

        requestJob?.cancel()
        autoHideWakeBallJob?.cancel()

        val timeLabel = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        val userMsg = RikoMessage(
            id = nextMessageId++,
            isFromRiko = false,
            text = trimmed,
            timestampLabel = timeLabel
        )

        // 1. Check instant local Phone Control Commands first (<30ms, zero lag!)
        val controlResult = deviceController?.tryExecute(trimmed)
        if (controlResult != null && controlResult.handled) {
            if (controlResult.stopConversationRequested) {
                voiceEngine?.stopActiveListeningAndResumeStandby()
                _uiState.update {
                    it.copy(
                        conversationActive = false,
                        wakePopBallVisible = false
                    )
                }
            }

            val rikoActionMsg = RikoMessage(
                id = nextMessageId++,
                isFromRiko = true,
                text = controlResult.spokenFeedback,
                timestampLabel = timeLabel
            )

            _uiState.update {
                it.copy(
                    wakePopBallVisible = if (controlResult.stopConversationRequested) {
                        false
                    } else {
                        it.wakePopBallVisible || viaWakeWord
                    },
                    livePartialTranscript = "",
                    wakeBallCaption = controlResult.spokenFeedback,
                    messages = it.messages + userMsg + rikoActionMsg
                )
            }

            // If it's a web search ("search what is a star"), also fetch a short 1-sentence human spoken answer!
            val followUpPrompt = controlResult.followUpAiPrompt
            if (followUpPrompt != null) {
                queryGeminiInternal(
                    ctx = ctx,
                    promptForModel = followUpPrompt,
                    appendUserBubble = false
                )
                return
            }

            // Pause continuous conversation when launching external full-screen apps (like YouTube)
            // so Riko stays in clean "Say 'Riko'" background wake-word standby over the opened app!
            if (!controlResult.stopConversationRequested) {
                voiceEngine?.stopActiveListeningAndResumeStandby()
                _uiState.update { it.copy(conversationActive = false) }
            }
            speakOrFallback(controlResult.spokenFeedback)
            return
        }

        // 2. Standard conversational turn -> query Gemini 4 Hydrogen
        _uiState.update {
            it.copy(
                wakePopBallVisible = it.wakePopBallVisible || viaWakeWord,
                assistantState = RikoAssistantState.THINKING,
                livePartialTranscript = "",
                wakeBallCaption = "Thinking…",
                messages = it.messages + userMsg
            )
        }
        queryGeminiInternal(ctx = ctx, promptForModel = trimmed, appendUserBubble = false)
    }

    private fun queryGeminiInternal(
        ctx: Context,
        promptForModel: String,
        appendUserBubble: Boolean
    ) {
        requestJob = scope.launch {
            voiceEngine?.setThinkingState(true)
            syncSystemOverlay(state = RikoAssistantState.THINKING, popBottomCenter = false)

            val apiKey = RikoKeyStore.getActiveApiKey(ctx)
            val result = aiClient.chat(userMessage = promptForModel, apiKey = apiKey)
            voiceEngine?.setThinkingState(false)

            val replyText = result.getOrElse { err ->
                "Sorry, I hit a quick connection snag (${err.message ?: "network error"}). Try asking me again in a moment."
            }

            val replyTime = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            val rikoMsg = RikoMessage(
                id = nextMessageId++,
                isFromRiko = true,
                text = replyText,
                timestampLabel = replyTime
            )

            _uiState.update {
                val updatedList = if (appendUserBubble) {
                    it.messages + RikoMessage(nextMessageId++, false, promptForModel, replyTime) + rikoMsg
                } else {
                    it.messages + rikoMsg
                }
                it.copy(
                    assistantState = RikoAssistantState.SPEAKING,
                    wakeBallCaption = replyText,
                    messages = updatedList
                )
            }

            speakOrFallback(replyText)
        }
    }

    private fun speakOrFallback(replyText: String) {
        val ttsStarted = voiceEngine?.speakReply(replyText) ?: false
        if (!ttsStarted) {
            scope.launch {
                val approxDurationMs = (replyText.length * 42L).coerceIn(1800L, 4800L)
                delay(approxDurationMs)
                _uiState.update { it.copy(assistantState = RikoAssistantState.IDLE) }
                voiceEngine?.scheduleNextListenWindow(delayMs = 320L)
            }
        }
    }

    private fun syncSystemOverlay(
        state: RikoAssistantState,
        popBottomCenter: Boolean
    ) {
        val ctx = appContext ?: return
        if (!Settings.canDrawOverlays(ctx)) return
        // Pop system overlay over other apps whenever Riko isn't currently visible or wake word triggers
        if (popBottomCenter || !isActivityVisible) {
            val intent = Intent(ctx, FloatingAssistantService::class.java).apply {
                putExtra(FloatingAssistantService.EXTRA_ASSISTANT_STATE, state.name)
                putExtra(FloatingAssistantService.EXTRA_POP_BOTTOM_CENTER, popBottomCenter)
            }
            runCatching { ctx.startService(intent) }
        }
    }

    private fun scheduleWakeBallAutoDismiss(delayMs: Long) {
        autoHideWakeBallJob?.cancel()
        autoHideWakeBallJob = scope.launch {
            delay(delayMs)
            if (_uiState.value.assistantState == RikoAssistantState.IDLE &&
                voiceEngine?.isConversationSessionActive() != true
            ) {
                _uiState.update { it.copy(wakePopBallVisible = false) }
            }
        }
    }
}
