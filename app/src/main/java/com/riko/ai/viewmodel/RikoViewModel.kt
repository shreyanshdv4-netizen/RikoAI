package com.riko.ai.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.model.RikoMessage
import com.riko.ai.network.RikoAiClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RikoScreen {
    WELCOME,
    DASHBOARD
}

data class RikoUiState(
    val currentScreen: RikoScreen = RikoScreen.WELCOME,
    val assistantState: RikoAssistantState = RikoAssistantState.IDLE,
    val floatingBallEnabled: Boolean = true,
    val floatingBallExpanded: Boolean = false,
    val wakeWordEnabled: Boolean = true,
    val micPermissionGranted: Boolean = false,
    val wakePopBallVisible: Boolean = false,
    val livePartialTranscript: String = "",
    val wakeBallCaption: String = "Say \"Riko\" anytime…",
    val audioAmplitude: Float = 0.65f,
    val showApiKeyDialog: Boolean = false,
    val messages: List<RikoMessage> = defaultMessages()
) {
    companion object {
        fun defaultMessages(): List<RikoMessage> = listOf(
            RikoMessage(
                id = 1L,
                isFromRiko = true,
                text = "Hi! I'm Riko AI, connected to live Gemini intelligence. Say \"Riko\" out loud to pop up my holographic assistant orb at the bottom-center of your screen, or tap my orb to talk!",
                timestampLabel = "Ready"
            )
        )
    }
}

class RikoViewModel : ViewModel() {

    private val aiClient = RikoAiClient()
    private val _uiState = MutableStateFlow(RikoUiState())
    val uiState: StateFlow<RikoUiState> = _uiState.asStateFlow()

    private var requestJob: Job? = null
    private var autoHideWakeBallJob: Job? = null
    private var nextMessageId = 2L

    fun navigateToDashboard() {
        _uiState.update { it.copy(currentScreen = RikoScreen.DASHBOARD) }
    }

    fun navigateToWelcome() {
        _uiState.update { it.copy(currentScreen = RikoScreen.WELCOME) }
    }

    fun setMicPermissionGranted(granted: Boolean) {
        _uiState.update { it.copy(micPermissionGranted = granted) }
    }

    fun setShowApiKeyDialog(show: Boolean) {
        _uiState.update { it.copy(showApiKeyDialog = show) }
    }

    fun resetConversationHistory() {
        aiClient.resetConversation()
        _uiState.update {
            it.copy(messages = RikoUiState.defaultMessages())
        }
    }

    fun setAssistantStateManual(newState: RikoAssistantState) {
        requestJob?.cancel()
        _uiState.update {
            it.copy(
                assistantState = newState,
                audioAmplitude = when (newState) {
                    RikoAssistantState.IDLE -> 0.38f
                    RikoAssistantState.LISTENING -> 0.82f
                    RikoAssistantState.THINKING -> 0.65f
                    RikoAssistantState.SPEAKING -> 0.90f
                }
            )
        }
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

    fun setWakeWordEnabled(enabled: Boolean) {
        _uiState.update { it.copy(wakeWordEnabled = enabled) }
    }

    /**
     * Triggered immediately when the user says "Riko" — pops the holographic
     * Riko ball into the bottom-center of the screen in LISTENING state.
     */
    fun onWakeWordDetected() {
        autoHideWakeBallJob?.cancel()
        _uiState.update {
            it.copy(
                wakePopBallVisible = true,
                floatingBallExpanded = false,
                assistantState = RikoAssistantState.LISTENING,
                livePartialTranscript = "",
                wakeBallCaption = "I'm listening — go ahead…",
                audioAmplitude = 0.85f
            )
        }
    }

    fun dismissWakePopBall() {
        autoHideWakeBallJob?.cancel()
        _uiState.update {
            it.copy(
                wakePopBallVisible = false,
                livePartialTranscript = ""
            )
        }
    }

    fun onActiveVoiceListeningChanged(active: Boolean) {
        if (active) {
            autoHideWakeBallJob?.cancel()
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.LISTENING,
                    wakeBallCaption = if (it.wakePopBallVisible) {
                        "Listening… speak now"
                    } else {
                        it.wakeBallCaption
                    }
                )
            }
        } else if (_uiState.value.assistantState == RikoAssistantState.LISTENING) {
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.IDLE,
                    livePartialTranscript = ""
                )
            }
        }
    }

    fun onLivePartialTranscript(partial: String) {
        _uiState.update {
            it.copy(
                livePartialTranscript = partial,
                wakeBallCaption = if (partial.isNotBlank()) {
                    "“$partial”"
                } else {
                    it.wakeBallCaption
                }
            )
        }
    }

    fun onVoiceAmplitude(amplitude: Float) {
        _uiState.update { it.copy(audioAmplitude = amplitude) }
    }

    fun onTtsSpeakingStateChanged(speaking: Boolean) {
        if (speaking) {
            autoHideWakeBallJob?.cancel()
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.SPEAKING,
                    audioAmplitude = 0.92f
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.IDLE,
                    audioAmplitude = 0.40f
                )
            }
            if (_uiState.value.wakePopBallVisible) {
                scheduleWakeBallAutoDismiss(delayMs = 4200L)
            }
        }
    }

    fun submitUserPrompt(
        prompt: String,
        apiKey: String,
        viaWakeWord: Boolean = false,
        onThinkingChanged: (Boolean) -> Unit = {},
        onSpeakReply: (String) -> Boolean = { false }
    ) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return

        requestJob?.cancel()
        autoHideWakeBallJob?.cancel()

        val timeLabel = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        val userMsg = RikoMessage(
            id = nextMessageId++,
            isFromRiko = false,
            text = trimmed,
            timestampLabel = timeLabel
        )

        _uiState.update {
            it.copy(
                wakePopBallVisible = it.wakePopBallVisible || viaWakeWord,
                assistantState = RikoAssistantState.THINKING,
                livePartialTranscript = "",
                wakeBallCaption = "Thinking about “$trimmed”…",
                audioAmplitude = 0.68f,
                messages = it.messages + userMsg
            )
        }

        requestJob = viewModelScope.launch {
            onThinkingChanged(true)
            val result = aiClient.chat(userMessage = trimmed, apiKey = apiKey)
            onThinkingChanged(false)

            val replyText = result.getOrElse { err ->
                "I couldn't reach Gemini right now (${err.message ?: "network error"}). Please check your internet connection or API key settings."
            }

            val replyTime = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            val rikoMsg = RikoMessage(
                id = nextMessageId++,
                isFromRiko = true,
                text = replyText,
                timestampLabel = replyTime
            )

            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.SPEAKING,
                    wakeBallCaption = replyText,
                    audioAmplitude = 0.92f,
                    messages = it.messages + rikoMsg
                )
            }

            val ttsStarted = onSpeakReply(replyText)
            if (!ttsStarted) {
                // Fallback speaking animation window if device TTS engine is silent/unavailable
                val approxDurationMs = (replyText.length * 45L).coerceIn(2200L, 5500L)
                delay(approxDurationMs)
                _uiState.update {
                    it.copy(
                        assistantState = RikoAssistantState.IDLE,
                        audioAmplitude = 0.40f
                    )
                }
                if (_uiState.value.wakePopBallVisible) {
                    scheduleWakeBallAutoDismiss(delayMs = 3500L)
                }
            }
        }
    }

    private fun scheduleWakeBallAutoDismiss(delayMs: Long) {
        autoHideWakeBallJob?.cancel()
        autoHideWakeBallJob = viewModelScope.launch {
            delay(delayMs)
            if (_uiState.value.assistantState == RikoAssistantState.IDLE) {
                _uiState.update { it.copy(wakePopBallVisible = false) }
            }
        }
    }
}
