package com.riko.ai.model

/**
 * Represents the active operational state of Riko AI across the Dashboard,
 * Welcome preview, and Floating Assistant Ball.
 */
enum class RikoAssistantState(
    val label: String,
    val subtitle: String
) {
    IDLE(
        label = "Ready",
        subtitle = "Tap the Riko orb or ask anything"
    ),
    LISTENING(
        label = "Listening…",
        subtitle = "Capturing your voice in real time"
    ),
    THINKING(
        label = "Thinking…",
        subtitle = "Synthesizing context with Riko neural core"
    ),
    SPEAKING(
        label = "Speaking…",
        subtitle = "Streaming Riko AI voice response"
    )
}

data class RikoMessage(
    val id: Long,
    val isFromRiko: Boolean,
    val text: String,
    val timestampLabel: String
)
