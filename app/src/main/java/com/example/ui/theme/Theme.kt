package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = HudCyan,
    onPrimary = HudOnCyan,
    primaryContainer = HudSurfaceBright,
    onPrimaryContainer = HudCyan,
    secondary = HudEmerald,
    onSecondary = HudOnCyan,
    secondaryContainer = HudSurfaceElevated,
    onSecondaryContainer = HudEmerald,
    tertiary = HudAmber,
    onTertiary = HudObsidian,
    tertiaryContainer = HudAmberContainer,
    onTertiaryContainer = HudAmber,
    background = HudObsidian,
    onBackground = HudTextPrimary,
    surface = HudDeepSlate,
    onSurface = HudTextPrimary,
    surfaceVariant = HudSurface,
    onSurfaceVariant = HudTextSecondary,
    surfaceContainerLowest = HudObsidian,
    surfaceContainerLow = HudDeepSlate,
    surfaceContainer = HudSurface,
    surfaceContainerHigh = HudSurfaceElevated,
    surfaceContainerHighest = HudSurfaceBright,
    outline = HudOutline,
    outlineVariant = HudOutlineBright,
    error = HudCrimson,
    onError = HudObsidian,
    errorContainer = HudCrimsonContainer,
    onErrorContainer = HudCrimson
)

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
