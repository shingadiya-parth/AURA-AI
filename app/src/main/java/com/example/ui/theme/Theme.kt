package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalAuraColors = staticCompositionLocalOf { buildAuraColors(darkTheme = true, accent = AuraAccent.COSMIC) }

object AuraThemeTokens {
    val colors: AuraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAuraColors.current
}

fun buildAuraColors(darkTheme: Boolean, accent: AuraAccent): AuraColors {
    return if (darkTheme) {
        AuraColors(
            isDark = true,
            accent = accent,
            background = AuraBgDark,
            card = AuraCardDark,
            cardElevated = AuraCardElevatedDark,
            cardHighest = AuraCardHighestDark,
            glass = Color(0xCC16162A),
            border = AuraBorderDark,
            textPrimary = AuraTextPrimaryDark,
            textSecondary = AuraTextSecondaryDark,
            textMuted = AuraTextMutedDark,
            accentStart = accent.start,
            accentEnd = accent.end,
            accentPink = accent.spark,
            success = AuraSuccess,
            successContainer = AuraSuccessContainer,
            warning = AuraWarning,
            warningContainer = AuraWarningContainer,
            error = AuraError,
            errorContainer = AuraErrorContainer
        )
    } else {
        AuraColors(
            isDark = false,
            accent = accent,
            background = AuraBgLight,
            card = AuraCardLight,
            cardElevated = AuraCardElevatedLight,
            cardHighest = AuraCardHighestLight,
            glass = Color(0xEBFFFFFF),
            border = AuraBorderLight,
            textPrimary = AuraTextPrimaryLight,
            textSecondary = AuraTextSecondaryLight,
            textMuted = AuraTextMutedLight,
            accentStart = accent.start,
            accentEnd = accent.end,
            accentPink = accent.spark,
            success = Color(0xFF059669),
            successContainer = AuraSuccessContainerLight,
            warning = Color(0xFFD97706),
            warningContainer = AuraWarningContainerLight,
            error = Color(0xFFE11D48),
            errorContainer = AuraErrorContainerLight
        )
    }
}

val AuraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AuraTheme(
    darkTheme: Boolean = true,
    accent: AuraAccent = AuraAccent.COSMIC,
    content: @Composable () -> Unit
) {
    val auraColors = buildAuraColors(darkTheme = darkTheme, accent = accent)
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = accent.start,
            onPrimary = Color.White,
            primaryContainer = accent.start.copy(alpha = 0.22f),
            onPrimaryContainer = AuraTextPrimaryDark,
            secondary = accent.end,
            onSecondary = Color(0xFF05131A),
            secondaryContainer = accent.end.copy(alpha = 0.18f),
            onSecondaryContainer = AuraTextPrimaryDark,
            tertiary = accent.spark,
            onTertiary = Color.White,
            tertiaryContainer = accent.spark.copy(alpha = 0.20f),
            onTertiaryContainer = AuraTextPrimaryDark,
            background = auraColors.background,
            onBackground = auraColors.textPrimary,
            surface = auraColors.card,
            onSurface = auraColors.textPrimary,
            surfaceVariant = auraColors.cardElevated,
            onSurfaceVariant = auraColors.textSecondary,
            surfaceContainerLowest = auraColors.background,
            surfaceContainerLow = Color(0xFF111120),
            surfaceContainer = auraColors.card,
            surfaceContainerHigh = auraColors.cardElevated,
            surfaceContainerHighest = auraColors.cardHighest,
            outline = auraColors.border,
            outlineVariant = Color(0xFF20203A),
            error = auraColors.error,
            onError = Color.White,
            errorContainer = auraColors.errorContainer,
            onErrorContainer = Color(0xFFFFD6DF)
        )
    } else {
        lightColorScheme(
            primary = accent.start,
            onPrimary = Color.White,
            primaryContainer = accent.start.copy(alpha = 0.14f),
            onPrimaryContainer = AuraTextPrimaryLight,
            secondary = Color(0xFF0891B2),
            onSecondary = Color.White,
            secondaryContainer = accent.end.copy(alpha = 0.18f),
            onSecondaryContainer = AuraTextPrimaryLight,
            tertiary = accent.spark,
            onTertiary = Color.White,
            tertiaryContainer = accent.spark.copy(alpha = 0.14f),
            onTertiaryContainer = AuraTextPrimaryLight,
            background = auraColors.background,
            onBackground = auraColors.textPrimary,
            surface = auraColors.card,
            onSurface = auraColors.textPrimary,
            surfaceVariant = auraColors.cardElevated,
            onSurfaceVariant = auraColors.textSecondary,
            surfaceContainerLowest = auraColors.card,
            surfaceContainerLow = Color(0xFFF8F8FD),
            surfaceContainer = auraColors.card,
            surfaceContainerHigh = auraColors.cardElevated,
            surfaceContainerHighest = auraColors.cardHighest,
            outline = auraColors.border,
            outlineVariant = Color(0xFFE9EBF6),
            error = auraColors.error,
            onError = Color.White,
            errorContainer = auraColors.errorContainer,
            onErrorContainer = Color(0xFF6B0F26)
        )
    }

    CompositionLocalProvider(LocalAuraColors provides auraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AuraTypography,
            shapes = AuraShapes,
            content = content
        )
    }
}
