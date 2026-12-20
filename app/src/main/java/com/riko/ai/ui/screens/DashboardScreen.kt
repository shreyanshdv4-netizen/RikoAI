package com.riko.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riko.ai.R
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.model.RikoMessage
import com.riko.ai.ui.components.OFFICIAL_RIKO_LOGO_RES
import com.riko.ai.ui.components.RikoAnimatedOrb
import com.riko.ai.ui.theme.RikoCardBorder
import com.riko.ai.ui.theme.RikoCardGlass
import com.riko.ai.ui.theme.RikoCyan
import com.riko.ai.ui.theme.RikoDeepSpace
import com.riko.ai.ui.theme.RikoMagenta
import com.riko.ai.ui.theme.RikoObsidian
import com.riko.ai.ui.theme.RikoTextPrimary
import com.riko.ai.ui.theme.RikoTextSecondary
import com.riko.ai.ui.theme.RikoViolet
import com.riko.ai.viewmodel.RikoUiState

private val QUICK_CONTROL_COMMANDS = listOf(
    "Open YouTube",
    "Install Telegram",
    "Search what is a star",
    "Search lo-fi music on YouTube",
    "Open Wi-Fi settings",
    "Tell me a fun fact like a human friend"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    uiState: RikoUiState,
    amplitudeProvider: () -> Float,
    maskedApiKeyLabel: String,
    hasCustomKeyOverride: Boolean,
    onSaveCustomApiKey: (String) -> Unit,
    onOpenApiKeyDialog: (Boolean) -> Unit,
    onResetConversation: () -> Unit,
    onSelectState: (RikoAssistantState) -> Unit,
    onOrbTapped: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onToggleConversationMode: (Boolean) -> Unit,
    onStartOrStopConversation: () -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onTestWakeWordPopUp: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onToggleFloatingBall: (Boolean) -> Unit,
    onLaunchSystemOverlay: () -> Unit,
    onOpenWelcome: () -> Unit
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            val lastIdx = listState.layoutInfo.totalItemsCount - 1
            if (lastIdx >= 0) {
                runCatching { listState.animateScrollToItem(lastIdx) }
            }
        }
    }

    if (uiState.showApiKeyDialog) {
        ApiKeySettingsDialog(
            maskedKey = maskedApiKeyLabel,
            hasCustomOverride = hasCustomKeyOverride,
            onSave = { newKey ->
                onSaveCustomApiKey(newKey)
                onOpenApiKeyDialog(false)
            },
            onResetToBundled = {
                onSaveCustomApiKey("")
                onOpenApiKeyDialog(false)
            },
            onDismiss = { onOpenApiKeyDialog(false) }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(RikoObsidian, RikoDeepSpace, RikoObsidian)
                )
            )
    ) {
        // Dashboard Top Header
        Surface(
            color = RikoCardGlass.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, RikoCardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = OFFICIAL_RIKO_LOGO_RES),
                    contentDescription = stringResource(id = R.string.riko_logo_content_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Riko AI Assistant",
                        color = RikoTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    val subStatus = buildString {
                        append(uiState.assistantState.label)
                        if (uiState.conversationActive) append(" • Hands-Free Talk")
                        else if (uiState.backgroundServiceEnabled && uiState.micPermissionGranted) {
                            append(" • Background ON")
                        }
                    }
                    Text(
                        text = subStatus,
                        color = if (uiState.conversationActive) RikoMagenta else RikoCyan,
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = { onOpenApiKeyDialog(true) }) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = "Gemini API Key Settings",
                        tint = RikoCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onResetConversation) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "New Chat",
                        tint = RikoTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                TextButton(onClick = onOpenWelcome) {
                    Text(
                        text = "Intro",
                        color = RikoTextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Central Riko AI Stage
            item(key = "hero_orb_stage") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = RikoCardGlass.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, RikoCardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        RikoAnimatedOrb(
                            state = uiState.assistantState,
                            orbSize = 124.dp,
                            amplitudeProvider = amplitudeProvider,
                            onClick = onOrbTapped
                        )

                        Text(
                            text = if (uiState.conversationActive &&
                                uiState.assistantState == RikoAssistantState.LISTENING
                            ) {
                                "Listening (Waits until you finish)…"
                            } else {
                                uiState.assistantState.label
                            },
                            color = RikoTextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (uiState.livePartialTranscript.isNotBlank()) {
                                "“${uiState.livePartialTranscript}”"
                            } else if (uiState.conversationActive) {
                                "Hands-Free Conversation Mode active — no need to tap mic again"
                            } else {
                                uiState.assistantState.subtitle
                            },
                            color = if (uiState.livePartialTranscript.isNotBlank()) {
                                RikoCyan
                            } else {
                                RikoTextSecondary
                            },
                            fontStyle = if (uiState.livePartialTranscript.isNotBlank()) {
                                FontStyle.Italic
                            } else {
                                FontStyle.Normal
                            },
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Start / Stop Hands-Free Human Conversation button
                        Button(
                            onClick = onStartOrStopConversation,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.conversationActive) {
                                    RikoMagenta
                                } else {
                                    RikoCyan
                                },
                                contentColor = RikoObsidian
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (uiState.conversationActive) {
                                    Icons.Default.Stop
                                } else {
                                    Icons.Default.Forum
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.conversationActive) {
                                    "Stop Hands-Free Conversation"
                                } else {
                                    "Start Hands-Free Conversation Mode"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(
                                8.dp,
                                Alignment.CenterHorizontally
                            ),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RikoAssistantState.entries.forEach { mode ->
                                val selected = uiState.assistantState == mode
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectState(mode) },
                                    label = {
                                        Text(
                                            text = mode.name.lowercase()
                                                .replaceFirstChar { it.uppercase() },
                                            fontSize = 12.sp
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = RikoCyan.copy(alpha = 0.22f),
                                        selectedLabelColor = RikoCyan,
                                        containerColor = RikoDeepSpace,
                                        labelColor = RikoTextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = RikoCardBorder,
                                        selectedBorderColor = RikoCyan
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Card 1: Repetitive Listening Conversation Mode
            item(key = "conversation_mode_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = RikoCardGlass.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, RikoMagenta.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Forum,
                            contentDescription = null,
                            tint = RikoMagenta,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Conversation Mode (Auto Re-Listen)",
                                color = RikoTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Waits until you finish your question, answers like a human, and automatically listens again without tapping mic.",
                                color = RikoTextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = uiState.conversationModeEnabled,
                            onCheckedChange = onToggleConversationMode,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = RikoObsidian,
                                checkedTrackColor = RikoMagenta
                            )
                        )
                    }
                }
            }

            // Card 2: Background Phone Control & "Riko" Wake-Word System
            item(key = "background_control_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = RikoCardGlass.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, RikoCyan.copy(alpha = 0.48f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                tint = RikoCyan,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Background Phone Control System",
                                    color = RikoTextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Works in background: say “Riko open YouTube”, “Riko install…”, or “Riko search what is a star”",
                                    color = RikoTextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                            Switch(
                                checked = uiState.backgroundServiceEnabled,
                                onCheckedChange = onToggleBackgroundService,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = RikoObsidian,
                                    checkedTrackColor = RikoCyan
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = RikoViolet,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "“Riko” Wake-Word Bottom-Center Ball",
                                    color = RikoTextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "Pops Riko ball at bottom-center whenever you say “Riko”",
                                    color = RikoTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = uiState.wakeWordEnabled,
                                onCheckedChange = onToggleWakeWord,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = RikoObsidian,
                                    checkedTrackColor = RikoViolet
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!uiState.micPermissionGranted) {
                                Button(
                                    onClick = onRequestMicPermission,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RikoCyan,
                                        contentColor = RikoObsidian
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Enable Mic",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = onTestWakeWordPopUp,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RikoCyan.copy(alpha = 0.65f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Pop Bottom-Center",
                                    color = RikoCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            OutlinedButton(
                                onClick = onLaunchSystemOverlay,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RikoViolet.copy(alpha = 0.65f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    tint = RikoViolet,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Overlay",
                                    color = RikoTextPrimary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // Optional In-App Edge Floating Ball Toggle
            item(key = "floating_ball_toggle_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = RikoCardGlass.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, RikoCardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = OFFICIAL_RIKO_LOGO_RES),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "In-App Draggable Side Orb",
                                color = RikoTextPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Keep an extra draggable Riko ball inside the dashboard",
                                color = RikoTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = uiState.floatingBallEnabled,
                            onCheckedChange = onToggleFloatingBall,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = RikoObsidian,
                                checkedTrackColor = RikoCyan
                            )
                        )
                    }
                }
            }

            // Quick Phone Control & Question Chips
            item(key = "quick_command_chips") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_CONTROL_COMMANDS.forEach { cmd ->
                        AssistChip(
                            onClick = { onSendPrompt(cmd) },
                            label = {
                                Text(
                                    text = cmd,
                                    color = RikoTextPrimary,
                                    fontSize = 12.sp
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = RikoCardGlass
                            ),
                            border = BorderStroke(1.dp, RikoCardBorder)
                        )
                    }
                }
            }

            // Conversation Feed
            items(uiState.messages, key = { it.id }) { msg ->
                MessageBubble(message = msg)
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(if (uiState.wakePopBallVisible) 185.dp else 20.dp))
            }
        }

        // Bottom Voice & Text Composer
        Surface(
            color = RikoCardGlass,
            border = BorderStroke(1.dp, RikoCardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOrbTapped) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Speak to Riko",
                        tint = if (uiState.assistantState == RikoAssistantState.LISTENING) {
                            RikoMagenta
                        } else {
                            RikoCyan
                        }
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = "Try “open YouTube” or ask anything…",
                            color = RikoTextSecondary,
                            fontSize = 14.sp
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RikoCyan,
                        unfocusedBorderColor = RikoCardBorder,
                        focusedTextColor = RikoTextPrimary,
                        unfocusedTextColor = RikoTextPrimary,
                        cursorColor = RikoCyan
                    ),
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSendPrompt(inputText)
                            inputText = ""
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = RikoCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun ApiKeySettingsDialog(
    maskedKey: String,
    hasCustomOverride: Boolean,
    onSave: (String) -> Unit,
    onResetToBundled: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftKey by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RikoCardGlass,
        titleContentColor = RikoTextPrimary,
        textContentColor = RikoTextSecondary,
        title = {
            Text(
                text = "Riko AI — Gemini API Key",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column {
                Text(
                    text = "Active Key: $maskedKey" +
                        if (hasCustomOverride) " (Custom)" else " (Pre-loaded)",
                    color = RikoCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Your Riko AI APK comes pre-configured with your Gemini key. You can optionally paste a new AQ. or AIza key below anytime:",
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = draftKey,
                    onValueChange = { draftKey = it },
                    placeholder = {
                        Text("Paste new API key…", fontSize = 13.sp, color = RikoTextSecondary)
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RikoCyan,
                        unfocusedBorderColor = RikoCardBorder,
                        focusedTextColor = RikoTextPrimary,
                        unfocusedTextColor = RikoTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (draftKey.isNotBlank()) onSave(draftKey) else onDismiss()
                }
            ) {
                Text("Save", color = RikoCyan, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                if (hasCustomOverride) {
                    TextButton(onClick = onResetToBundled) {
                        Text("Use Bundled", color = RikoMagenta)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = RikoTextSecondary)
                }
            }
        }
    )
}

@Composable
private fun MessageBubble(message: RikoMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isFromRiko) Arrangement.Start else Arrangement.End,
        verticalAlignment = Alignment.Top
    ) {
        if (message.isFromRiko) {
            Image(
                painter = painterResource(id = OFFICIAL_RIKO_LOGO_RES),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
            )
            Spacer(modifier = Modifier.width(10.dp))
        }

        Surface(
            color = if (message.isFromRiko) RikoCardGlass else RikoViolet.copy(alpha = 0.28f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (message.isFromRiko) RikoCardBorder else RikoViolet.copy(alpha = 0.6f)
            ),
            modifier = Modifier.fillMaxWidth(0.84f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = message.text,
                    color = RikoTextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message.timestampLabel,
                    color = RikoTextSecondary,
                    fontSize = 10.sp
                )
            }
        }
    }
}
