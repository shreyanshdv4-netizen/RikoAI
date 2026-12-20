package com.riko.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.network.RikoKeyStore
import com.riko.ai.overlay.FloatingAssistantService
import com.riko.ai.ui.components.FloatingAssistantBallOverlay
import com.riko.ai.ui.components.WakePopBottomBall
import com.riko.ai.ui.screens.DashboardScreen
import com.riko.ai.ui.screens.WelcomeScreen
import com.riko.ai.ui.theme.RikoAITheme
import com.riko.ai.viewmodel.RikoScreen
import com.riko.ai.viewmodel.RikoViewModel
import com.riko.ai.voice.RikoVoiceEngine

class MainActivity : ComponentActivity() {

    private val viewModel: RikoViewModel by viewModels()
    private var voiceEngine: RikoVoiceEngine? = null
    private var startListeningAfterPermission = false

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.setMicPermissionGranted(isGranted)
        if (isGranted) {
            if (startListeningAfterPermission) {
                startListeningAfterPermission = false
                voiceEngine?.startActiveVoiceCapture(fromWakeWord = false)
            } else {
                voiceEngine?.setWakeWordStandbyEnabled(viewModel.uiState.value.wakeWordEnabled)
            }
        } else {
            startListeningAfterPermission = false
            Toast.makeText(
                this,
                "Grant microphone permission to talk to Riko AI and use the \"Riko\" wake word.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialMicGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setMicPermissionGranted(initialMicGranted)

        voiceEngine = RikoVoiceEngine(
            context = this,
            onWakeWordTriggered = {
                viewModel.onWakeWordDetected()
                syncSystemOverlayIfPermitted(
                    state = RikoAssistantState.LISTENING,
                    popBottomCenter = true
                )
            },
            onActiveListeningChanged = { active ->
                viewModel.onActiveVoiceListeningChanged(active)
                syncSystemOverlayIfPermitted(
                    state = if (active) RikoAssistantState.LISTENING else RikoAssistantState.IDLE,
                    popBottomCenter = false
                )
            },
            onPartialTranscript = viewModel::onLivePartialTranscript,
            onAmplitudeChanged = viewModel::onVoiceAmplitude,
            onCommandFinalized = { spokenCommand, viaWakeWord ->
                submitQueryToGemini(prompt = spokenCommand, viaWakeWord = viaWakeWord)
            },
            onSpeakingChanged = { speaking ->
                viewModel.onTtsSpeakingStateChanged(speaking)
                syncSystemOverlayIfPermitted(
                    state = if (speaking) RikoAssistantState.SPEAKING else RikoAssistantState.IDLE,
                    popBottomCenter = false
                )
            },
            onVoiceError = { message ->
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        )

        if (!initialMicGranted) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            voiceEngine?.setWakeWordStandbyEnabled(true)
        }

        handleIncomingVoiceTrigger(intent)

        setContent {
            RikoAITheme {
                val uiState by viewModel.uiState.collectAsState()
                var keyRefreshTick by remember { mutableIntStateOf(0) }
                val activeKey = remember(keyRefreshTick) {
                    RikoKeyStore.getActiveApiKey(this@MainActivity)
                }
                val maskedKey = remember(activeKey) {
                    RikoKeyStore.maskedPreview(activeKey)
                }
                val hasOverride = remember(keyRefreshTick) {
                    RikoKeyStore.hasCustomOverride(this@MainActivity)
                }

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
                                onSelectPreviewState = viewModel::setAssistantStateManual,
                                onContinueToDashboard = {
                                    viewModel.navigateToDashboard()
                                    if (!viewModel.uiState.value.micPermissionGranted) {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            )

                            RikoScreen.DASHBOARD -> DashboardScreen(
                                uiState = uiState,
                                maskedApiKeyLabel = maskedKey,
                                hasCustomKeyOverride = hasOverride,
                                onSaveCustomApiKey = { newKey ->
                                    RikoKeyStore.setOverrideApiKey(this@MainActivity, newKey)
                                    keyRefreshTick++
                                },
                                onOpenApiKeyDialog = viewModel::setShowApiKeyDialog,
                                onResetConversation = {
                                    voiceEngine?.stopSpeaking()
                                    viewModel.resetConversationHistory()
                                },
                                onSelectState = viewModel::setAssistantStateManual,
                                onOrbTapped = ::handleInteractiveOrbTap,
                                onSendPrompt = { typedPrompt ->
                                    submitQueryToGemini(prompt = typedPrompt, viaWakeWord = false)
                                },
                                onToggleWakeWord = { enabled ->
                                    viewModel.setWakeWordEnabled(enabled)
                                    if (enabled && !uiState.micPermissionGranted) {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        voiceEngine?.setWakeWordStandbyEnabled(enabled)
                                    }
                                },
                                onTestWakeWordPopUp = ::triggerWakeWordBottomCenterPop,
                                onRequestMicPermission = {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                onToggleFloatingBall = viewModel::toggleFloatingBall,
                                onLaunchSystemOverlay = ::launchOrRequestSystemOverlay,
                                onOpenWelcome = viewModel::navigateToWelcome
                            )
                        }
                    }

                    // Edge-docked draggable Floating Assistant Ball (hides cleanly when bottom-center wake ball pops up)
                    if (uiState.floatingBallEnabled &&
                        !uiState.wakePopBallVisible &&
                        uiState.currentScreen == RikoScreen.DASHBOARD
                    ) {
                        FloatingAssistantBallOverlay(
                            state = uiState.assistantState,
                            expanded = uiState.floatingBallExpanded,
                            onToggleExpanded = viewModel::setFloatingBallExpanded,
                            onSelectState = viewModel::setAssistantStateManual,
                            onQuickVoiceTrigger = ::handleInteractiveOrbTap
                        )
                    }

                    // Bottom-Center Pop-Up Riko Assistant Ball triggered whenever you say "Riko"!
                    WakePopBottomBall(
                        visible = uiState.wakePopBallVisible,
                        state = uiState.assistantState,
                        amplitude = uiState.audioAmplitude,
                        liveCaption = uiState.wakeBallCaption,
                        onOrbTap = ::handleInteractiveOrbTap,
                        onDismiss = {
                            voiceEngine?.stopSpeaking()
                            voiceEngine?.stopActiveListeningAndResumeStandby()
                            viewModel.dismissWakePopBall()
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingVoiceTrigger(intent)
    }

    private fun handleIncomingVoiceTrigger(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_TRIGGER_VOICE_ON_OPEN, false) == true) {
            viewModel.navigateToDashboard()
            triggerWakeWordBottomCenterPop()
        }
    }

    private fun triggerWakeWordBottomCenterPop() {
        viewModel.onWakeWordDetected()
        syncSystemOverlayIfPermitted(
            state = RikoAssistantState.LISTENING,
            popBottomCenter = true
        )
        if (voiceEngine?.hasMicPermission() == true) {
            voiceEngine?.startActiveVoiceCapture(fromWakeWord = true)
        } else {
            startListeningAfterPermission = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun handleInteractiveOrbTap() {
        when (viewModel.uiState.value.assistantState) {
            RikoAssistantState.SPEAKING -> {
                voiceEngine?.stopSpeaking()
                startVoiceOrRequestMic()
            }
            RikoAssistantState.LISTENING -> {
                voiceEngine?.stopActiveListeningAndResumeStandby()
            }
            else -> {
                startVoiceOrRequestMic()
            }
        }
    }

    private fun startVoiceOrRequestMic() {
        if (voiceEngine?.hasMicPermission() == true) {
            voiceEngine?.startActiveVoiceCapture(fromWakeWord = false)
        } else {
            startListeningAfterPermission = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun submitQueryToGemini(prompt: String, viaWakeWord: Boolean) {
        val apiKey = RikoKeyStore.getActiveApiKey(this)
        viewModel.submitUserPrompt(
            prompt = prompt,
            apiKey = apiKey,
            viaWakeWord = viaWakeWord,
            onThinkingChanged = { thinking ->
                voiceEngine?.setThinkingState(thinking)
                if (thinking) {
                    syncSystemOverlayIfPermitted(
                        state = RikoAssistantState.THINKING,
                        popBottomCenter = false
                    )
                }
            },
            onSpeakReply = { replyText ->
                voiceEngine?.speakReply(replyText) ?: false
            }
        )
    }

    private fun syncSystemOverlayIfPermitted(
        state: RikoAssistantState,
        popBottomCenter: Boolean
    ) {
        if (Settings.canDrawOverlays(this) && popBottomCenter) {
            val serviceIntent = Intent(this, FloatingAssistantService::class.java).apply {
                putExtra(FloatingAssistantService.EXTRA_ASSISTANT_STATE, state.name)
                putExtra(FloatingAssistantService.EXTRA_POP_BOTTOM_CENTER, true)
            }
            runCatching { startService(serviceIntent) }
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

    override fun onResume() {
        super.onResume()
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setMicPermissionGranted(granted)
        voiceEngine?.onAppResumed()
    }

    override fun onPause() {
        voiceEngine?.onAppPaused()
        super.onPause()
    }

    override fun onDestroy() {
        voiceEngine?.destroy()
        voiceEngine = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TRIGGER_VOICE_ON_OPEN = "extra_trigger_voice_on_open"
    }
}
