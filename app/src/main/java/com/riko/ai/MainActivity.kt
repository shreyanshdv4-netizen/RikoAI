package com.riko.ai

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.riko.ai.overlay.FloatingAssistantService
import com.riko.ai.ui.components.FloatingAssistantBallOverlay
import com.riko.ai.ui.screens.DashboardScreen
import com.riko.ai.ui.screens.WelcomeScreen
import com.riko.ai.ui.theme.RikoAITheme
import com.riko.ai.viewmodel.RikoScreen
import com.riko.ai.viewmodel.RikoViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: RikoViewModel by viewModels()
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech?.language = Locale.US
                ttsReady = true
            }
        }

        setContent {
            RikoAITheme {
                val uiState by viewModel.uiState.collectAsState()

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                ) {
                    Crossfade(
                        targetState = uiState.currentScreen,
                        label = "riko_screen_transition"
                    ) { screen ->
                        when (screen) {
                            RikoScreen.WELCOME -> WelcomeScreen(
                                assistantState = uiState.assistantState,
                                onSelectPreviewState = viewModel::setAssistantState,
                                onContinueToDashboard = viewModel::navigateToDashboard
                            )

                            RikoScreen.DASHBOARD -> DashboardScreen(
                                uiState = uiState,
                                onSelectState = viewModel::setAssistantState,
                                onOrbTapped = {
                                    viewModel.onOrbTapped(onSpeakReply = ::speakTextIfReady)
                                },
                                onSendPrompt = { prompt ->
                                    viewModel.submitPrompt(
                                        prompt = prompt,
                                        onSpeakReply = ::speakTextIfReady
                                    )
                                },
                                onToggleFloatingBall = viewModel::toggleFloatingBall,
                                onLaunchSystemOverlay = ::launchOrRequestSystemOverlay,
                                onOpenWelcome = viewModel::navigateToWelcome
                            )
                        }
                    }

                    // Always-available draggable Floating Assistant Ball using riko_logo.jpg
                    if (uiState.floatingBallEnabled && uiState.currentScreen == RikoScreen.DASHBOARD) {
                        FloatingAssistantBallOverlay(
                            state = uiState.assistantState,
                            expanded = uiState.floatingBallExpanded,
                            onToggleExpanded = viewModel::setFloatingBallExpanded,
                            onSelectState = viewModel::setAssistantState,
                            onQuickVoiceTrigger = {
                                viewModel.onOrbTapped(onSpeakReply = ::speakTextIfReady)
                            }
                        )
                    }
                }
            }
        }
    }

    private fun speakTextIfReady(text: String) {
        if (ttsReady) {
            textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "riko_utterance")
        }
    }

    private fun launchOrRequestSystemOverlay() {
        if (Settings.canDrawOverlays(this)) {
            val serviceIntent = Intent(this, FloatingAssistantService::class.java).apply {
                putExtra(
                    FloatingAssistantService.EXTRA_ASSISTANT_STATE,
                    viewModel.uiState.value.assistantState.name
                )
            }
            startService(serviceIntent)
            Toast.makeText(
                this,
                "Riko AI Floating Orb pinned over apps",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            val permissionIntent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(permissionIntent)
            Toast.makeText(
                this,
                "Grant overlay permission to pin Riko Orb across apps",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onDestroy() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        super.onDestroy()
    }
}
