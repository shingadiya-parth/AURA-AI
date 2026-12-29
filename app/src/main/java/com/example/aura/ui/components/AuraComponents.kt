package com.example.aura.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import com.example.R
import com.example.aura.core.TaskStatus
import com.example.ui.theme.AuraThemeTokens

/**
 * Full-bleed atmospheric backdrop adapting to Dark (nebula mesh) or Light (soft aura wash).
 */
@Composable
fun AuraAmbientBackground(
    modifier: Modifier = Modifier,
    showNebulaImage: Boolean = true,
    content: @Composable () -> Unit
) {
    val aura = AuraThemeTokens.colors
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.aura_nebula_bg_1798537689082)
    } else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(aura.background)
    ) {
        if (aura.isDark && showNebulaImage) {
            AsyncImage(
                model = R.drawable.aura_nebula_bg_1798537689082,
                contentDescription = null,
                placeholder = previewPainter,
                error = previewPainter,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.68f),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                aura.background.copy(alpha = 0.25f),
                                Color.Transparent,
                                aura.background.copy(alpha = 0.72f),
                                aura.background
                            )
                        )
                    )
            )
        } else if (!aura.isDark) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                aura.accentStart.copy(alpha = 0.14f),
                                aura.accentEnd.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(500f, 380f),
                            radius = 950f
                        )
                    )
            )
        }
        content()
    }
}

/**
 * Rounded 20dp glass card with soft gradient hairline glow border.
 */
@Composable
fun AuraCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    cornerRadius: Dp = 20.dp,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val aura = AuraThemeTokens.colors
    val shape = RoundedCornerShape(cornerRadius)
    val bg = containerColor ?: aura.glass
    val borderBrush = if (borderColor != null) {
        Brush.linearGradient(
            listOf(borderColor, borderColor.copy(alpha = 0.35f), borderColor.copy(alpha = 0.7f))
        )
    } else {
        aura.subtleBorderGradient
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = bg,
        border = BorderStroke(width = 1.dp, brush = borderBrush),
        tonalElevation = 0.dp,
        shadowElevation = if (aura.isDark) 0.dp else 4.dp
    ) {
        Column(
            modifier = Modifier.padding(padding),
            content = content
        )
    }
}

/**
 * Gradient CTA button with spring press-scale, ripple, and haptic feedback.
 */
@Composable
fun JarvisPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    enabled: Boolean = true,
    accentStart: Color? = null,
    accentEnd: Color? = null,
    contentColor: Color = Color.White
) {
    val aura = AuraThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "btn_press_scale"
    )
    val start = accentStart ?: aura.accentStart
    val end = accentEnd ?: aura.accentEnd
    val shape = RoundedCornerShape(50.dp)
    val bgBrush = if (enabled) {
        Brush.horizontalGradient(listOf(start, end))
    } else {
        Brush.horizontalGradient(listOf(aura.cardHighest, aura.cardHighest))
    }

    Box(
        modifier = modifier
            .scale(scale)
            .height(50.dp)
            .clip(shape)
            .background(bgBrush)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.25f))
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = if (enabled) contentColor else aura.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (enabled) contentColor else aura.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Translucent glass pill button with press-scale, ripple, and haptic feedback.
 */
@Composable
fun JarvisHudButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    accent: Color? = null,
    active: Boolean = false
) {
    val aura = AuraThemeTokens.colors
    val tint = accent ?: aura.accentEnd
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "hud_press_scale"
    )

    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        modifier = modifier
            .scale(scale)
            .height(48.dp),
        shape = RoundedCornerShape(50.dp),
        color = if (active) tint.copy(alpha = if (aura.isDark) 0.22f else 0.15f) else aura.glass,
        border = BorderStroke(
            width = if (active) 1.4.dp else 1.dp,
            color = if (active) tint else aura.border
        ),
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = if (active) tint else aura.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) (if (aura.isDark) Color.White else tint) else aura.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Custom animated gradient pill switch with 48dp touch target and haptics.
 */
@Composable
fun AuraSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val aura = AuraThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 3.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "switch_thumb"
    )
    val trackAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.45f,
        label = "switch_alpha"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .width(50.dp)
            .height(29.dp)
            .alpha(trackAlpha)
            .clip(RoundedCornerShape(50.dp))
            .background(
                if (checked) aura.primaryGradient
                else Brush.horizontalGradient(listOf(aura.cardHighest, aura.cardHighest))
            )
            .clickable(
                enabled = enabled,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(23.dp)
                .clip(CircleShape)
                .background(if (checked) Color.White else aura.textSecondary.copy(alpha = 0.85f))
        )
    }
}

/**
 * Smooth shimmer brush for subtle loading placeholders.
 */
@Composable
fun auraShimmerBrush(): Brush {
    val aura = AuraThemeTokens.colors
    val transition = rememberInfiniteTransition(label = "aura_shimmer")
    val x by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    return Brush.linearGradient(
        colors = listOf(
            aura.card,
            aura.cardElevated,
            aura.card
        ),
        start = Offset(x, 0f),
        end = Offset(x + 320f, 160f)
    )
}

@Composable
fun AuraShimmerCard(
    modifier: Modifier = Modifier,
    height: Dp = 84.dp
) {
    val brush = auraShimmerBrush()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(brush)
    )
}

@Composable
fun AuraSubScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    val aura = AuraThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("back_button")
        ) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_arrow_left),
                contentDescription = "Navigate back",
                tint = aura.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = aura.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = aura.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun AuraSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingLabel: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    val aura = AuraThemeTokens.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = aura.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (!trailingLabel.isNullOrBlank() && onTrailingClick != null) {
            Surface(
                onClick = onTrailingClick,
                shape = RoundedCornerShape(50.dp),
                color = Color.Transparent
            ) {
                Text(
                    text = trailingLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = aura.accentEnd,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    dotColor: Color = color
) {
    val bg by animateColorAsState(containerColor, label = "pill_bg")
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50.dp),
        color = bg,
        border = BorderStroke(1.dp, color.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun taskStatusColors(status: TaskStatus): Pair<Color, Color> {
    val aura = AuraThemeTokens.colors
    return when (status) {
        TaskStatus.COMPLETED -> aura.success to aura.successContainer
        TaskStatus.RUNNING, TaskStatus.PLANNING -> aura.accentEnd to aura.accentEnd.copy(alpha = if (aura.isDark) 0.16f else 0.12f)
        TaskStatus.WAITING_FOR_USER, TaskStatus.RECOVERING, TaskStatus.PAUSED -> aura.warning to aura.warningContainer
        TaskStatus.FAILED, TaskStatus.CANCELLED -> aura.error to aura.errorContainer
        TaskStatus.PENDING -> aura.textSecondary to aura.cardElevated
    }
}

@Composable
fun QuickActionTile(
    @DrawableRes iconRes: Int,
    label: String,
    accent: Color? = null,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val aura = AuraThemeTokens.colors
    val tint = accent ?: aura.accentEnd
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "tile_press"
    )

    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        modifier = modifier
            .scale(scale)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = aura.glass,
        border = BorderStroke(1.dp, aura.border),
        interactionSource = interactionSource
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = if (aura.isDark) 0.16f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = aura.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}
