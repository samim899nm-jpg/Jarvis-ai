package com.example.ui.orb

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AiOrbState
import com.example.model.AnimationQuality
import com.example.ui.theme.LocalJarvisPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flagship circular animated AI Orb for JARVIS V3.0.
 *
 * States:
 * - IDLE: slow organic breathing and subtle internal color flow
 * - LISTENING: responsive expansion + outer audio-reactive ring driven by live mic RMS
 * - THINKING: brisk counter-rotating plasma lobes & glowing harmonic nodes
 * - SPEAKING: lively waveform ring + core pulse driven directly by real TTS PCM amplitude
 * - ERROR: calm amber/coral alert ring
 * - CONNECTING: sweeping dual orbital arcs
 */
@Composable
fun JarvisAiOrb(
    state: AiOrbState,
    audioLevel: Float,
    quality: AnimationQuality = AnimationQuality.BALANCED,
    size: Dp = 196.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current

    val primaryColor by animateColorAsState(
        targetValue = when (state) {
            AiOrbState.IDLE -> palette.accent
            AiOrbState.LISTENING -> palette.accentCyan
            AiOrbState.THINKING -> palette.accentSoft
            AiOrbState.SPEAKING -> palette.accent
            AiOrbState.ERROR -> palette.warning
            AiOrbState.CONNECTING -> palette.accentCyan
        },
        animationSpec = tween(420),
        label = "orbPrimary"
    )
    val secondaryColor by animateColorAsState(
        targetValue = when (state) {
            AiOrbState.IDLE -> palette.accentCyan
            AiOrbState.LISTENING -> palette.accentSoft
            AiOrbState.THINKING -> palette.accentCyan
            AiOrbState.SPEAKING -> Color(0xFF6EE7B7)
            AiOrbState.ERROR -> palette.danger
            AiOrbState.CONNECTING -> palette.accent
        },
        animationSpec = tween(420),
        label = "orbSecondary"
    )

    val liveAudio by animateFloatAsState(
        targetValue = when (state) {
            AiOrbState.LISTENING, AiOrbState.SPEAKING -> audioLevel.coerceIn(0f, 1f)
            AiOrbState.THINKING, AiOrbState.CONNECTING -> 0.22f
            else -> 0f
        },
        animationSpec = tween(75),
        label = "orbLiveAudio"
    )

    val infinite = rememberInfiniteTransition(label = "jarvisOrbLoop")
    val phaseCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    AiOrbState.THINKING -> 2600
                    AiOrbState.CONNECTING -> 2200
                    AiOrbState.SPEAKING -> 3200
                    AiOrbState.LISTENING -> 3800
                    else -> 6400
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "phaseCycle"
    )
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    val particleCount = remember(quality) { quality.particleCount }
    val isLiteQuality = quality == AnimationQuality.LOW
    val interactionSource = remember { MutableInteractionSource() }
    val ringPath = remember { Path() }
    val sphereClip = remember { Path() }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .semantics { contentDescription = "JARVIS AI Orb, state ${state.label}" }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = this.size.minDimension
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            val reactiveScale = 1f + liveAudio * 0.09f + (breath - 0.5f) * 0.028f
            val coreRadius = minDim * 0.34f * reactiveScale

            // 1. Soft atmospheric ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.28f + liveAudio * 0.18f),
                        secondaryColor.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.5f
                ),
                center = center,
                radius = minDim * 0.5f
            )

            // 2. Audio-reactive outer resonance ring
            if (state == AiOrbState.LISTENING || state == AiOrbState.SPEAKING) {
                val ringRadius = coreRadius * (1.16f + liveAudio * 0.18f)
                val segs = if (isLiteQuality) 20 else 48
                ringPath.reset()
                for (i in 0..segs) {
                    val angle = (i.toFloat() / segs) * (2.0 * PI).toFloat()
                    val harmonic = sin(angle * 4f + phaseCycle * 2f) * 0.045f * liveAudio +
                        cos(angle * 7f - phaseCycle * 3f) * 0.028f * liveAudio
                    val r = ringRadius * (1f + harmonic)
                    val px = center.x + cos(angle) * r
                    val py = center.y + sin(angle) * r
                    if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
                }
                drawPath(
                    path = ringPath,
                    color = primaryColor.copy(alpha = 0.48f + liveAudio * 0.36f),
                    style = Stroke(width = minDim * 0.012f)
                )
            } else if (state == AiOrbState.CONNECTING || state == AiOrbState.THINKING) {
                val arcRadius = coreRadius * 1.19f
                val startDeg = Math.toDegrees(phaseCycle.toDouble()).toFloat()
                drawArc(
                    color = primaryColor.copy(alpha = 0.72f),
                    startAngle = startDeg,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = minDim * 0.014f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = secondaryColor.copy(alpha = 0.58f),
                    startAngle = startDeg + 180f,
                    sweepAngle = 85f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = minDim * 0.011f, cap = StrokeCap.Round)
                )
            } else if (state == AiOrbState.ERROR) {
                drawCircle(
                    color = primaryColor.copy(alpha = 0.45f + breath * 0.25f),
                    radius = coreRadius * 1.18f,
                    center = center,
                    style = Stroke(width = minDim * 0.013f)
                )
            }

            // 3. Clipped spherical plasma core
            sphereClip.reset()
            sphereClip.addOval(
                androidx.compose.ui.geometry.Rect(
                    center.x - coreRadius,
                    center.y - coreRadius,
                    center.x + coreRadius,
                    center.y + coreRadius
                )
            )

            clipPath(sphereClip) {
                // Deep spherical base gradient
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0B1917),
                            Color(0xFF060C0E),
                            Color(0xFF030507)
                        ),
                        center = center,
                        radius = coreRadius
                    ),
                    center = center,
                    radius = coreRadius
                )

                val lobeBlend = if (isLiteQuality) BlendMode.SrcOver else BlendMode.Plus

                // Moving internal plasma lobe 1
                val lobe1Center = Offset(
                    x = center.x + cos(phaseCycle) * coreRadius * 0.34f,
                    y = center.y + sin(phaseCycle * 1.2f) * coreRadius * 0.34f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = if (isLiteQuality) 0.72f else 0.85f),
                            primaryColor.copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = lobe1Center,
                        radius = coreRadius * 0.92f
                    ),
                    center = lobe1Center,
                    radius = coreRadius * 0.92f,
                    blendMode = lobeBlend
                )

                // Counter-rotating plasma lobe 2 (skipped in Lite mode for low-end GPUs)
                if (!isLiteQuality) {
                    val lobe2Center = Offset(
                        x = center.x + cos(-phaseCycle * 1.3f + 1.8f) * coreRadius * 0.38f,
                        y = center.y + sin(-phaseCycle * 0.9f + 1.1f) * coreRadius * 0.32f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                secondaryColor.copy(alpha = 0.78f),
                                secondaryColor.copy(alpha = 0.20f),
                                Color.Transparent
                            ),
                            center = lobe2Center,
                            radius = coreRadius * 0.86f
                        ),
                        center = lobe2Center,
                        radius = coreRadius * 0.86f,
                        blendMode = BlendMode.Plus
                    )
                }

                // Inner luminous core flare proportional to voice activity
                val coreGlowRadius = coreRadius * (0.45f + liveAudio * 0.28f + breath * 0.08f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.26f + liveAudio * 0.32f),
                            primaryColor.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = coreGlowRadius
                    ),
                    center = center,
                    radius = coreGlowRadius,
                    blendMode = lobeBlend
                )

                // Specular glass highlight at top-left (skipped in Lite mode)
                if (!isLiteQuality) {
                    val specCenter = Offset(center.x - coreRadius * 0.32f, center.y - coreRadius * 0.34f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.36f),
                                Color.Transparent
                            ),
                            center = specCenter,
                            radius = coreRadius * 0.42f
                        ),
                        center = specCenter,
                        radius = coreRadius * 0.42f
                    )
                }

                // Dynamic light particles inside sphere
                for (i in 0 until particleCount) {
                    val speedMul = if (state == AiOrbState.THINKING) 1.6f else 1.0f
                    val theta = phaseCycle * speedMul + i * ((2.0 * PI) / particleCount).toFloat()
                    val radialFraction = 0.28f + 0.54f * ((i * 37 % 10) / 10f)
                    val px = center.x + cos(theta * (if (i % 2 == 0) 1f else -0.8f)) * coreRadius * radialFraction
                    val py = center.y + sin(theta * 1.15f + i) * coreRadius * radialFraction
                    val pRadius = minDim * (0.006f + (i % 3) * 0.0025f) * (1f + liveAudio * 0.5f)
                    drawCircle(
                        color = (if (i % 2 == 0) Color.White else secondaryColor).copy(alpha = 0.48f),
                        radius = pRadius,
                        center = Offset(px, py)
                    )
                }
            }

            // 4. Soft luminous spherical edge rim
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.40f),
                        primaryColor.copy(alpha = 0.65f),
                        secondaryColor.copy(alpha = 0.45f)
                    ),
                    start = Offset(center.x - coreRadius, center.y - coreRadius),
                    end = Offset(center.x + coreRadius, center.y + coreRadius)
                ),
                radius = coreRadius,
                center = center,
                style = Stroke(width = minDim * 0.012f)
            )
        }
    }
}
