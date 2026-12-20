package com.riko.ai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.ui.theme.RikoCardBorder
import com.riko.ai.ui.theme.RikoCardGlass
import com.riko.ai.ui.theme.RikoCyan
import com.riko.ai.ui.theme.RikoMagenta
import com.riko.ai.ui.theme.RikoTextPrimary
import com.riko.ai.ui.theme.RikoTextSecondary
import com.riko.ai.ui.theme.RikoViolet

/**
 * Bottom-center holographic Riko AI assistant ball that pops up with a spring
 * bounce whenever the user says the "Riko" wake word.
 */
@Composable
fun WakePopBottomBall(
    visible: Boolean,
    state: RikoAssistantState,
    conversationActive: Boolean,
    amplitudeProvider: () -> Float,
    liveCaption: String,
    onOrbTap: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { fullHeight -> fullHeight },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + scaleIn(
                initialScale = 0.35f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { fullHeight -> fullHeight }
            ) + scaleOut(targetScale = 0.45f) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 72.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val accentColor = when (state) {
                    RikoAssistantState.IDLE -> RikoCyan
                    RikoAssistantState.LISTENING -> RikoCyan
                    RikoAssistantState.THINKING -> RikoViolet
                    RikoAssistantState.SPEAKING -> RikoMagenta
                }

                val headerTag = if (conversationActive) {
                    "RIKO • ${state.label.uppercase()} • CONVERSATION ON"
                } else {
                    "RIKO • ${state.label.uppercase()}"
                }

                Surface(
                    color = RikoCardGlass.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.72f)),
                    shadowElevation = 14.dp,
                    modifier = Modifier.widthIn(min = 190.dp, max = 335.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = 14.dp,
                            end = 6.dp,
                            top = 8.dp,
                            bottom = 8.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = headerTag,
                                color = accentColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = liveCaption.ifBlank { state.subtitle },
                                color = RikoTextPrimary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Start
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            shape = CircleShape,
                            color = RikoCardBorder.copy(alpha = 0.45f),
                            modifier = Modifier.size(28.dp)
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss Riko wake ball",
                                    tint = RikoTextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                RikoAnimatedOrb(
                    state = state,
                    orbSize = 86.dp,
                    amplitudeProvider = amplitudeProvider,
                    onClick = onOrbTap
                )
            }
        }
    }
}
