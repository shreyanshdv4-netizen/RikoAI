package com.riko.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import com.riko.ai.network.RikoKeyStore
import com.riko.ai.overlay.FloatingAssistantService
import com.riko.ai.service.RikoAssistantCoordinator
import com.riko.ai.ui.components.FloatingAssistantBallOverlay
import com.riko.ai.ui.components.WakePopBottomBall
import com.riko.ai.ui.screens.DashboardScreen
import com.riko.ai.ui.screens.WelcomeScreen
import com.riko.ai.ui.theme.RikoAITheme
import com.riko.ai.viewmodel.RikoScreen

class MainActivity : ComponentActivity() {

    private var startListeningAfterPermission = false

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

        RikoAssistantCoordinator.setMicPermissionGranted(micGranted)

        if (micGranted) {
            if (RikoAssistantCoordinator.uiState.value.backgroundServiceEnabled) {
                RikoAssistantCoordinator.startBackgroundServiceSafely(this)
            }
            if (startListeningAfterPermission) {
                startListeningAfterPermission = false
                RikoAssistantCoordinator.startInteractiveVoiceTurn(fromWakeWord = false)
            }
        } else {
            startListeningAfterPermission = false
            Toast.makeText(
                this,
                "Grant Microphone permission so Riko AI can talk & listen hands-free.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        RikoAssistantCoordinator.initialize(this)
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMic) {
            requestRuntimePermissions()
        } else if (RikoAssistantCoordinator.uiState.value.backgroundServiceEnabled) {
            RikoAssistantCoordinator.startBackgroundServiceSafely(this)
        }

        handleIncomingVoiceTrigger(intent)

        setContent {
            RikoAITheme {
                val uiState by RikoAssistantCoordinator.uiState.collectAsState()
                // Observe voiceAmplitude without `by` so reading ampState.value ONLY happens inside Canvas DrawScope!
                val ampState = RikoAssistantCoordinator.voiceAmplitude.collectAsState()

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
                                onSelectPreviewState = RikoAssistantCoordinator::setAssistantStateManual,
                                onContinueToDashboard = {
                                    RikoAssistantCoordinator.navigateToDashboard()
                                    if (!RikoAssistantCoordinator.uiState.value.micPermissionGranted) {
                                        requestRuntimePermissions()
                                    }
                                }
                            )

                            RikoScreen.DASHBOARD -> DashboardScreen(
                                uiState = uiState,
                                amplitudeProvider = { ampState.value },
                                maskedApiKeyLabel = maskedKey,
                                hasCustomKeyOverride = hasOverride,
                                onSaveCustomApiKey = { newKey ->
                                    RikoKeyStore.setOverrideApiKey(this@MainActivity, newKey)
                                    keyRefreshTick++
                                },
                                onOpenApiKeyDialog = RikoAssistantCoordinator::setShowApiKeyDialog,
                                onResetConversation = RikoAssistantCoordinator::resetConversationHistory,
                                onSelectState = RikoAssistantCoordinator::setAssistantStateManual,
                                onOrbTapped = ::handleOrbOrMicAction,
                                onSendPrompt = { typed ->
                                    RikoAssistantCoordinator.processFinalizedUserCommand(
                                        rawPrompt = typed,
                                        viaWakeWord = false
                                    )
                                },
                                onToggleConversationMode = { enabled ->
                                    if (enabled && !uiState.micPermissionGranted) {
                                        startListeningAfterPermission = true
                                        requestRuntimePermissions()
                                    }
                                    RikoAssistantCoordinator.setConversationModeEnabled(enabled)
                                },
                                onStartOrStopConversation = {
                                    if (uiState.conversationActive) {
                                        RikoAssistantCoordinator.dismissWakePopBall()
                                    } else {
                                        RikoAssistantCoordinator.setConversationModeEnabled(true)
                                        if (uiState.micPermissionGranted) {
                                            RikoAssistantCoordinator.startInteractiveVoiceTurn(
                                                fromWakeWord = false
                                            )
                                        } else {
                                            startListeningAfterPermission = true
                                            requestRuntimePermissions()
                                        }
                                    }
                                },
                                onToggleBackgroundService = { enabled ->
                                    if (enabled && !uiState.micPermissionGranted) {
                                        requestRuntimePermissions()
                                    }
                                    RikoAssistantCoordinator.setBackgroundControlEnabled(
                                        this@MainActivity,
                                        enabled
                                    )
                                },
                                onToggleWakeWord = { enabled ->
                                    if (enabled && !uiState.micPermissionGranted) {
                                        requestRuntimePermissions()
                                    }
                                    RikoAssistantCoordinator.setWakeWordEnabled(enabled)
                                },
                                onTestWakeWordPopUp = ::triggerWakePopAction,
                                onRequestMicPermission = ::requestRuntimePermissions,
                                onToggleFloatingBall = RikoAssistantCoordinator::toggleFloatingBall,
                                onLaunchSystemOverlay = ::launchOrRequestSystemOverlay,
                                onOpenWelcome = RikoAssistantCoordinator::navigateToWelcome
                            )
                        }
                    }

                    if (uiState.floatingBallEnabled &&
                        !uiState.wakePopBallVisible &&
                        uiState.currentScreen == RikoScreen.DASHBOARD
                    ) {
                        FloatingAssistantBallOverlay(
                            state = uiState.assistantState,
                            expanded = uiState.floatingBallExpanded,
                            onToggleExpanded = RikoAssistantCoordinator::setFloatingBallExpanded,
                            onSelectState = RikoAssistantCoordinator::setAssistantStateManual,
                            onQuickVoiceTrigger = ::handleOrbOrMicAction
                        )
                    }

                    WakePopBottomBall(
                        visible = uiState.wakePopBallVisible,
                        state = uiState.assistantState,
                        conversationActive = uiState.conversationActive,
                        amplitudeProvider = { ampState.value },
                        liveCaption = uiState.wakeBallCaption,
                        onOrbTap = ::handleOrbOrMicAction,
                        onDismiss = RikoAssistantCoordinator::dismissWakePopBall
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
            RikoAssistantCoordinator.navigateToDashboard()
            triggerWakePopAction()
        }
    }

    private fun triggerWakePopAction() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            RikoAssistantCoordinator.startInteractiveVoiceTurn(fromWakeWord = true)
        } else {
            RikoAssistantCoordinator.onWakeWordDetected()
            startListeningAfterPermission = true
            requestRuntimePermissions()
        }
    }

    private fun handleOrbOrMicAction() {
        val handled = RikoAssistantCoordinator.handleOrbOrMicTap()
        if (!handled) {
            startListeningAfterPermission = true
            requestRuntimePermissions()
        }
    }

    private fun requestRuntimePermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionsLauncher.launch(perms.toTypedArray())
    }

    private fun launchOrRequestSystemOverlay() {
        if (Settings.canDrawOverlays(this)) {
            val serviceIntent = Intent(this, FloatingAssistantService::class.java).apply {
                putExtra(
                    FloatingAssistantService.EXTRA_ASSISTANT_STATE,
                    RikoAssistantCoordinator.uiState.value.assistantState.name
                )
                putExtra(FloatingAssistantService.EXTRA_POP_BOTTOM_CENTER, true)
            }
            startService(serviceIntent)
            Toast.makeText(
                this,
                "Riko AI Bottom-Center Overlay active across apps!",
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
                "Allow 'Display over other apps' so Riko Ball pops up over YouTube & Home screen",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onResume() {
        super.onResume()
        RikoAssistantCoordinator.onActivityResumed(this)
    }

    override fun onPause() {
        RikoAssistantCoordinator.onActivityPaused()
        super.onPause()
    }

    companion object {
        const val EXTRA_TRIGGER_VOICE_ON_OPEN = "extra_trigger_voice_on_open"
    }
}
