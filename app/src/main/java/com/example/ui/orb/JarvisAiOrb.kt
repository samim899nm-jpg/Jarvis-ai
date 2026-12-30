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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import kotlin.math.sqrt

/**
 * Modern 3D Holographic Mesh ("জালি জালি ইফেক্ট") AI Orb for JARVIS.
 *
 * Features:
 * - True 3D-projected rotating latitude & longitude wireframe lattice
 * - Depth-shaded back/front hemispheres for authentic volumetric depth
 * - Glowing lattice intersection nodes & geodesic shimmer reactive to live voice audio
 * - Dual tilted orbital energy arcs & subtle glass specular rim
 * - Lightweight Lite-mode density for smooth low-end performance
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
    val highlightColor by animateColorAsState(
        targetValue = when (state) {
            AiOrbState.ERROR -> Color(0xFFFFD6A5)
            AiOrbState.LISTENING -> Color(0xFFE0F7FF)
            else -> Color.White
        },
        animationSpec = tween(380),
        label = "orbHighlight"
    )

    val liveAudio by animateFloatAsState(
        targetValue = when (state) {
            AiOrbState.LISTENING, AiOrbState.SPEAKING -> audioLevel.coerceIn(0f, 1f)
            AiOrbState.THINKING, AiOrbState.CONNECTING -> 0.28f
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
                    AiOrbState.THINKING -> 3400
                    AiOrbState.CONNECTING -> 2800
                    AiOrbState.SPEAKING -> 4200
                    AiOrbState.LISTENING -> 5000
                    else -> 8800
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

    val isLiteQuality = quality == AnimationQuality.LOW
    val interactionSource = remember { MutableInteractionSource() }
    val sphereClip = remember { Path() }
    val ringPath = remember { Path() }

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
            val isMini = minDim < 96f

            val reactiveScale = 1f + liveAudio * 0.085f + (breath - 0.5f) * 0.025f
            val coreRadius = minDim * (if (isMini) 0.40f else 0.34f) * reactiveScale

            // 1. Soft atmospheric ambient glow halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.26f + liveAudio * 0.20f),
                        secondaryColor.copy(alpha = 0.11f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.50f
                ),
                center = center,
                radius = minDim * 0.50f
            )

            // 2. Dual tilted 3D holographic orbital rings (drawn behind sphere when mini is false)
            if (!isMini) {
                drawTiltedOrbitArc(
                    center = center,
                    rx = coreRadius * 1.24f,
                    ry = coreRadius * 0.42f,
                    tiltRad = -0.44f,
                    phase = phaseCycle * (if (state == AiOrbState.CONNECTING) 1.8f else 1f),
                    color = primaryColor.copy(alpha = 0.46f + liveAudio * 0.30f),
                    strokeWidth = (minDim * 0.009f).coerceAtLeast(1.1f),
                    arcSegments = if (isLiteQuality) 28 else 48,
                    sweepRadians = if (state == AiOrbState.THINKING || state == AiOrbState.CONNECTING) 4.2f else (2.0 * PI).toFloat()
                )
                if (!isLiteQuality) {
                    drawTiltedOrbitArc(
                        center = center,
                        rx = coreRadius * 1.18f,
                        ry = coreRadius * 0.34f,
                        tiltRad = 0.58f,
                        phase = -phaseCycle * 1.25f + 1.2f,
                        color = secondaryColor.copy(alpha = 0.38f + liveAudio * 0.25f),
                        strokeWidth = (minDim * 0.007f).coerceAtLeast(1.0f),
                        arcSegments = 44,
                        sweepRadians = if (state == AiOrbState.THINKING || state == AiOrbState.CONNECTING) 3.4f else 5.2f
                    )
                }
            }

            // 3. Audio-reactive outer waveform resonance ring
            if (state == AiOrbState.LISTENING || state == AiOrbState.SPEAKING) {
                val ringRadius = coreRadius * (1.13f + liveAudio * 0.16f)
                val segs = if (isLiteQuality || isMini) 24 else 52
                ringPath.reset()
                for (i in 0..segs) {
                    val angle = (i.toFloat() / segs) * (2.0 * PI).toFloat()
                    val harmonic = sin(angle * 5f + phaseCycle * 2.2f) * 0.042f * liveAudio +
                        cos(angle * 9f - phaseCycle * 3.1f) * 0.024f * liveAudio
                    val r = ringRadius * (1f + harmonic)
                    val px = center.x + cos(angle) * r
                    val py = center.y + sin(angle) * r
                    if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
                }
                drawPath(
                    path = ringPath,
                    color = primaryColor.copy(alpha = 0.45f + liveAudio * 0.38f),
                    style = Stroke(width = (minDim * 0.011f).coerceAtLeast(1.2f))
                )
            } else if (state == AiOrbState.ERROR) {
                drawCircle(
                    color = primaryColor.copy(alpha = 0.45f + breath * 0.28f),
                    radius = coreRadius * 1.15f,
                    center = center,
                    style = Stroke(width = (minDim * 0.013f).coerceAtLeast(1.2f))
                )
            }

            // 4. Clipped Holographic Sphere with 3D Lattice Mesh
            sphereClip.reset()
            sphereClip.addOval(
                Rect(
                    center.x - coreRadius,
                    center.y - coreRadius,
                    center.x + coreRadius,
                    center.y + coreRadius
                )
            )

            clipPath(sphereClip) {
                // Deep obsidian holographic interior
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0A1D24),
                            Color(0xFF050B10),
                            Color(0xFF020407)
                        ),
                        center = Offset(center.x - coreRadius * 0.18f, center.y - coreRadius * 0.20f),
                        radius = coreRadius * 1.15f
                    ),
                    center = center,
                    radius = coreRadius
                )

                val blend = if (isLiteQuality) BlendMode.SrcOver else BlendMode.Plus

                // Subtle internal nebula glow behind the mesh
                val nebula1 = Offset(
                    x = center.x + cos(phaseCycle) * coreRadius * 0.28f,
                    y = center.y + sin(phaseCycle * 1.1f) * coreRadius * 0.28f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = if (isLiteQuality) 0.42f else 0.56f),
                            primaryColor.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = nebula1,
                        radius = coreRadius * 0.88f
                    ),
                    center = nebula1,
                    radius = coreRadius * 0.88f,
                    blendMode = blend
                )
                if (!isLiteQuality) {
                    val nebula2 = Offset(
                        x = center.x + cos(-phaseCycle * 1.2f + 1.9f) * coreRadius * 0.30f,
                        y = center.y + sin(-phaseCycle * 0.85f + 1.0f) * coreRadius * 0.26f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                secondaryColor.copy(alpha = 0.48f),
                                secondaryColor.copy(alpha = 0.10f),
                                Color.Transparent
                            ),
                            center = nebula2,
                            radius = coreRadius * 0.80f
                        ),
                        center = nebula2,
                        radius = coreRadius * 0.80f,
                        blendMode = BlendMode.Plus
                    )
                }

                // 3D Wireframe Latitude / Longitude Mesh Parameters
                val latCount = when {
                    isMini -> 4
                    isLiteQuality -> 5
                    else -> 7
                }
                val lonCount = when {
                    isMini -> 6
                    isLiteQuality -> 8
                    else -> 12
                }
                val samples = when {
                    isMini -> 18
                    isLiteQuality -> 22
                    else -> 32
                }
                val rotY = phaseCycle
                val rotX = 0.38f + sin(phaseCycle * 0.5f) * 0.14f
                val cosX = cos(rotX)
                val sinX = sin(rotX)
                val lineStrokeThin = (minDim * (if (isMini) 0.014f else 0.0046f)).coerceAtLeast(0.7f)
                val lineStrokeFront = (minDim * (if (isMini) 0.020f else 0.0068f)).coerceAtLeast(0.9f)

                val rippleAmp = when (state) {
                    AiOrbState.LISTENING, AiOrbState.SPEAKING -> 0.055f * liveAudio + 0.012f
                    AiOrbState.THINKING, AiOrbState.CONNECTING -> 0.026f
                    else -> 0.008f
                }

                fun project3D(latRad: Float, lonRad: Float): ProjectedPoint {
                    val ripple = 1f + sin(latRad * 4f + phaseCycle * 2f) * cos(lonRad * 3f - phaseCycle) * rippleAmp
                    val r = coreRadius * 0.94f * ripple
                    val cosLat = cos(latRad)
                    val x0 = r * cosLat * sin(lonRad + rotY)
                    val y0 = r * sin(latRad)
                    val z0 = r * cosLat * cos(lonRad + rotY)
                    // Tilt around X axis for 3D globe feel
                    val y1 = y0 * cosX - z0 * sinX
                    val z1 = y0 * sinX + z0 * cosX
                    // Mild perspective factor
                    val pScale = 1f / (1f - (z1 / (coreRadius * 3.4f)))
                    return ProjectedPoint(
                        x = center.x + x0 * pScale,
                        y = center.y + y1 * pScale,
                        zNorm = (z1 / coreRadius).coerceIn(-1f, 1f)
                    )
                }

                // Draw Latitude Mesh Rings (parallels)
                for (li in 1..latCount) {
                    val frac = li.toFloat() / (latCount + 1)
                    val latRad = ((frac - 0.5f) * PI).toFloat()
                    var prev = project3D(latRad, 0f)
                    for (s in 1..samples) {
                        val lonRad = (s.toFloat() / samples) * (2.0 * PI).toFloat()
                        val curr = project3D(latRad, lonRad)
                        val zAvg = (prev.zNorm + curr.zNorm) * 0.5f
                        val isFront = zAvg >= 0f
                        val alpha = if (isFront) {
                            (0.32f + zAvg * 0.48f + liveAudio * 0.14f).coerceIn(0.1f, 0.95f)
                        } else {
                            (0.10f + (1f + zAvg) * 0.14f).coerceIn(0.05f, 0.28f)
                        }
                        drawLine(
                            color = (if (isFront) primaryColor else secondaryColor).copy(alpha = alpha),
                            start = Offset(prev.x, prev.y),
                            end = Offset(curr.x, curr.y),
                            strokeWidth = if (isFront) lineStrokeFront else lineStrokeThin,
                            cap = StrokeCap.Round
                        )
                        prev = curr
                    }
                }

                // Draw Longitude Mesh Meridians (vertical curved lattice lines)
                for (mi in 0 until lonCount) {
                    val lonRad = (mi.toFloat() / lonCount) * (2.0 * PI).toFloat()
                    var prev = project3D((-0.5f * PI).toFloat(), lonRad)
                    for (s in 1..samples) {
                        val latRad = ((s.toFloat() / samples) - 0.5f) * PI.toFloat()
                        val curr = project3D(latRad, lonRad)
                        val zAvg = (prev.zNorm + curr.zNorm) * 0.5f
                        val isFront = zAvg >= 0f
                        val alpha = if (isFront) {
                            (0.30f + zAvg * 0.46f + liveAudio * 0.14f).coerceIn(0.1f, 0.95f)
                        } else {
                            (0.09f + (1f + zAvg) * 0.13f).coerceIn(0.05f, 0.26f)
                        }
                        drawLine(
                            color = (if (isFront) secondaryColor else primaryColor).copy(alpha = alpha),
                            start = Offset(prev.x, prev.y),
                            end = Offset(curr.x, curr.y),
                            strokeWidth = if (isFront) lineStrokeFront else lineStrokeThin,
                            cap = StrokeCap.Round
                        )
                        prev = curr
                    }
                }

                // Geodesic cross-diagonal filaments for richer "জালি জালি" web depth
                if (!isLiteQuality && !isMini) {
                    val diagCount = 6
                    for (di in 0 until diagCount) {
                        val baseLon = (di.toFloat() / diagCount) * (2.0 * PI).toFloat()
                        var prev = project3D((-0.44f * PI).toFloat(), baseLon)
                        for (s in 1..18) {
                            val t = s.toFloat() / 18f
                            val latRad = ((t - 0.5f) * 0.88f * PI).toFloat()
                            val lonRad = baseLon + t * (PI.toFloat() * 0.72f)
                            val curr = project3D(latRad, lonRad)
                            val zAvg = (prev.zNorm + curr.zNorm) * 0.5f
                            if (zAvg > -0.15f) {
                                val alpha = ((zAvg + 0.15f) * 0.34f + liveAudio * 0.08f).coerceIn(0.04f, 0.42f)
                                drawLine(
                                    color = highlightColor.copy(alpha = alpha),
                                    start = Offset(prev.x, prev.y),
                                    end = Offset(curr.x, curr.y),
                                    strokeWidth = (lineStrokeThin * 0.82f).coerceAtLeast(0.6f)
                                )
                            }
                            prev = curr
                        }
                    }
                }

                // Luminous intersection nodes on front hemisphere of the lattice
                if (!isMini) {
                    val nodeStepLat = if (isLiteQuality) 2 else 1
                    val nodeStepLon = if (isLiteQuality) 2 else 1
                    for (li in 1..latCount step nodeStepLat) {
                        val latRad = (((li.toFloat() / (latCount + 1)) - 0.5f) * PI).toFloat()
                        for (mi in 0 until lonCount step nodeStepLon) {
                            val lonRad = (mi.toFloat() / lonCount) * (2.0 * PI).toFloat()
                            val pt = project3D(latRad, lonRad)
                            if (pt.zNorm > 0.08f) {
                                val shimmer = 0.55f + 0.45f * sin(phaseCycle * 2.4f + li * 1.1f + mi * 0.9f)
                                val nodeAlpha = (pt.zNorm * (0.45f + 0.40f * shimmer) + liveAudio * 0.18f).coerceIn(0.15f, 1f)
                                val nodeR = minDim * (0.006f + pt.zNorm * 0.0055f + liveAudio * 0.003f)
                                drawCircle(
                                    color = primaryColor.copy(alpha = nodeAlpha * 0.55f),
                                    radius = nodeR * 1.9f,
                                    center = Offset(pt.x, pt.y),
                                    blendMode = blend
                                )
                                drawCircle(
                                    color = highlightColor.copy(alpha = nodeAlpha),
                                    radius = nodeR,
                                    center = Offset(pt.x, pt.y)
                                )
                            }
                        }
                    }
                }

                // Central radiant energy core
                val coreGlowRadius = coreRadius * (0.36f + liveAudio * 0.24f + breath * 0.08f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            highlightColor.copy(alpha = 0.55f + liveAudio * 0.30f),
                            primaryColor.copy(alpha = 0.36f + liveAudio * 0.18f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = coreGlowRadius
                    ),
                    center = center,
                    radius = coreGlowRadius,
                    blendMode = blend
                )

                // Top-left specular glass reflection
                if (!isLiteQuality) {
                    val specCenter = Offset(center.x - coreRadius * 0.34f, center.y - coreRadius * 0.36f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.30f),
                                Color.Transparent
                            ),
                            center = specCenter,
                            radius = coreRadius * 0.40f
                        ),
                        center = specCenter,
                        radius = coreRadius * 0.40f
                    )
                }
            }

            // 5. Crisp holographic sphere edge rim
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        highlightColor.copy(alpha = 0.52f),
                        primaryColor.copy(alpha = 0.78f),
                        secondaryColor.copy(alpha = 0.58f)
                    ),
                    start = Offset(center.x - coreRadius, center.y - coreRadius),
                    end = Offset(center.x + coreRadius, center.y + coreRadius)
                ),
                radius = coreRadius,
                center = center,
                style = Stroke(width = (minDim * 0.011f).coerceAtLeast(1.1f))
            )

            // Subtle orbiting light bead on outer ring (for large/medium orbs)
            if (!isMini && !isLiteQuality) {
                val beadAngle = phaseCycle * 1.4f
                val bx = center.x + cos(beadAngle) * coreRadius * 1.24f
                val by = center.y + sin(beadAngle) * coreRadius * 0.42f
                val tilt = -0.44f
                val rbx = center.x + (bx - center.x) * cos(tilt) - (by - center.y) * sin(tilt)
                val rby = center.y + (bx - center.x) * sin(tilt) + (by - center.y) * cos(tilt)
                val beadR = sqrt(minDim) * 0.32f
                drawCircle(
                    color = secondaryColor.copy(alpha = 0.55f),
                    radius = beadR * 1.8f,
                    center = Offset(rbx, rby),
                    blendMode = BlendMode.Plus
                )
                drawCircle(
                    color = Color.White,
                    radius = beadR,
                    center = Offset(rbx, rby)
                )
            }
        }
    }
}

private data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val zNorm: Float
)

private fun DrawScope.drawTiltedOrbitArc(
    center: Offset,
    rx: Float,
    ry: Float,
    tiltRad: Float,
    phase: Float,
    color: Color,
    strokeWidth: Float,
    arcSegments: Int,
    sweepRadians: Float
) {
    val cosT = cos(tiltRad)
    val sinT = sin(tiltRad)
    var prevX = 0f
    var prevY = 0f
    for (i in 0..arcSegments) {
        val t = i.toFloat() / arcSegments
        val a = phase + t * sweepRadians
        val lx = cos(a) * rx
        val ly = sin(a) * ry
        val px = center.x + lx * cosT - ly * sinT
        val py = center.y + lx * sinT + ly * cosT
        if (i > 0) {
            val depthAlpha = (0.45f + 0.55f * ((sin(a) + 1f) * 0.5f)).coerceIn(0.2f, 1f)
            drawLine(
                color = color.copy(alpha = (color.alpha * depthAlpha).coerceIn(0.05f, 0.95f)),
                start = Offset(prevX, prevY),
                end = Offset(px, py),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        prevX = px
        prevY = py
    }
}
