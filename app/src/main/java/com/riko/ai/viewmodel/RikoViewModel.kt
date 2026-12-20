package com.riko.ai.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.model.RikoMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RikoScreen {
    WELCOME,
    DASHBOARD
}

data class RikoUiState(
    val currentScreen: RikoScreen = RikoScreen.WELCOME,
    val assistantState: RikoAssistantState = RikoAssistantState.IDLE,
    val floatingBallEnabled: Boolean = true,
    val floatingBallExpanded: Boolean = false,
    val audioAmplitude: Float = 0.68f,
    val messages: List<RikoMessage> = defaultMessages()
) {
    companion object {
        fun defaultMessages(): List<RikoMessage> = listOf(
            RikoMessage(
                id = 1L,
                isFromRiko = true,
                text = "Hello! I'm Riko AI. Tap my holographic orb or the floating assistant ball anytime to talk.",
                timestampLabel = "Just now"
            )
        )
    }
}

class RikoViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(RikoUiState())
    val uiState: StateFlow<RikoUiState> = _uiState.asStateFlow()

    private var flowJob: Job? = null
    private var nextMessageId = 2L

    fun navigateToDashboard() {
        _uiState.update { it.copy(currentScreen = RikoScreen.DASHBOARD) }
    }

    fun navigateToWelcome() {
        _uiState.update { it.copy(currentScreen = RikoScreen.WELCOME) }
    }

    fun setAssistantState(newState: RikoAssistantState) {
        flowJob?.cancel()
        _uiState.update {
            it.copy(
                assistantState = newState,
                audioAmplitude = when (newState) {
                    RikoAssistantState.IDLE -> 0.35f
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

    fun onOrbTapped(onSpeakReply: ((String) -> Unit)? = null) {
        val current = _uiState.value.assistantState
        when (current) {
            RikoAssistantState.IDLE -> runVoiceInteractionCycle(
                prompt = "Hey Riko, give me a quick status briefing.",
                onSpeakReply = onSpeakReply
            )
            RikoAssistantState.LISTENING -> setAssistantState(RikoAssistantState.THINKING)
            RikoAssistantState.THINKING -> setAssistantState(RikoAssistantState.SPEAKING)
            RikoAssistantState.SPEAKING -> setAssistantState(RikoAssistantState.IDLE)
        }
    }

    fun submitPrompt(prompt: String, onSpeakReply: ((String) -> Unit)? = null) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        runVoiceInteractionCycle(prompt = trimmed, onSpeakReply = onSpeakReply)
    }

    fun runVoiceInteractionCycle(
        prompt: String,
        onSpeakReply: ((String) -> Unit)? = null
    ) {
        flowJob?.cancel()
        flowJob = viewModelScope.launch {
            // 1. Listening animation around riko_logo.jpg
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.LISTENING,
                    audioAmplitude = 0.85f
                )
            }
            delay(1500L)

            val userMsg = RikoMessage(
                id = nextMessageId++,
                isFromRiko = false,
                text = prompt,
                timestampLabel = "Now"
            )

            // 2. Thinking animation around riko_logo.jpg
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.THINKING,
                    audioAmplitude = 0.65f,
                    messages = it.messages + userMsg
                )
            }
            delay(1600L)

            val replyText = buildRikoReply(prompt)
            val rikoMsg = RikoMessage(
                id = nextMessageId++,
                isFromRiko = true,
                text = replyText,
                timestampLabel = "Now"
            )

            // 3. Speaking animation around riko_logo.jpg
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.SPEAKING,
                    audioAmplitude = 0.92f,
                    messages = it.messages + rikoMsg
                )
            }
            onSpeakReply?.invoke(replyText)
            delay(2800L)

            // Return smoothly to Ready aura
            _uiState.update {
                it.copy(
                    assistantState = RikoAssistantState.IDLE,
                    audioAmplitude = 0.40f
                )
            }
        }
    }

    private fun buildRikoReply(prompt: String): String {
        val lower = prompt.lowercase()
        return when {
            "day" in lower || "brief" in lower || "status" in lower ->
                "All systems nominal. You have 3 priority tasks lined up, clean focus blocks ahead, and floating assistant standby active."
            "focus" in lower ->
                "Focus mode engaged. Notifications are silenced while the Riko floating orb stays docked for instant voice assistance."
            "reply" in lower || "draft" in lower ->
                "Draft ready: \"Thanks for the update — I've reviewed the milestones and everything is good to ship.\""
            else ->
                "I've processed \"$prompt\". Tap the Riko orb anytime if you'd like to follow up by voice."
        }
    }
}
