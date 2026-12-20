package com.riko.ai.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.riko.ai.R
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.ui.theme.RikoCyan
import com.riko.ai.ui.theme.RikoMagenta
import com.riko.ai.ui.theme.RikoViolet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Official logo drawable resource ID used across all Riko AI screens,
 * animations, and floating assistant surfaces.
 */
@DrawableRes
val OFFICIAL_RIKO_LOGO_RES: Int = R.drawable.riko_logo

/**
 * Computes outer-ring geometry so every animation effect (Listening ripples,
 * Thinking orbital arcs, Speaking radial equalizer bars) is guaranteed to render
 * strictly outside the circular boundary of [OFFICIAL_RIKO_LOGO_RES].
 */
object RikoOrbGeometry {
    const val HALO_MULTIPLIER: Float = 1.56f
    const val MIN_RING_CLEARANCE_FACTOR: Float = 1.03f

    fun containerSizeDp(orbSizeDp: Float): Float = orbSizeDp * HALO_MULTIPLIER

    fun minimumEffectRadiusPx(orbRadiusPx: Float): Float =
        orbRadiusPx * MIN_RING_CLEARANCE_FACTOR
}

/**
 * Renders the untouched official Riko AI logo (`R.drawable.riko_logo`) at the center
 * and draws state-driven animations strictly around its outer perimeter:
 * - [RikoAssistantState.IDLE]: Gentle ambient holographic aura around the glass rim.
 * - [RikoAssistantState.LISTENING]: Expanding concentric sonar ripples + reactive audio halo.
 * - [RikoAssistantState.THINKING]: Counter-rotating holographic orbital arcs + orbiting neural nodes.
 * - [RikoAssistantState.SPEAKING]: 360-degree radial harmonic equalizer bars + dual acoustic rings.
 */
@Composable
fun RikoAnimatedOrb(
    state: RikoAssistantState,
    orbSize: Dp = 148.dp,
    amplitude: Float = 0.65f,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val totalCanvasSize = orbSize * RikoOrbGeometry.HALO_MULTIPLIER
    val infiniteTransition = rememberInfiniteTransition(label = "riko_orb_outer_halo")

    val primaryPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "primary_phase"
    )

    val rotationDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbital_rotation"
    )

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_pulse"
    )

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(totalCanvasSize)
            .then(clickModifier),
        contentAlignment = Alignment.Center
    ) {
        // Outer animation layer drawn strictly around the circular orb radius
        Canvas(modifier = Modifier.fillMaxSize()) {
            val orbRadiusPx = (orbSize.toPx()) * 0.5f
            when (state) {
                RikoAssistantState.IDLE -> drawIdleOuterAura(
                    orbRadius = orbRadiusPx,
                    rotationDeg = rotationDeg,
                    pulse = pulse
                )
                RikoAssistantState.LISTENING -> drawListeningRipples(
                    orbRadius = orbRadiusPx,
                    phase = primaryPhase,
                    amplitude = amplitude.coerceIn(0.15f, 1f)
                )
                RikoAssistantState.THINKING -> drawThinkingOrbits(
                    orbRadius = orbRadiusPx,
                    rotationDeg = rotationDeg,
                    pulse = pulse
                )
                RikoAssistantState.SPEAKING -> drawSpeakingEqualizer(
                    orbRadius = orbRadiusPx,
                    phase = primaryPhase,
                    amplitude = amplitude.coerceIn(0.25f, 1f)
                )
            }
        }

        // Exact official Riko AI logo (riko_logo.jpg) preserved untouched in the center
        Image(
            painter = painterResource(id = OFFICIAL_RIKO_LOGO_RES),
            contentDescription = stringResource(id = R.string.riko_logo_content_desc),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(orbSize)
                .clip(CircleShape)
        )
    }
}

private fun DrawScope.drawIdleOuterAura(
    orbRadius: Float,
    rotationDeg: Float,
    pulse: Float
) {
    val minR = RikoOrbGeometry.minimumEffectRadiusPx(orbRadius)
    val glowRadius = minR * (1.03f + (pulse - 0.85f) * 0.18f)

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.Transparent,
                RikoCyan.copy(alpha = 0.20f),
                RikoViolet.copy(alpha = 0.12f),
                Color.Transparent
            ),
            center = center,
            radius = orbRadius * 1.38f
        ),
        radius = orbRadius * 1.38f,
        center = center
    )

    rotate(degrees = rotationDeg * 0.35f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(
                    RikoCyan.copy(alpha = 0.55f),
                    RikoViolet.copy(alpha = 0.35f),
                    RikoMagenta.copy(alpha = 0.50f),
                    RikoCyan.copy(alpha = 0.55f)
                ),
                center = center
            ),
            radius = glowRadius,
            center = center,
            style = Stroke(width = (orbRadius * 0.03f).coerceAtLeast(1.5f))
        )
    }
}

private fun DrawScope.drawListeningRipples(
    orbRadius: Float,
    phase: Float,
    amplitude: Float
) {
    val baseRadius = RikoOrbGeometry.minimumEffectRadiusPx(orbRadius)
    val maxExpansion = orbRadius * (0.42f + amplitude * 0.10f)

    // Base live microphone capture ring around the glass rim
    drawCircle(
        color = RikoCyan.copy(alpha = 0.72f),
        radius = baseRadius + orbRadius * 0.02f * amplitude,
        center = center,
        style = Stroke(width = (orbRadius * 0.042f).coerceAtLeast(2f))
    )

    // Three staggered concentric sonar waves expanding outward around riko_logo.jpg
    for (waveIndex in 0 until 3) {
        val waveProgress = (phase + waveIndex / 3f) % 1f
        val rippleRadius = baseRadius + maxExpansion * waveProgress
        val alpha = (1f - waveProgress) * (0.68f + 0.22f * amplitude)
        val ringColor = when (waveIndex) {
            0 -> RikoCyan
            1 -> RikoViolet
            else -> RikoMagenta
        }

        drawCircle(
            color = ringColor.copy(alpha = alpha.coerceIn(0f, 0.9f)),
            radius = rippleRadius,
            center = center,
            style = Stroke(
                width = ((1f - waveProgress * 0.55f) * orbRadius * 0.045f).coerceAtLeast(1.5f)
            )
        )
    }
}

private fun DrawScope.drawThinkingOrbits(
    orbRadius: Float,
    rotationDeg: Float,
    pulse: Float
) {
    val innerOrbitR = RikoOrbGeometry.minimumEffectRadiusPx(orbRadius) * 1.07f
    val outerOrbitR = orbRadius * 1.28f
    val strokeInner = (orbRadius * 0.048f).coerceAtLeast(2f)
    val strokeOuter = (orbRadius * 0.036f).coerceAtLeast(1.5f)

    // Inner clockwise holographic comet arcs around riko_logo.jpg
    rotate(degrees = rotationDeg, pivot = center) {
        val topLeft = Offset(center.x - innerOrbitR, center.y - innerOrbitR)
        val arcSize = Size(innerOrbitR * 2f, innerOrbitR * 2f)

        drawArc(
            brush = Brush.sweepGradient(
                listOf(
                    Color.Transparent,
                    RikoCyan.copy(alpha = 0.92f),
                    RikoViolet.copy(alpha = 0.95f),
                    Color.Transparent
                ),
                center = center
            ),
            startAngle = 10f,
            sweepAngle = 125f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeInner, cap = StrokeCap.Round)
        )

        drawArc(
            brush = Brush.sweepGradient(
                listOf(
                    Color.Transparent,
                    RikoMagenta.copy(alpha = 0.88f),
                    RikoCyan.copy(alpha = 0.90f),
                    Color.Transparent
                ),
                center = center
            ),
            startAngle = 190f,
            sweepAngle = 125f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeInner, cap = StrokeCap.Round)
        )
    }

    // Outer counter-rotating neural orbit + orbiting light particles
    rotate(degrees = -rotationDeg * 1.35f, pivot = center) {
        val topLeft = Offset(center.x - outerOrbitR, center.y - outerOrbitR)
        val arcSize = Size(outerOrbitR * 2f, outerOrbitR * 2f)

        for (segment in 0 until 3) {
            drawArc(
                color = when (segment) {
                    0 -> RikoCyan.copy(alpha = 0.65f)
                    1 -> RikoViolet.copy(alpha = 0.65f)
                    else -> RikoMagenta.copy(alpha = 0.65f)
                },
                startAngle = segment * 120f,
                sweepAngle = 64f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeOuter, cap = StrokeCap.Round)
            )
        }
    }

    // Six orbiting neural nodes around the perimeter
    val nodeCount = 6
    for (i in 0 until nodeCount) {
        val angleRad = ((rotationDeg * 1.4f + i * (360f / nodeCount)) * PI / 180.0)
        val orbitR = if (i % 2 == 0) innerOrbitR else outerOrbitR
        val nx = center.x + (orbitR * cos(angleRad)).toFloat()
        val ny = center.y + (orbitR * sin(angleRad)).toFloat()
        val nodeColor = when (i % 3) {
            0 -> RikoCyan
            1 -> RikoMagenta
            else -> RikoViolet
        }
        val dotRadius = (orbRadius * 0.042f * pulse).coerceAtLeast(2.2f)
        drawCircle(
            color = nodeColor.copy(alpha = 0.32f),
            radius = dotRadius * 2.1f,
            center = Offset(nx, ny)
        )
        drawCircle(
            color = Color.White,
            radius = dotRadius * 0.85f,
            center = Offset(nx, ny)
        )
    }
}

private fun DrawScope.drawSpeakingEqualizer(
    orbRadius: Float,
    phase: Float,
    amplitude: Float
) {
    val startR = RikoOrbGeometry.minimumEffectRadiusPx(orbRadius) * 1.03f
    val maxBarLength = orbRadius * (0.34f * amplitude + 0.08f)
    val barCount = 36
    val phaseRad = phase * 2f * PI.toFloat()

    // Inner glowing rim around riko_logo.jpg
    drawCircle(
        brush = Brush.sweepGradient(
            listOf(RikoCyan, RikoViolet, RikoMagenta, RikoCyan),
            center = center
        ),
        radius = startR,
        center = center,
        style = Stroke(width = (orbRadius * 0.032f).coerceAtLeast(1.5f))
    )

    // 36 radial harmonic equalizer bars extending outward from riko_logo.jpg
    for (i in 0 until barCount) {
        val angle = (i.toFloat() / barCount) * 2f * PI.toFloat()
        val harmonic1 = sin(angle * 4f + phaseRad * 2f)
        val harmonic2 = cos(angle * 7f - phaseRad * 3f)
        val normalized = ((harmonic1 * 0.55f + harmonic2 * 0.45f) + 1f) * 0.5f
        val barLen = (orbRadius * 0.06f) + maxBarLength * normalized

        val x1 = center.x + startR * cos(angle)
        val y1 = center.y + startR * sin(angle)
        val x2 = center.x + (startR + barLen) * cos(angle)
        val y2 = center.y + (startR + barLen) * sin(angle)

        val barColor = when {
            normalized > 0.68f -> RikoMagenta
            normalized > 0.38f -> RikoCyan
            else -> RikoViolet
        }

        drawLine(
            color = barColor.copy(alpha = 0.88f),
            start = Offset(x1, y1),
            end = Offset(x2, y2),
            strokeWidth = (orbRadius * 0.044f).coerceAtLeast(2f),
            cap = StrokeCap.Round
        )
    }
}
