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
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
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

private val QUICK_PROMPTS = listOf(
    "Who are you and what can you help me with?",
    "Give me 3 quick productivity tips for today",
    "Explain black holes in 2 simple sentences",
    "Tell me a short clever joke"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    uiState: RikoUiState,
    maskedApiKeyLabel: String,
    hasCustomKeyOverride: Boolean,
    onSaveCustomApiKey: (String) -> Unit,
    onOpenApiKeyDialog: (Boolean) -> Unit,
    onResetConversation: () -> Unit,
    onSelectState: (RikoAssistantState) -> Unit,
    onOrbTapped: () -> Unit,
    onSendPrompt: (String) -> Unit,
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
        // Dashboard Top Header with official Riko AI logo + API key & reset controls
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
                        text = "Riko AI Live Assistant",
                        color = RikoTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = if (uiState.wakeWordEnabled && uiState.micPermissionGranted) {
                            "${uiState.assistantState.label} • Wake word \"Riko\" ON"
                        } else {
                            uiState.assistantState.label
                        },
                        color = RikoCyan,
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
            // Central Riko AI Live Voice Stage (Listening, Thinking, Speaking around riko_logo.jpg)
            item {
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
                            orbSize = 128.dp,
                            amplitude = uiState.audioAmplitude,
                            onClick = onOrbTapped
                        )

                        Text(
                            text = uiState.assistantState.label,
                            color = RikoTextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (uiState.livePartialTranscript.isNotBlank()) {
                                "“${uiState.livePartialTranscript}”"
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

                        // Direct state preview pills for testing Listening, Thinking, Speaking rings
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

            // "Say 'Riko'" Wake-Word -> Bottom-Center Pop-Up Ball Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = RikoCardGlass.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, RikoCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = RikoCyan,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Say “Riko” Wake-Word Pop-Up",
                                    color = RikoTextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (uiState.micPermissionGranted) {
                                        "Pops up Riko ball at bottom-center when you say “Riko”"
                                    } else {
                                        "Enable microphone so Riko can hear “Riko” hands-free"
                                    },
                                    color = RikoTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Switch(
                                checked = uiState.wakeWordEnabled,
                                onCheckedChange = onToggleWakeWord,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = RikoObsidian,
                                    checkedTrackColor = RikoCyan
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
                                    text = "Pop Bottom-Center Ball",
                                    color = RikoCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Floating Assistant Ball Control Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = RikoCardGlass.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, RikoCardBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(id = OFFICIAL_RIKO_LOGO_RES),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Draggable Floating Assistant Ball",
                                    color = RikoTextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Edge-docked draggable orb + system overlay",
                                    color = RikoTextSecondary,
                                    fontSize = 12.sp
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

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = onLaunchSystemOverlay,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RikoViolet.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = RikoCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pin System-Wide Overlay Orb",
                                color = RikoTextPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Quick Prompt Chips
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_PROMPTS.forEach { prompt ->
                        AssistChip(
                            onClick = { onSendPrompt(prompt) },
                            label = {
                                Text(
                                    text = prompt,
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

            // Conversation Feed with Riko avatar using riko_logo.jpg
            items(uiState.messages, key = { it.id }) { msg ->
                MessageBubble(message = msg)
            }

            // Extra bottom spacer so messages stay readable above the pop-up ball
            item {
                Spacer(modifier = Modifier.height(if (uiState.wakePopBallVisible) 180.dp else 20.dp))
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
                            text = "Say “Riko” or type anything…",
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
