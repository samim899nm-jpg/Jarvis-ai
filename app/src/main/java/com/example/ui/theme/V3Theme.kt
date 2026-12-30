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
    val glassSurface: Color,
    val glassBorder: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val silver: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentCyan: Color,
    val purpleGlow: Color,
    val blueGlow: Color,
    val onAccent: Color,
    val danger: Color,
    val warning: Color,
    val success: Color,
    val userBubble: Color,
    val assistantBubble: Color
)

private fun buildDarkPalette(preset: AccentPreset): JarvisPalette {
    val accent = Color(preset.primaryHex)
    val secondary = Color(preset.secondaryHex)
    val softAccent = when (preset) {
        AccentPreset.HOLO_PURPLE -> Color(0xFFA78BFA)
        AccentPreset.SAPPHIRE_SILVER -> Color(0xFF93C5FD)
        AccentPreset.EMERALD, AccentPreset.SOFT_GREEN -> Color(0xFF34D399)
        else -> Color(0xFF60A5FA)
    }
    return JarvisPalette(
        isDark = true,
        bgBase = Color(0xFF040611),
        surface = Color(0xFF0B1024),
        surfaceElevated = Color(0xFF131B38),
        surfaceSubtle = Color(0xFF080C1C),
        glassSurface = Color(0xCC0D132B),
        glassBorder = Color(0x4D94A3B8),
        border = Color(0xFF232D52),
        borderStrong = Color(0xFF39487A),
        textPrimary = Color(0xFFF1F5F9),
        textSecondary = Color(0xFFCBD5E1),
        textMuted = Color(0xFF7C8DB0),
        silver = Color(0xFFE2E8F0),
        accent = accent,
        accentSoft = softAccent,
        accentCyan = secondary,
        purpleGlow = Color(0xFF8B5CF6),
        blueGlow = Color(0xFF38BDF8),
        onAccent = Color(0xFFF8FAFC),
        danger = Color(0xFFF43F5E),
        warning = Color(0xFFF59E0B),
        success = Color(0xFF10B981),
        userBubble = Color(0xFF1B1945),
        assistantBubble = Color(0xFF0E152E)
    )
}

private fun buildLightPalette(preset: AccentPreset): JarvisPalette {
    val accent = when (preset) {
        AccentPreset.HOLO_PURPLE -> Color(0xFF6D28D9)
        AccentPreset.SAPPHIRE_SILVER -> Color(0xFF2563EB)
        AccentPreset.CYAN -> Color(0xFF0891B2)
        AccentPreset.GRAPHITE -> Color(0xFF334155)
        else -> Color(0xFF059669)
    }
    val secondary = when (preset) {
        AccentPreset.HOLO_PURPLE -> Color(0xFF0284C7)
        AccentPreset.SAPPHIRE_SILVER -> Color(0xFF475569)
        else -> Color(0xFF0E7490)
    }
    return JarvisPalette(
        isDark = false,
        bgBase = Color(0xFFF4F6FC),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFEEF2FF),
        surfaceSubtle = Color(0xFFE2E8F8),
        glassSurface = Color(0xE6FFFFFF),
        glassBorder = Color(0x556D28D9),
        border = Color(0xFFD7DFF2),
        borderStrong = Color(0xFFB7C4E6),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF334155),
        textMuted = Color(0xFF64748B),
        silver = Color(0xFF475569),
        accent = accent,
        accentSoft = Color(0xFF7C3AED),
        accentCyan = secondary,
        purpleGlow = Color(0xFF7C3AED),
        blueGlow = Color(0xFF0284C7),
        onAccent = Color(0xFFFFFFFF),
        danger = Color(0xFFDC2626),
        warning = Color(0xFFD97706),
        success = Color(0xFF059669),
        userBubble = Color(0xFFEDE9FE),
        assistantBubble = Color(0xFFFFFFFF)
    )
}

val LocalJarvisPalette = staticCompositionLocalOf {
    buildDarkPalette(AccentPreset.HOLO_PURPLE)
}

val JarvisShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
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
