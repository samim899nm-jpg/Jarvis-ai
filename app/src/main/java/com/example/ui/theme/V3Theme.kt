package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.AccentPreset
import com.example.model.ThemeMode

@Immutable
data class JarvisPalette(
    val isDark: Boolean,
    val bgBase: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentCyan: Color,
    val onAccent: Color,
    val danger: Color,
    val warning: Color,
    val userBubble: Color,
    val assistantBubble: Color
)

private fun buildDarkPalette(preset: AccentPreset): JarvisPalette {
    val accent = Color(preset.primaryHex)
    val cyan = Color(preset.secondaryHex)
    return JarvisPalette(
        isDark = true,
        bgBase = Color(0xFF060708),
        surface = Color(0xFF111417),
        surfaceElevated = Color(0xFF191E23),
        surfaceSubtle = Color(0xFF0D1013),
        border = Color(0xFF232A31),
        borderStrong = Color(0xFF323C46),
        textPrimary = Color(0xFFF3F6F8),
        textSecondary = Color(0xFF9CA8B4),
        textMuted = Color(0xFF6B7785),
        accent = accent,
        accentSoft = Color(0xFF34D399),
        accentCyan = cyan,
        onAccent = Color(0xFF031A11),
        danger = Color(0xFFEF4444),
        warning = Color(0xFFF59E0B),
        userBubble = Color(0xFF152922),
        assistantBubble = Color(0xFF111417)
    )
}

private fun buildLightPalette(preset: AccentPreset): JarvisPalette {
    val accent = when (preset) {
        AccentPreset.CYAN -> Color(0xFF0891B2)
        AccentPreset.GRAPHITE -> Color(0xFF334155)
        else -> Color(0xFF059669)
    }
    val cyan = Color(0xFF0E7490)
    return JarvisPalette(
        isDark = false,
        bgBase = Color(0xFFF6F8FA),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFF0F4F8),
        surfaceSubtle = Color(0xFFE9EEF3),
        border = Color(0xFFE2E8F0),
        borderStrong = Color(0xFFCBD5E1),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        textMuted = Color(0xFF64748B),
        accent = accent,
        accentSoft = Color(0xFF10B981),
        accentCyan = cyan,
        onAccent = Color(0xFFFFFFFF),
        danger = Color(0xFFDC2626),
        warning = Color(0xFFD97706),
        userBubble = Color(0xFFD1FAE5),
        assistantBubble = Color(0xFFFFFFFF)
    )
}

val LocalJarvisPalette = staticCompositionLocalOf {
    buildDarkPalette(AccentPreset.EMERALD)
}

val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisV3Theme(
    themeMode: ThemeMode,
    accentPreset: AccentPreset,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) buildDarkPalette(accentPreset) else buildLightPalette(accentPreset)
    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.accentSoft,
            tertiary = palette.accentCyan,
            background = palette.bgBase,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.accentSoft,
            tertiary = palette.accentCyan,
            background = palette.bgBase,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalJarvisPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JarvisTypography,
            shapes = JarvisShapes,
            content = content
        )
    }
}
