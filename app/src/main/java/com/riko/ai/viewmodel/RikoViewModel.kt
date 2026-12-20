package com.riko.ai.viewmodel

import androidx.lifecycle.ViewModel
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.model.RikoMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RikoScreen {
    WELCOME,
    DASHBOARD
}

data class RikoUiState(
    val currentScreen: RikoScreen = RikoScreen.WELCOME,
    val assistantState: RikoAssistantState = RikoAssistantState.IDLE,
    val conversationModeEnabled: Boolean = true,
    val conversationActive: Boolean = false,
    val backgroundServiceEnabled: Boolean = true,
    val floatingBallEnabled: Boolean = false,
    val floatingBallExpanded: Boolean = false,
    val wakeWordEnabled: Boolean = true,
    val micPermissionGranted: Boolean = false,
    val wakePopBallVisible: Boolean = false,
    val livePartialTranscript: String = "",
    val wakeBallCaption: String = "Say “Riko” anytime…",
    val showApiKeyDialog: Boolean = false,
    val messages: List<RikoMessage> = defaultMessages()
) {
    companion object {
        fun defaultMessages(): List<RikoMessage> = listOf(
            RikoMessage(
                id = 1L,
                isFromRiko = true,
                text = "Hi! Conversation Mode & Background Control are ready. Tap my orb once to talk back-and-forth without clicking the mic again, or say “Riko open YouTube”, “Riko install Telegram”, or “Riko search what is a star” anytime!",
                timestampLabel = "Ready"
            )
        )
    }
}

/**
 * Lightweight ViewModel retained for unit tests and screen state helpers;
 * live runtime state is coordinated globally via [com.riko.ai.service.RikoAssistantCoordinator].
 */
class RikoViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(RikoUiState())
    val uiState: StateFlow<RikoUiState> = _uiState.asStateFlow()

    fun onWakeWordDetected() {
        _uiState.update {
            it.copy(
                wakePopBallVisible = true,
                conversationActive = it.conversationModeEnabled,
                assistantState = RikoAssistantState.LISTENING,
                wakeBallCaption = "I'm listening — go ahead…"
            )
        }
    }
}
