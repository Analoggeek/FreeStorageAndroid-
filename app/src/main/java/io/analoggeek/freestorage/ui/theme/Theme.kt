package io.analoggeek.freestorage.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.analoggeek.freestorage.model.AccentPreset
import io.analoggeek.freestorage.model.ThemeMode

@Immutable
data class FreeStoragePalette(
    val isDark: Boolean,
    val bg: Color,
    val bgElevated: Color,
    val card: Color,
    val cardHighlight: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val primary: Color,
    val secondary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val accentBrush: Brush,
    val heroGlowBrush: Brush
)

val LocalFreeStoragePalette = staticCompositionLocalOf {
    buildPalette(ThemeMode.DARK, AccentPreset.MATRIX)
}

fun buildPalette(themeMode: ThemeMode, accent: AccentPreset): FreeStoragePalette {
    val (primary, secondary) = when (accent) {
        AccentPreset.MATRIX -> Color(0xFF22C55E) to Color(0xFFA3E635)
        AccentPreset.AURORA -> Color(0xFF8B5CF6) to Color(0xFF22D3EE)
        AccentPreset.EMERALD -> Color(0xFF10B981) to Color(0xFF2DD4BF)
        AccentPreset.SUNSET -> Color(0xFFF43F5E) to Color(0xFFF59E0B)
        AccentPreset.MONO -> Color(0xFF94A3B8) to Color(0xFFE2E8F0)
    }

    val isMatrix = accent == AccentPreset.MATRIX

    return if (themeMode == ThemeMode.DARK) {
        FreeStoragePalette(
            isDark = true,
            bg = if (isMatrix) Color(0xFF040A06) else Color(0xFF05060D),
            bgElevated = if (isMatrix) Color(0xFF08140C) else Color(0xFF0B0E1D),
            card = if (isMatrix) Color(0xFF0D1D13) else Color(0xFF11152B),
            cardHighlight = if (isMatrix) Color(0xFF142E1E) else Color(0xFF191F3D),
            border = if (isMatrix) Color(0x264ADE80) else Color(0x1FFFFFFF),
            borderStrong = if (isMatrix) Color(0x4D4ADE80) else Color(0x36FFFFFF),
            textPrimary = Color(0xFFF3FAF5),
            textSecondary = if (isMatrix) Color(0xFFA7C4B2) else Color(0xFFA7AEC8),
            textMuted = if (isMatrix) Color(0xFF6B8A78) else Color(0xFF6F7794),
            primary = primary,
            secondary = secondary,
            success = Color(0xFF4ADE80),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFFB7185),
            accentBrush = Brush.linearGradient(listOf(primary, secondary)),
            heroGlowBrush = Brush.verticalGradient(
                listOf(
                    primary.copy(alpha = 0.22f),
                    secondary.copy(alpha = 0.06f),
                    Color.Transparent
                )
            )
        )
    } else {
        FreeStoragePalette(
            isDark = false,
            bg = Color(0xFFF2F8F4),
            bgElevated = Color(0xFFFFFFFF),
            card = Color(0xFFFFFFFF),
            cardHighlight = Color(0xFFE8F7EE),
            border = Color(0x1A0F172A),
            borderStrong = Color(0x3316A34A),
            textPrimary = Color(0xFF07170E),
            textSecondary = Color(0xFF335240),
            textMuted = Color(0xFF5D7A68),
            primary = if (isMatrix) Color(0xFF16A34A) else primary,
            secondary = if (isMatrix) Color(0xFF65A30D) else secondary,
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFE11D48),
            accentBrush = Brush.linearGradient(listOf(primary, secondary)),
            heroGlowBrush = Brush.verticalGradient(
                listOf(primary.copy(alpha = 0.14f), Color.Transparent)
            )
        )
    }
}

@Composable
fun FreeStorageTheme(
    themeMode: ThemeMode = if (isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT,
    accent: AccentPreset = AccentPreset.MATRIX,
    content: @Composable () -> Unit
) {
    val palette = buildPalette(themeMode, accent)

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = Color(0xFF031408),
            secondary = palette.secondary,
            background = palette.bg,
            surface = palette.bgElevated,
            surfaceVariant = palette.card,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderStrong,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = Color.White,
            secondary = palette.secondary,
            background = palette.bg,
            surface = palette.bgElevated,
            surfaceVariant = palette.cardHighlight,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderStrong,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalFreeStoragePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
