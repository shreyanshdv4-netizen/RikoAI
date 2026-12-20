package com.riko.ai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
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
import kotlin.math.roundToInt

/**
 * Draggable Floating Assistant Ball overlay using [RikoAnimatedOrb] so the exact
 * `riko_logo.jpg` glass orb remains intact while Listening, Thinking, and Speaking
 * animations radiate around its outer rim.
 */
@Composable
fun FloatingAssistantBallOverlay(
    state: RikoAssistantState,
    expanded: Boolean,
    onToggleExpanded: (Boolean) -> Unit,
    onSelectState: (RikoAssistantState) -> Unit,
    onQuickVoiceTrigger: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val ballContainerPx = with(density) { (58.dp * RikoOrbGeometry.HALO_MULTIPLIER).toPx() }
        val maxX = (constraints.maxWidth - ballContainerPx).coerceAtLeast(0f)
        val maxY = (constraints.maxHeight - ballContainerPx).coerceAtLeast(0f)

        var initialized by remember { mutableStateOf(false) }
        var offsetX by remember { mutableFloatStateOf(0f) }
        var offsetY by remember { mutableFloatStateOf(0f) }

        if (!initialized && maxX > 0f && maxY > 0f) {
            offsetX = (maxX - with(density) { 12.dp.toPx() }).coerceAtLeast(0f)
            offsetY = (maxY * 0.62f).coerceIn(0f, maxY)
            initialized = true
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .pointerInput(maxX, maxY) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxX)
                        offsetY = (offsetY + dragAmount.y).coerceIn(0f, maxY)
                    }
                }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(visible = expanded) {
                    Surface(
                        color = RikoCardGlass.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, RikoCardBorder),
                        shadowElevation = 10.dp,
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Riko Floating Orb • ${state.label}",
                                    color = RikoTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                IconButton(
                                    onClick = { onToggleExpanded(false) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Collapse floating menu",
                                        tint = RikoTextSecondary
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { onSelectState(RikoAssistantState.LISTENING) }) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = RikoCyan
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Listen", color = RikoCyan, fontSize = 11.sp)
                                }
                                TextButton(onClick = { onSelectState(RikoAssistantState.THINKING) }) {
                                    Icon(
                                        imageVector = Icons.Default.Psychology,
                                        contentDescription = null,
                                        tint = RikoViolet
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Think", color = RikoViolet, fontSize = 11.sp)
                                }
                                TextButton(onClick = { onSelectState(RikoAssistantState.SPEAKING) }) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = RikoMagenta
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Speak", color = RikoMagenta, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                RikoAnimatedOrb(
                    state = state,
                    orbSize = 58.dp,
                    onClick = {
                        if (!expanded) {
                            onToggleExpanded(true)
                            onQuickVoiceTrigger()
                        } else {
                            onToggleExpanded(false)
                        }
                    }
                )
            }
        }
    }
}
