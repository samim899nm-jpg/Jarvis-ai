package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCrimson
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme
import kotlin.math.cos
import kotlin.math.sin

enum class JarvisCoreState(val label: String) {
    IDLE("STANDBY"),
    LISTENING("LISTENING"),
    THINKING("THINKING"),
    PROCESSING("PROCESSING"),
    SPEAKING("SPEAKING"),
    VISION("VISION SCAN"),
    CODING("CODING STUDIO"),
    SUCCESS("VERIFIED"),
    ERROR("ALERT"),
    OFFLINE("OFFLINE")
}

@Composable
fun NeonGlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    cornerRadius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalJarvisTheme.current
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val resolvedBorder = borderColor ?: theme.primaryNeon
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius),
        color = if (isDark) theme.glassTint.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.90f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    resolvedBorder.copy(alpha = if (isDark) theme.borderAlpha else 0.75f),
                    theme.secondaryNeon.copy(alpha = theme.borderAlpha * 0.45f),
                    resolvedBorder.copy(alpha = theme.borderAlpha * 0.80f)
                )
            )
        ),
        tonalElevation = if (isDark) 4.dp else 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun JarvisAiCoreCanvas(
    state: JarvisCoreState,
    modifier: Modifier = Modifier,
    size: Dp = 152.dp,
    audioEnvelope: Float = 0f,
    showLabel: Boolean = true
) {
    val theme = LocalJarvisTheme.current
    val transition = rememberInfiniteTransition(label = "jarvis_core")
    val spinFast by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    JarvisCoreState.THINKING, JarvisCoreState.PROCESSING -> 2600
                    JarvisCoreState.LISTENING, JarvisCoreState.SPEAKING -> 3800
                    JarvisCoreState.OFFLINE -> 12000
                    else -> 6400
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "core_spin"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    val activeColor by animateColorAsState(
        targetValue = when (state) {
            JarvisCoreState.LISTENING -> HudEmerald
            JarvisCoreState.SPEAKING -> theme.primaryNeon
            JarvisCoreState.THINKING, JarvisCoreState.PROCESSING -> theme.secondaryNeon
            JarvisCoreState.VISION -> theme.tertiaryNeon
            JarvisCoreState.CODING -> HudAmber
            JarvisCoreState.SUCCESS -> HudEmerald
            JarvisCoreState.ERROR -> HudCrimson
            JarvisCoreState.OFFLINE -> Color(0xFF607D8B)
            JarvisCoreState.IDLE -> theme.primaryNeon
        },
        label = "core_color"
    )

    val centerIcon: ImageVector = when (state) {
        JarvisCoreState.IDLE -> Icons.Default.AutoAwesome
        JarvisCoreState.LISTENING -> Icons.Default.Mic
        JarvisCoreState.THINKING, JarvisCoreState.PROCESSING -> Icons.Default.Psychology
        JarvisCoreState.SPEAKING -> Icons.Default.GraphicEq
        JarvisCoreState.VISION -> Icons.Default.Visibility
        JarvisCoreState.CODING -> Icons.Default.Code
        JarvisCoreState.SUCCESS -> Icons.Default.CheckCircle
        JarvisCoreState.ERROR -> Icons.Default.ErrorOutline
        JarvisCoreState.OFFLINE -> Icons.Default.CloudOff
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(this.size.width / 2f, this.size.height / 2f)
                val baseR = this.size.minDimension * 0.44f
                val env = (pulse + audioEnvelope * 0.22f).coerceIn(0.8f, 1.3f)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.28f * theme.glowStrength.coerceAtMost(1f)),
                            Color.Transparent
                        ),
                        center = c,
                        radius = baseR * 1.32f * env
                    ),
                    radius = baseR * 1.32f * env,
                    center = c
                )

                // Outer segmented arc
                val r1 = baseR * 1.02f
                for (i in 0 until 4) {
                    drawArc(
                        color = activeColor.copy(alpha = 0.8f),
                        startAngle = spinFast + i * 90f,
                        sweepAngle = 58f,
                        useCenter = false,
                        topLeft = Offset(c.x - r1, c.y - r1),
                        size = Size(r1 * 2f, r1 * 2f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Counter-rotating telemetry ring
                val r2 = baseR * 0.80f
                for (i in 0 until 3) {
                    drawArc(
                        color = theme.secondaryNeon.copy(alpha = 0.72f),
                        startAngle = -spinFast * 1.3f + i * 120f,
                        sweepAngle = 72f,
                        useCenter = false,
                        topLeft = Offset(c.x - r2, c.y - r2),
                        size = Size(r2 * 2f, r2 * 2f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Audio / state tick marks
                val ticks = 24
                val rTickIn = baseR * 0.62f
                for (i in 0 until ticks) {
                    val deg = (i * (360f / ticks)) + spinFast * 0.35f
                    val rad = Math.toRadians(deg.toDouble()).toFloat()
                    val wave = if (state == JarvisCoreState.SPEAKING || state == JarvisCoreState.LISTENING) {
                        (0.35f + 0.65f * kotlin.math.abs(sin((spinFast * 0.08f) + i * 0.7f))) * (0.5f + audioEnvelope)
                    } else {
                        0.45f
                    }
                    val rTickOut = rTickIn + (baseR * 0.14f * wave)
                    drawLine(
                        color = activeColor.copy(alpha = 0.65f),
                        start = Offset(c.x + cos(rad) * rTickIn, c.y + sin(rad) * rTickIn),
                        end = Offset(c.x + cos(rad) * rTickOut, c.y + sin(rad) * rTickOut),
                        strokeWidth = 1.6.dp.toPx()
                    )
                }

                drawCircle(
                    color = activeColor.copy(alpha = 0.22f),
                    radius = baseR * 0.50f * env,
                    center = c
                )
                drawCircle(
                    color = activeColor.copy(alpha = 0.88f),
                    radius = baseR * 0.50f,
                    center = c,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }

            Icon(
                imageVector = centerIcon,
                contentDescription = state.label,
                tint = activeColor,
                modifier = Modifier.size(size * 0.24f)
            )
        }
        if (showLabel) {
            Text(
                text = "CORE // ${state.label}",
                style = MaterialTheme.typography.labelSmall,
                color = activeColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
