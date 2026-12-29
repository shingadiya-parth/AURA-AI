package com.example.aura.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as LucideR
import com.example.ui.theme.AuraThemeTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class AuraOrbState(val label: String, val subtitle: String) {
    IDLE("IDLE", "Tap or say \"Hey Aura\""),
    LISTENING("LISTENING", "Hearing you..."),
    THINKING("THINKING", "Planning next action..."),
    DONE("DONE", "Task verified!")
}

/**
 * Hero glowing animated AURA orb supporting 4 distinct states (idle, listening, thinking, done).
 * Uses lightweight Canvas math for smooth 60fps performance even on budget Android phones.
 */
@Composable
fun AuraHeroOrb(
    state: AuraOrbState,
    rmsLevel: Float = 0f,
    size: Dp = 228.dp,
    showCenterLabel: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val aura = AuraThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "orb_press_scale"
    )

    val infinite = rememberInfiniteTransition(label = "aura_orb_loop")
    val spinPrimary by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(
                durationMillis = when (state) {
                    AuraOrbState.THINKING -> 2600
                    AuraOrbState.LISTENING -> 5200
                    AuraOrbState.DONE -> 9000
                    AuraOrbState.IDLE -> 14000
                },
                easing = LinearEasing
            )
        ),
        label = "orb_spin_primary"
    )
    val spinCounter by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            tween(
                durationMillis = if (state == AuraOrbState.THINKING) 1900 else 10000,
                easing = LinearEasing
            )
        ),
        label = "orb_spin_counter"
    )
    val breath by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = if (state == AuraOrbState.LISTENING) 900 else 2200, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "orb_breath"
    )
    val ripplePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)),
        label = "orb_ripple"
    )

    val smoothRms by animateFloatAsState(
        targetValue = rmsLevel.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "orb_rms"
    )

    val coreStart by animateColorAsState(
        targetValue = when (state) {
            AuraOrbState.IDLE -> aura.accentStart
            AuraOrbState.LISTENING -> aura.accentPink
            AuraOrbState.THINKING -> aura.accentStart
            AuraOrbState.DONE -> aura.success
        },
        label = "orb_core_start"
    )
    val coreEnd by animateColorAsState(
        targetValue = when (state) {
            AuraOrbState.IDLE -> aura.accentEnd
            AuraOrbState.LISTENING -> aura.accentEnd
            AuraOrbState.THINKING -> aura.accentPink
            AuraOrbState.DONE -> aura.accentEnd
        },
        label = "orb_core_end"
    )

    val energyScale = when (state) {
        AuraOrbState.LISTENING -> 1.02f + smoothRms * 0.14f
        AuraOrbState.THINKING -> 1.00f + (breath - 1f) * 0.5f
        AuraOrbState.DONE -> 1.04f + (breath - 1f) * 0.35f
        AuraOrbState.IDLE -> breath
    }

    val clickableModifier = if (onClick != null) {
        Modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .scale(pressScale)
            .then(clickableModifier),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minD = this.size.minDimension
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Outer ambient diffused aura glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreStart.copy(alpha = if (state == AuraOrbState.IDLE) 0.28f else 0.44f),
                        coreEnd.copy(alpha = if (state == AuraOrbState.IDLE) 0.14f else 0.24f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minD * 0.50f * energyScale.coerceAtMost(1.10f)
                ),
                radius = minD * 0.50f * energyScale.coerceAtMost(1.10f),
                center = center
            )

            // Listening voice-reactive ripple rings
            if (state == AuraOrbState.LISTENING || state == AuraOrbState.DONE) {
                for (i in 0 until 2) {
                    val phase = (ripplePhase + i * 0.5f) % 1f
                    val r = minD * (0.28f + phase * (0.18f + if (state == AuraOrbState.LISTENING) smoothRms * 0.06f else 0f))
                    val alpha = (1f - phase) * (if (state == AuraOrbState.LISTENING) 0.55f else 0.42f)
                    drawCircle(
                        color = (if (i == 0) coreStart else coreEnd).copy(alpha = alpha),
                        radius = r,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            // Primary luminous ribbon arc ring
            rotate(spinPrimary, pivot = center) {
                val rOuter = minD * 0.39f
                val topLeft = Offset(center.x - rOuter, center.y - rOuter)
                val arcSize = Size(rOuter * 2, rOuter * 2)
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(coreStart, coreEnd, aura.accentPink, coreStart)
                    ),
                    startAngle = 0f,
                    sweepAngle = if (state == AuraOrbState.THINKING) 290f else 220f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = if (state == AuraOrbState.THINKING) 3.5.dp.toPx() else 2.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Counter-rotating secondary glass filament arc
            rotate(spinCounter, pivot = center) {
                val rMid = minD * 0.34f
                val topLeft = Offset(center.x - rMid, center.y - rMid)
                val arcSize = Size(rMid * 2, rMid * 2)
                drawArc(
                    color = coreEnd.copy(alpha = if (state == AuraOrbState.THINKING) 0.85f else 0.45f),
                    startAngle = 20f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = coreStart.copy(alpha = if (state == AuraOrbState.THINKING) 0.78f else 0.35f),
                    startAngle = 200f,
                    sweepAngle = 95f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Orbiting particles in Thinking state
            if (state == AuraOrbState.THINKING) {
                val rDot = minD * 0.43f
                for (i in 0 until 4) {
                    val angle = ((spinPrimary * 1.4f) + i * 90f) * PI / 180.0
                    val pt = Offset(
                        x = center.x + (cos(angle) * rDot).toFloat(),
                        y = center.y + (sin(angle) * rDot).toFloat()
                    )
                    drawCircle(
                        color = if (i % 2 == 0) coreEnd else aura.accentPink,
                        radius = 4.dp.toPx(),
                        center = pt
                    )
                }
            }

            // Inner glowing glass orb sphere
            val rInner = minD * 0.27f * energyScale.coerceAtMost(1.08f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreEnd.copy(alpha = 0.82f),
                        coreStart.copy(alpha = 0.86f),
                        Color(0xFF12102B).copy(alpha = 0.94f)
                    ),
                    center = Offset(center.x - rInner * 0.26f, center.y - rInner * 0.26f),
                    radius = rInner * 1.38f
                ),
                radius = rInner,
                center = center
            )

            // Crisp specular glass rim
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        coreEnd.copy(alpha = 0.38f),
                        coreStart.copy(alpha = 0.45f)
                    )
                ),
                radius = rInner,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        // Center icon & label
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(
                    when (state) {
                        AuraOrbState.IDLE -> LucideR.drawable.lucide_ic_mic
                        AuraOrbState.LISTENING -> LucideR.drawable.lucide_ic_audio_lines
                        AuraOrbState.THINKING -> LucideR.drawable.lucide_ic_sparkles
                        AuraOrbState.DONE -> LucideR.drawable.lucide_ic_check
                    }
                ),
                contentDescription = state.label,
                tint = Color.White,
                modifier = Modifier.size(if (showCenterLabel) 32.dp else 36.dp)
            )
            if (showCenterLabel) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.92f),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
