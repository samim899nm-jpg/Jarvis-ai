package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

val LocalJarvisTheme = staticCompositionLocalOf {
    JarvisThemeCatalog.allThemes.first()
}

val LocalIsDarkTheme = staticCompositionLocalOf { true }

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

fun buildJarvisColorScheme(spec: JarvisThemeSpec, isDark: Boolean = true): ColorScheme {
    if (!isDark) {
        val primary = lerp(spec.primaryNeon, Color(0xFF065F46), 0.48f)
        val secondary = lerp(spec.secondaryNeon, Color(0xFF047857), 0.45f)
        return lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD1FAE5),
            onPrimaryContainer = Color(0xFF064E3B),
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE0F2FE),
            onSecondaryContainer = Color(0xFF0F172A),
            tertiary = lerp(spec.tertiaryNeon, Color(0xFF15803D), 0.45f),
            onTertiary = Color.White,
            background = Color(0xFFF1F5F9),
            onBackground = Color(0xFF0F172A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFE2E8F0),
            onSurfaceVariant = Color(0xFF475569),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF8FAFC),
            surfaceContainer = Color(0xFFF1F5F9),
            surfaceContainerHigh = Color(0xFFE2E8F0),
            surfaceContainerHighest = Color(0xFFCBD5E1),
            outline = Color(0xFF94A3B8),
            outlineVariant = Color(0xFFCBD5E1),
            error = Color(0xFFDC2626),
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF991B1B)
        )
    }

    val surfaceElevated = lerp(spec.glassTint, spec.primaryNeon, 0.08f)
    val surfaceBright = lerp(spec.glassTint, spec.secondaryNeon, 0.14f)
    val outline = lerp(spec.glassTint, spec.primaryNeon, 0.35f)
    val outlineBright = lerp(spec.glassTint, spec.primaryNeon, 0.62f)
    return darkColorScheme(
        primary = spec.primaryNeon,
        onPrimary = Color(0xFF001A09),
        primaryContainer = surfaceBright,
        onPrimaryContainer = spec.primaryNeon,
        secondary = spec.secondaryNeon,
        onSecondary = Color(0xFF001A12),
        secondaryContainer = surfaceElevated,
        onSecondaryContainer = spec.secondaryNeon,
        tertiary = spec.tertiaryNeon,
        onTertiary = HudObsidian,
        tertiaryContainer = lerp(spec.bgBottom, spec.tertiaryNeon, 0.22f),
        onTertiaryContainer = spec.tertiaryNeon,
        background = spec.bgTop,
        onBackground = HudTextPrimary,
        surface = spec.bgBottom,
        onSurface = HudTextPrimary,
        surfaceVariant = spec.glassTint,
        onSurfaceVariant = HudTextSecondary,
        surfaceContainerLowest = spec.bgTop,
        surfaceContainerLow = spec.bgBottom,
        surfaceContainer = spec.glassTint,
        surfaceContainerHigh = surfaceElevated,
        surfaceContainerHighest = surfaceBright,
        outline = outline,
        outlineVariant = outlineBright,
        error = HudCrimson,
        onError = HudObsidian,
        errorContainer = HudCrimsonContainer,
        onErrorContainer = HudCrimson
    )
}

@Composable
fun JarvisTheme(
    themeSpec: JarvisThemeSpec = JarvisThemeCatalog.allThemes.first(),
    isDark: Boolean = true,
    content: @Composable () -> Unit
) {
    val resolvedSpec = if (isDark) {
        themeSpec
    } else {
        themeSpec.copy(
            bgTop = Color(0xFFF1F5F9),
            bgBottom = Color(0xFFE2E8F0),
            glassTint = Color(0xFFFFFFFF),
            borderAlpha = 0.55f
        )
    }
    val scheme = buildJarvisColorScheme(themeSpec, isDark = isDark)
    CompositionLocalProvider(
        LocalJarvisTheme provides resolvedSpec,
        LocalIsDarkTheme provides isDark
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = JarvisTypography,
            shapes = JarvisShapes,
            content = content
        )
    }
}
