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
    val accentBrush: Brush
)

val LocalFreeStoragePalette = staticCompositionLocalOf {
    buildPalette(ThemeMode.DARK, AccentPreset.AURORA)
}

fun buildPalette(themeMode: ThemeMode, accent: AccentPreset): FreeStoragePalette {
    val (primary, secondary) = when (accent) {
        AccentPreset.AURORA -> Color(0xFF8B5CF6) to Color(0xFF22D3EE)
        AccentPreset.EMERALD -> Color(0xFF10B981) to Color(0xFF22D3EE)
        AccentPreset.SUNSET -> Color(0xFFF43F5E) to Color(0xFFF59E0B)
        AccentPreset.MONO -> Color(0xFF94A3B8) to Color(0xFFE2E8F0)
    }

    return if (themeMode == ThemeMode.DARK) {
        FreeStoragePalette(
            isDark = true,
            bg = Color(0xFF05060D),
            bgElevated = Color(0xFF0B0E1D),
            card = Color(0xFF11152B),
            cardHighlight = Color(0xFF191F3D),
            border = Color(0x1FFFFFFF),
            borderStrong = Color(0x36FFFFFF),
            textPrimary = Color(0xFFF2F4FF),
            textSecondary = Color(0xFFA7AEC8),
            textMuted = Color(0xFF6F7794),
            primary = primary,
            secondary = secondary,
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFFB7185),
            accentBrush = Brush.linearGradient(listOf(primary, secondary))
        )
    } else {
        FreeStoragePalette(
            isDark = false,
            bg = Color(0xFFF4F6FC),
            bgElevated = Color(0xFFFFFFFF),
            card = Color(0xFFFFFFFF),
            cardHighlight = Color(0xFFEEF2FF),
            border = Color(0x1A0F172A),
            borderStrong = Color(0x330F172A),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            textMuted = Color(0xFF64748B),
            primary = primary,
            secondary = secondary,
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            danger = Color(0xFFE11D48),
            accentBrush = Brush.linearGradient(listOf(primary, secondary))
        )
    }
}

@Composable
fun FreeStorageTheme(
    themeMode: ThemeMode = if (isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT,
    accent: AccentPreset = AccentPreset.AURORA,
    content: @Composable () -> Unit
) {
    val palette = buildPalette(themeMode, accent)

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = Color(0xFF090612),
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
