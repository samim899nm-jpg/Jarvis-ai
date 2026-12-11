package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

val LocalJarvisTheme = staticCompositionLocalOf {
    JarvisThemeCatalog.allThemes.first()
}

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

fun buildJarvisColorScheme(spec: JarvisThemeSpec): ColorScheme {
    val surfaceElevated = lerp(spec.glassTint, spec.primaryNeon, 0.08f)
    val surfaceBright = lerp(spec.glassTint, spec.secondaryNeon, 0.14f)
    val outline = lerp(spec.glassTint, spec.primaryNeon, 0.35f)
    val outlineBright = lerp(spec.glassTint, spec.primaryNeon, 0.62f)
    return darkColorScheme(
        primary = spec.primaryNeon,
        onPrimary = HudOnCyan,
        primaryContainer = surfaceBright,
        onPrimaryContainer = spec.primaryNeon,
        secondary = spec.secondaryNeon,
        onSecondary = HudOnCyan,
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
    content: @Composable () -> Unit
) {
    val scheme = buildJarvisColorScheme(themeSpec)
    CompositionLocalProvider(LocalJarvisTheme provides themeSpec) {
        MaterialTheme(
            colorScheme = scheme,
            typography = JarvisTypography,
            shapes = JarvisShapes,
            content = content
        )
    }
}
