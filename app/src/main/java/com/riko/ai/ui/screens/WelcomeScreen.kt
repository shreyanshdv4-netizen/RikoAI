package com.riko.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riko.ai.model.RikoAssistantState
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(
    assistantState: RikoAssistantState,
    onSelectPreviewState: (RikoAssistantState) -> Unit,
    onContinueToDashboard: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(RikoObsidian, RikoDeepSpace, RikoObsidian)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = RikoCardGlass.copy(alpha = 0.85f),
                shape = CircleShape,
                border = BorderStroke(1.dp, RikoCardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = RikoCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "RIKO AI • HOLOGRAPHIC CORE",
                        color = RikoCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Official Riko AI Logo (riko_logo.jpg) with outer-ring live animation
            RikoAnimatedOrb(
                state = assistantState,
                orbSize = 156.dp,
                onClick = {
                    val next = when (assistantState) {
                        RikoAssistantState.IDLE -> RikoAssistantState.LISTENING
                        RikoAssistantState.LISTENING -> RikoAssistantState.THINKING
                        RikoAssistantState.THINKING -> RikoAssistantState.SPEAKING
                        RikoAssistantState.SPEAKING -> RikoAssistantState.IDLE
                    }
                    onSelectPreviewState(next)
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Meet Riko AI",
                color = RikoTextPrimary,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Your ambient voice & intelligence companion — always accessible from the Dashboard or the Floating Assistant Ball.",
                color = RikoTextSecondary,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Live animation ring preview selector around riko_logo.jpg
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RikoAssistantState.entries.forEach { mode ->
                    val selected = assistantState == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreviewState(mode) },
                        label = {
                            Text(
                                text = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RikoViolet.copy(alpha = 0.28f),
                            selectedLabelColor = RikoCyan,
                            containerColor = RikoCardGlass,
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

            Spacer(modifier = Modifier.height(22.dp))

            WelcomeFeatureRow(
                icon = Icons.Default.GraphicEq,
                accent = RikoCyan,
                title = "Live Voice & Neural Animations",
                subtitle = "Listening ripples, Thinking orbits, and Speaking harmonics animate smoothly around the holographic Riko orb."
            )
            Spacer(modifier = Modifier.height(10.dp))
            WelcomeFeatureRow(
                icon = Icons.Default.BubbleChart,
                accent = RikoMagenta,
                title = "Floating Assistant Ball",
                subtitle = "Keep Riko docked anywhere on screen for one-tap voice queries and instant status updates."
            )

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = onContinueToDashboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RikoCyan,
                    contentColor = RikoObsidian
                )
            ) {
                Text(
                    text = "Launch Riko Dashboard",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null
                )
            }
        }
    }
}

@Composable
private fun WelcomeFeatureRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = RikoCardGlass.copy(alpha = 0.88f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RikoCardBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = CircleShape,
                color = accent.copy(alpha = 0.16f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = RikoTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = RikoTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}
