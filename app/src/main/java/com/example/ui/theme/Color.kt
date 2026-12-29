package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Core AURA Dark-First Palette
val AuraBgDark = Color(0xFF0B0B14)
val AuraCardDark = Color(0xFF16162A)
val AuraCardElevatedDark = Color(0xFF1E1E38)
val AuraCardHighestDark = Color(0xFF28284A)
val AuraBorderDark = Color(0xFF2B2B4E)
val AuraTextPrimaryDark = Color(0xFFF5F5FA)
val AuraTextSecondaryDark = Color(0xFFA7A7C6)
val AuraTextMutedDark = Color(0xFF6E6E92)

// Core AURA Light Palette
val AuraBgLight = Color(0xFFF5F6FB)
val AuraCardLight = Color(0xFFFFFFFF)
val AuraCardElevatedLight = Color(0xFFF0F1FA)
val AuraCardHighestLight = Color(0xFFE4E6F5)
val AuraBorderLight = Color(0xFFDADDF0)
val AuraTextPrimaryLight = Color(0xFF101022)
val AuraTextSecondaryLight = Color(0xFF555577)
val AuraTextMutedLight = Color(0xFF8383A6)

// Signature Brand Accents (default: Cosmic Violet -> Cyan + Pink)
val AuraViolet = Color(0xFF7C5CFF)
val AuraCyan = Color(0xFF22D3EE)
val AuraPink = Color(0xFFFF5CA8)

// Semantic Status Colors
val AuraSuccess = Color(0xFF10B981)
val AuraSuccessContainer = Color(0xFF0A2E25)
val AuraSuccessContainerLight = Color(0xFFDDF8EE)
val AuraWarning = Color(0xFFF59E0B)
val AuraWarningContainer = Color(0xFF332308)
val AuraWarningContainerLight = Color(0xFFFFF3DC)
val AuraError = Color(0xFFFF4D6D)
val AuraErrorContainer = Color(0xFF36101B)
val AuraErrorContainerLight = Color(0xFFFFE5EA)

// Legacy compatibility tokens (mapped to new Cosmic Violet -> Cyan palette)
val AuraVoidNavy = AuraBgDark
val AuraDeepNavy = AuraBgDark
val AuraSurfaceNavy = AuraCardDark
val AuraSurfaceElevated = AuraCardElevatedDark
val AuraSurfaceHighest = AuraCardHighestDark
val AuraBorderSubtle = AuraBorderDark
val AuraElectricBlue = AuraCyan
val AuraCyanGlow = AuraCyan
val AuraVioletAccent = AuraViolet
val AuraVioletSoft = AuraPink
val AuraTextPrimary = AuraTextPrimaryDark
val AuraTextSecondary = AuraTextSecondaryDark
val AuraTextMuted = AuraTextMutedDark

enum class AuraAccent(
    val id: String,
    val label: String,
    val start: Color,
    val end: Color,
    val spark: Color
) {
    COSMIC(
        id = "cosmic",
        label = "Cosmic",
        start = Color(0xFF7C5CFF),
        end = Color(0xFF22D3EE),
        spark = Color(0xFFFF5CA8)
    ),
    SOLAR(
        id = "solar",
        label = "Solar",
        start = Color(0xFFFF6B6B),
        end = Color(0xFFFFB347),
        spark = Color(0xFFFF5CA8)
    ),
    EMERALD(
        id = "emerald",
        label = "Emerald",
        start = Color(0xFF10B981),
        end = Color(0xFF22D3EE),
        spark = Color(0xFF7C5CFF)
    ),
    ORCHID(
        id = "orchid",
        label = "Orchid",
        start = Color(0xFFFF5CA8),
        end = Color(0xFF7C5CFF),
        spark = Color(0xFF22D3EE)
    );

    companion object {
        fun fromId(id: String?): AuraAccent {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: COSMIC
        }
    }
}

@Immutable
data class AuraColors(
    val isDark: Boolean,
    val accent: AuraAccent,
    val background: Color,
    val card: Color,
    val cardElevated: Color,
    val cardHighest: Color,
    val glass: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentStart: Color,
    val accentEnd: Color,
    val accentPink: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color
) {
    val primaryGradient: Brush
        get() = Brush.linearGradient(colors = listOf(accentStart, accentEnd))

    val orbGradient: Brush
        get() = Brush.linearGradient(colors = listOf(accentStart, accentEnd, accentPink))

    val subtleBorderGradient: Brush
        get() = Brush.linearGradient(
            colors = listOf(
                accentStart.copy(alpha = if (isDark) 0.42f else 0.30f),
                border.copy(alpha = if (isDark) 0.65f else 0.90f),
                accentEnd.copy(alpha = if (isDark) 0.32f else 0.24f)
            )
        )
}
