package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AnimationQuality
import com.example.ui.theme.LocalJarvisPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class HoloParticleSeed(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val speedFactor: Float,
    val phase: Float,
    val isBlue: Boolean
)

/**
 * Ambient cosmic obsidian background with purple/blue radial lighting and subtle floating particles.
 */
@Composable
fun HoloParticleBackground(
    quality: AnimationQuality = AnimationQuality.BALANCED,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
    val particleCount = when (quality) {
        AnimationQuality.HIGH -> 26
        AnimationQuality.BALANCED -> 16
        AnimationQuality.LOW -> 6
    }
    val seeds = remember(particleCount) {
        List(particleCount) { i ->
            HoloParticleSeed(
                xFrac = ((i * 73 + 17) % 100) / 100f,
                yFrac = ((i * 41 + 29) % 100) / 100f,
                radiusDp = 1.1f + (i % 4) * 0.55f,
                speedFactor = 0.6f + (i % 5) * 0.2f,
                phase = (i * 0.9f),
                isBlue = i % 2 == 0
            )
        }
    }
    val transition = rememberInfiniteTransition(label = "holoParticles")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particleDrift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgBase)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle top-right purple atmospheric glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = if (palette.isDark) 0.16f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.84f, size.height * 0.10f),
                    radius = size.maxDimension * 0.45f
                ),
                center = Offset(size.width * 0.84f, size.height * 0.10f),
                radius = size.maxDimension * 0.45f
            )
            // Subtle bottom-left blue atmospheric glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accentCyan.copy(alpha = if (palette.isDark) 0.14f else 0.07f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.14f, size.height * 0.85f),
                    radius = size.maxDimension * 0.44f
                ),
                center = Offset(size.width * 0.14f, size.height * 0.85f),
                radius = size.maxDimension * 0.44f
            )

            if (palette.isDark) {
                seeds.forEach { p ->
                    val px = (p.xFrac * size.width + cos(drift * p.speedFactor + p.phase) * 14f)
                        .coerceIn(4f, size.width - 4f)
                    val py = (p.yFrac * size.height + sin(drift * p.speedFactor + p.phase) * 18f)
                        .coerceIn(4f, size.height - 4f)
                    val alpha = (0.18f + 0.24f * (0.5f + 0.5f * sin(drift * 1.4f + p.phase)))
                    val color = if (p.isBlue) palette.accentCyan else palette.silver
                    drawCircle(
                        color = color.copy(alpha = alpha),
                        radius = p.radiusDp * density,
                        center = Offset(px, py)
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun V3SurfaceCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    accentBorder: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
    val shape = RoundedCornerShape(20.dp)
    val bgBrush = if (palette.isDark) {
        Brush.linearGradient(
            colors = if (elevated) {
                listOf(palette.surfaceElevated.copy(alpha = 0.90f), palette.surface.copy(alpha = 0.88f))
            } else {
                listOf(palette.glassSurface, palette.surfaceSubtle.copy(alpha = 0.88f))
            }
        )
    } else {
        Brush.linearGradient(
            colors = if (elevated) {
                listOf(palette.surfaceElevated, palette.surface)
            } else {
                listOf(palette.surface, palette.surface)
            }
        )
    }
    val borderBrush = if (accentBorder) {
        Brush.linearGradient(
            colors = listOf(
                palette.accent.copy(alpha = 0.65f),
                palette.accentCyan.copy(alpha = 0.50f),
                palette.silver.copy(alpha = 0.30f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                palette.borderStrong.copy(alpha = 0.65f),
                palette.border.copy(alpha = 0.55f)
            )
        )
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .background(bgBrush, shape)
            .border(BorderStroke(1.dp, borderBrush), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = Color.Transparent,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun HoloTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = palette.textPrimary
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun V3StatusPill(
    label: String,
    color: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.40f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun V3SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun V3QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    V3SurfaceCard(
        modifier = modifier,
        elevated = true,
        accentBorder = true,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    Brush.linearGradient(
                        listOf(tint.copy(alpha = 0.22f), palette.accentCyan.copy(alpha = 0.12f))
                    )
                )
                .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Audio-reactive waveform strip driven directly by normalized live microphone/TTS amplitude [level].
 */
@Composable
fun V3AudioWaveform(
    level: Float,
    isActive: Boolean,
    barCount: Int = 22,
    maxBarHeight: Dp = 32.dp,
    accentColor: Color = LocalJarvisPalette.current.accent,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val smoothed by animateFloatAsState(
        targetValue = if (isActive) level.coerceIn(0.06f, 1f) else 0.05f,
        animationSpec = tween(durationMillis = 80),
        label = "waveformLevel"
    )

    Row(
        modifier = modifier.height(maxBarHeight),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val mid = (barCount - 1) / 2f
        val activeColor = if (isActive) accentColor else palette.borderStrong
        val secondaryColor = if (isActive) palette.accentCyan else palette.border
        for (i in 0 until barCount) {
            val dist = abs(i - mid) / mid.coerceAtLeast(1f)
            val envelope = (1f - dist * 0.72f) * (0.65f + 0.35f * abs(sin(i * 1.15f + smoothed * 5f)))
            val fraction = if (isActive) (smoothed * envelope).coerceIn(0.14f, 1f) else 0.12f
            val barColor = if (i % 2 == 0) activeColor else secondaryColor
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(maxBarHeight * fraction)
                    .background(barColor, RoundedCornerShape(50))
            )
        }
    }
}
