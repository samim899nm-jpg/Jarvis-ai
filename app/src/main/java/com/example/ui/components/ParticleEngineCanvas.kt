package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.ui.theme.JarvisThemeSpec
import com.example.ui.theme.LocalJarvisTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class ParticleQualityTier(val label: String, val maxParticles: Int, val targetFpsMs: Long) {
    LOW("Low (2GB RAM Safe)", 18, 34L),
    MEDIUM("Medium (Balanced)", 34, 20L),
    HIGH("High (Ultra Glow)", 56, 16L)
}

enum class ParticlePreset(val id: String, val label: String, val group: String) {
    STAR_FIELD("STAR_FIELD", "Floating Star Field", "Cosmic"),
    NEURAL_WEB("NEURAL_WEB", "Connected Neural Web", "Cyber"),
    ENERGY_ORBS("ENERGY_ORBS", "Glowing Energy Orbs", "Energy"),
    MATRIX_RAIN("MATRIX_RAIN", "Matrix Digital Rain", "Cyber"),
    RADAR_WAVES("RADAR_WAVES", "Concentric Radar Waves", "HUD"),
    ORBITING_RINGS("ORBITING_RINGS", "Orbital Gyroscope Rings", "HUD"),
    CYBER_FIREFLIES("CYBER_FIREFLIES", "Cyber Fireflies", "Ambient"),
    HOLO_HEX_GRID("HOLO_HEX_GRID", "Holographic Hex Grid", "HUD"),
    PLASMA_SPARKS("PLASMA_SPARKS", "Rising Plasma Sparks", "Energy"),
    AURORA_RIBBONS("AURORA_RIBBONS", "Aurora Wave Ribbons", "Cosmic"),
    BINARY_STREAMS("BINARY_STREAMS", "Quantum Bit Streams", "Cyber"),
    ARC_REACTOR_EMBERS("ARC_REACTOR_EMBERS", "Arc Reactor Embers", "Energy"),
    CONSTELLATION_MESH("CONSTELLATION_MESH", "Constellation Mesh", "Cosmic"),
    SONIC_RIPPLES("SONIC_RIPPLES", "Audio-Reactive Ripples", "Audio"),
    WARP_TUNNEL("WARP_TUNNEL", "Hyperspace Warp Streaks", "Cosmic"),
    QUANTUM_DUST("QUANTUM_DUST", "Quantum Drift Dust", "Ambient"),
    CIRCUIT_TRACES("CIRCUIT_TRACES", "Animated Circuit Pulses", "Cyber"),
    PRISM_SHARDS("PRISM_SHARDS", "Floating Prism Shards", "Geometric"),
    CYBER_SNOW("CYBER_SNOW", "Cryo Snow Drift", "Ambient"),
    SOLAR_FLARE_ARCS("SOLAR_FLARE_ARCS", "Solar Corona Arcs", "Energy"),
    DIAMOND_LATTICE("DIAMOND_LATTICE", "Diamond Grid Shimmer", "Geometric"),
    VORTEX_SPIRAL("VORTEX_SPIRAL", "Galactic Vortex Spiral", "Cosmic"),
    LASER_SCAN_LINES("LASER_SCAN_LINES", "Precision Scan Lines", "HUD"),
    HEARTBEAT_PULSE("HEARTBEAT_PULSE", "Telemetry Pulse Waves", "Audio"),
    NANOBOT_SWARM("NANOBOT_SWARM", "Cohesive Nanobot Swarm", "Cyber"),
    METEOR_SHOWER("METEOR_SHOWER", "Diagonal Meteor Streaks", "Cosmic"),
    MAGNETIC_FLUX("MAGNETIC_FLUX", "Magnetic Field Curves", "Energy"),
    SHIELD_HEXAGONS("SHIELD_HEXAGONS", "Reactive Shield Cells", "HUD"),
    NEON_BOKEH("NEON_BOKEH", "Soft Neon Bokeh", "Ambient"),
    DATA_PILLARS("DATA_PILLARS", "Audio Equalizer Pillars", "Audio"),
    COMET_ORBITS("COMET_ORBITS", "Twin Comet Orbits", "Cosmic"),
    INFINITY_GALAXY("INFINITY_GALAXY", "Infinity Spiral Galaxy", "Cosmic");

    companion object {
        fun fromId(id: String): ParticlePreset =
            entries.firstOrNull { it.id == id } ?: NEURAL_WEB
    }
}

private data class SeedNode(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val phase: Float
)

@Composable
fun ParticleEngineCanvas(
    preset: ParticlePreset,
    modifier: Modifier = Modifier,
    theme: JarvisThemeSpec = LocalJarvisTheme.current,
    enabled: Boolean = true,
    quality: ParticleQualityTier = ParticleQualityTier.MEDIUM,
    densityScale: Float = 1f,
    speedScale: Float = 1f,
    audioLevel: Float = 0f
) {
    var timeSec by remember { mutableFloatStateOf(0f) }
    var isLifecycleActive by remember { androidx.compose.runtime.mutableStateOf(true) }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { isLifecycleActive = false }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isLifecycleActive = true }

    val seeds = remember(quality.maxParticles) {
        List(quality.maxParticles) { i ->
            val f1 = fract(sin((i + 1) * 12.9898f) * 43758.547f)
            val f2 = fract(sin((i + 1) * 78.233f) * 23421.631f)
            val f3 = fract(sin((i + 1) * 39.425f) * 19283.412f)
            val f4 = fract(sin((i + 1) * 91.113f) * 51234.197f)
            SeedNode(
                x = f1,
                y = f2,
                vx = (f3 - 0.5f) * 0.14f,
                vy = (f4 - 0.5f) * 0.14f,
                radius = 1.6f + f3 * 4.2f,
                phase = f4 * 6.283185f
            )
        }
    }

    LaunchedEffect(enabled, isLifecycleActive, speedScale, theme.animationSpeed, quality) {
        if (!enabled || !isLifecycleActive) return@LaunchedEffect
        var lastNanos = 0L
        var accMs = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val deltaMs = (frameNanos - lastNanos) / 1_000_000L
                    accMs += deltaMs
                    if (accMs >= quality.targetFpsMs) {
                        val dt = (accMs / 1000f).coerceAtMost(0.08f)
                        timeSec += dt * speedScale * theme.animationSpeed * (1f + audioLevel * 0.65f)
                        accMs = 0L
                    }
                }
                lastNanos = frameNanos
            }
        }
    }

    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(theme.bgTop, theme.bgBottom, theme.bgTop)
            )
        )
        if (!enabled) return@Canvas

        val count = ((seeds.size * densityScale).toInt()).coerceIn(6, seeds.size)
        val t = timeSec
        val boost = 1f + audioLevel * 0.6f
        val glow = theme.glowStrength.coerceIn(0.2f, 1.2f)

        when (preset) {
            ParticlePreset.NEURAL_WEB,
            ParticlePreset.CONSTELLATION_MESH,
            ParticlePreset.NANOBOT_SWARM -> {
                drawNetworkParticles(seeds, count, t, boost, theme, preset == ParticlePreset.NANOBOT_SWARM)
            }
            ParticlePreset.MATRIX_RAIN,
            ParticlePreset.BINARY_STREAMS -> {
                drawVerticalStreams(seeds, count, t, boost, theme, isMatrix = preset == ParticlePreset.MATRIX_RAIN)
            }
            ParticlePreset.RADAR_WAVES,
            ParticlePreset.SONIC_RIPPLES,
            ParticlePreset.ORBITING_RINGS -> {
                drawRadarAndOrbits(t, boost, glow, theme, preset)
            }
            ParticlePreset.AURORA_RIBBONS,
            ParticlePreset.HEARTBEAT_PULSE,
            ParticlePreset.MAGNETIC_FLUX -> {
                drawWaveRibbons(t, boost, theme, preset)
            }
            ParticlePreset.HOLO_HEX_GRID,
            ParticlePreset.DIAMOND_LATTICE,
            ParticlePreset.SHIELD_HEXAGONS -> {
                drawGeometricGrid(t, boost, theme, preset)
            }
            ParticlePreset.WARP_TUNNEL,
            ParticlePreset.METEOR_SHOWER -> {
                drawStreaks(seeds, count, t, boost, theme, isWarp = preset == ParticlePreset.WARP_TUNNEL)
            }
            ParticlePreset.VORTEX_SPIRAL,
            ParticlePreset.INFINITY_GALAXY,
            ParticlePreset.COMET_ORBITS -> {
                drawSpirals(seeds, count, t, boost, theme, preset)
            }
            ParticlePreset.DATA_PILLARS,
            ParticlePreset.LASER_SCAN_LINES -> {
                drawBarsAndScans(count, t, boost, theme, isBars = preset == ParticlePreset.DATA_PILLARS)
            }
            ParticlePreset.SOLAR_FLARE_ARCS,
            ParticlePreset.CIRCUIT_TRACES -> {
                drawArcsAndCircuits(seeds, count, t, boost, theme, isArcs = preset == ParticlePreset.SOLAR_FLARE_ARCS)
            }
            else -> {
                drawFloatingParticles(seeds, count, t, boost, glow, theme, preset)
            }
        }
    }
}

private fun DrawScope.drawNetworkParticles(
    seeds: List<SeedNode>,
    count: Int,
    t: Float,
    boost: Float,
    theme: JarvisThemeSpec,
    swarm: Boolean
) {
    val maxDist = size.minDimension * 0.24f
    val pts = Array(count) { i ->
        val s = seeds[i]
        val px = if (swarm) {
            fract(s.x + sin(t * 0.7f + s.phase) * 0.08f + s.vx * t * 0.3f) * size.width
        } else {
            fract(s.x + s.vx * t) * size.width
        }
        val py = if (swarm) {
            fract(s.y + cos(t * 0.6f + s.phase) * 0.08f + s.vy * t * 0.3f) * size.height
        } else {
            fract(s.y + s.vy * t) * size.height
        }
        Offset(px, py)
    }
    for (i in 0 until count) {
        val a = pts[i]
        for (j in i + 1 until count) {
            val b = pts[j]
            val dx = a.x - b.x
            val dy = a.y - b.y
            val dist = sqrt(dx * dx + dy * dy)
            if (dist < maxDist) {
                val alpha = (1f - dist / maxDist) * 0.34f * theme.glowStrength.coerceAtMost(1f)
                drawLine(
                    color = theme.primaryNeon.copy(alpha = alpha),
                    start = a,
                    end = b,
                    strokeWidth = 1.2f
                )
            }
        }
        val c = if (i % 3 == 0) theme.secondaryNeon else theme.primaryNeon
        drawCircle(c.copy(alpha = 0.22f), radius = seeds[i].radius * 2.4f * boost, center = a)
        drawCircle(c.copy(alpha = 0.85f), radius = seeds[i].radius * 0.85f, center = a)
    }
}

private fun DrawScope.drawFloatingParticles(
    seeds: List<SeedNode>,
    count: Int,
    t: Float,
    boost: Float,
    glow: Float,
    theme: JarvisThemeSpec,
    preset: ParticlePreset
) {
    val rise = preset == ParticlePreset.PLASMA_SPARKS || preset == ParticlePreset.ARC_REACTOR_EMBERS
    val fall = preset == ParticlePreset.CYBER_SNOW
    val bigBokeh = preset == ParticlePreset.ENERGY_ORBS || preset == ParticlePreset.NEON_BOKEH
    for (i in 0 until count) {
        val s = seeds[i]
        val x = fract(s.x + s.vx * t * 0.5f + sin(t + s.phase) * 0.02f) * size.width
        val y = when {
            rise -> fract(s.y - t * (0.06f + s.radius * 0.01f)) * size.height
            fall -> fract(s.y + t * (0.04f + s.radius * 0.008f)) * size.height
            else -> fract(s.y + s.vy * t * 0.5f + cos(t * 0.8f + s.phase) * 0.02f) * size.height
        }
        val c = when (i % 3) {
            0 -> theme.primaryNeon
            1 -> theme.secondaryNeon
            else -> theme.tertiaryNeon
        }
        val twinkle = 0.45f + 0.55f * abs(sin(t * 1.4f + s.phase))
        val r = s.radius * (if (bigBokeh) 4.2f else 1.2f) * boost
        if (preset == ParticlePreset.PRISM_SHARDS) {
            val path = Path().apply {
                moveTo(x, y - r * 2f)
                lineTo(x + r * 1.6f, y)
                lineTo(x, y + r * 2f)
                lineTo(x - r * 1.6f, y)
                close()
            }
            drawPath(path, c.copy(alpha = 0.25f * twinkle), style = Stroke(width = 1.6f))
        } else {
            drawCircle(c.copy(alpha = 0.14f * glow * twinkle), radius = r * 2.2f, center = Offset(x, y))
            drawCircle(c.copy(alpha = 0.72f * twinkle), radius = r * 0.55f, center = Offset(x, y))
        }
    }
}

private fun DrawScope.drawVerticalStreams(
    seeds: List<SeedNode>,
    count: Int,
    t: Float,
    boost: Float,
    theme: JarvisThemeSpec,
    isMatrix: Boolean
) {
    val cols = count.coerceAtLeast(10)
    for (i in 0 until cols) {
        val s = seeds[i % seeds.size]
        val x = ((i + 0.5f) / cols) * size.width
        val speed = 0.14f + (i % 5) * 0.03f
        val headY = fract(s.y + t * speed * boost) * size.height
        val len = size.height * (if (isMatrix) 0.16f else 0.11f)
        val color = if (i % 4 == 0) theme.secondaryNeon else theme.primaryNeon
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, color.copy(alpha = 0.75f)),
                startY = headY - len,
                endY = headY
            ),
            start = Offset(x, headY - len),
            end = Offset(x, headY),
            strokeWidth = if (isMatrix) 3.dp.toPx() else 2.dp.toPx()
        )
        drawCircle(color.copy(alpha = 0.9f), radius = 2.5.dp.toPx(), center = Offset(x, headY))
    }
}

private fun DrawScope.drawRadarAndOrbits(
    t: Float,
    boost: Float,
    glow: Float,
    theme: JarvisThemeSpec,
    preset: ParticlePreset
) {
    val center = Offset(size.width * 0.5f, size.height * 0.42f)
    val maxR = size.minDimension * 0.55f
    val rings = 5
    for (i in 0 until rings) {
        val progress = fract((t * 0.22f) + i / rings.toFloat())
        val radius = maxR * progress * (0.85f + boost * 0.15f)
        val alpha = (1f - progress) * 0.35f * glow.coerceAtMost(1f)
        val color = if (i % 2 == 0) theme.primaryNeon else theme.secondaryNeon
        if (preset == ParticlePreset.ORBITING_RINGS) {
            drawArc(
                color = color.copy(alpha = 0.28f),
                startAngle = (t * 36f * (if (i % 2 == 0) 1 else -1) + i * 50f),
                sweepAngle = 210f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = 2.dp.toPx())
            )
        } else {
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = radius,
                center = center,
                style = Stroke(width = 1.8.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawWaveRibbons(
    t: Float,
    boost: Float,
    theme: JarvisThemeSpec,
    preset: ParticlePreset
) {
    val lines = if (preset == ParticlePreset.AURORA_RIBBONS) 4 else 3
    val steps = 32
    for (l in 0 until lines) {
        val path = Path()
        val baseY = size.height * (0.28f + l * 0.16f)
        val amp = size.height * 0.06f * boost
        for (s in 0..steps) {
            val u = s / steps.toFloat()
            val x = u * size.width
            val y = baseY + sin(u * 6.28f + t * (0.9f + l * 0.25f) + l) * amp +
                cos(u * 12.56f - t * 0.6f) * (amp * 0.35f)
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val color = when (l % 3) {
            0 -> theme.primaryNeon
            1 -> theme.secondaryNeon
            else -> theme.tertiaryNeon
        }
        drawPath(
            path = path,
            color = color.copy(alpha = 0.26f),
            style = Stroke(width = if (preset == ParticlePreset.AURORA_RIBBONS) 14.dp.toPx() else 2.2.dp.toPx())
        )
    }
}

private fun DrawScope.drawGeometricGrid(
    t: Float,
    boost: Float,
    theme: JarvisThemeSpec,
    preset: ParticlePreset
) {
    val step = 52.dp.toPx()
    val cols = (size.width / step).toInt() + 1
    val rows = (size.height / step).toInt() + 1
    for (r in 0..rows) {
        for (c in 0..cols) {
            if ((r + c) % 2 != 0 && preset == ParticlePreset.SHIELD_HEXAGONS) continue
            val cx = c * step + if (r % 2 == 1) step * 0.5f else 0f
            val cy = r * step
            val wave = 0.12f + 0.22f * abs(sin(t * 1.1f + (c + r) * 0.35f)) * boost
            val color = if ((c + r) % 2 == 0) theme.primaryNeon else theme.secondaryNeon
            val rad = step * 0.28f
            if (preset == ParticlePreset.DIAMOND_LATTICE) {
                val p = Path().apply {
                    moveTo(cx, cy - rad)
                    lineTo(cx + rad, cy)
                    lineTo(cx, cy + rad)
                    lineTo(cx - rad, cy)
                    close()
                }
                drawPath(p, color.copy(alpha = wave.coerceAtMost(0.42f)), style = Stroke(width = 1.dp.toPx()))
            } else {
                drawCircle(color.copy(alpha = wave.coerceAtMost(0.35f)), radius = rad * 0.85f, center = Offset(cx, cy), style = Stroke(1f))
            }
        }
    }
}

private fun DrawScope.drawStreaks(
    seeds: List<SeedNode>,
    count: Int,
    t: Float,
    boost: Float,
    theme: JarvisThemeSpec,
    isWarp: Boolean
) {
    val center = Offset(size.width * 0.5f, size.height * 0.45f)
    for (i in 0 until count) {
        val s = seeds[i]
        val prog = fract(s.phase / 6.28f + t * 0.35f * boost)
        val c = if (i % 2 == 0) theme.primaryNeon else theme.secondaryNeon
        if (isWarp) {
            val angle = s.phase
            val r0 = prog * size.maxDimension * 0.55f
            val r1 = (prog + 0.08f) * size.maxDimension * 0.62f
            drawLine(
                color = c.copy(alpha = (1f - prog) * 0.65f),
                start = Offset(center.x + cos(angle) * r0, center.y + sin(angle) * r0),
                end = Offset(center.x + cos(angle) * r1, center.y + sin(angle) * r1),
                strokeWidth = 2.dp.toPx()
            )
        } else {
            val sx = fract(s.x + t * 0.25f) * size.width
            val sy = fract(s.y + t * 0.32f) * size.height
            drawLine(
                color = c.copy(alpha = 0.5f),
                start = Offset(sx, sy),
                end = Offset(sx - 26.dp.toPx(), sy - 34.dp.toPx()),
                strokeWidth = 1.8.dp.toPx()
            )
        }
    }
}

private fun DrawScope.drawSpirals(
    seeds: List<SeedNode>,
    count: Int,
    t: Float,
    boost: Float,
    theme: JarvisThemeSpec,
    preset: ParticlePreset
) {
    val center = Offset(size.width * 0.5f, size.height * 0.44f)
    val maxR = size.minDimension * 0.48f
    for (i in 0 until count) {
        val frac = i / count.toFloat()
        val angle = frac * PI.toFloat() * 6f + t * (0.9f + (1f - frac) * 0.4f)
        val r = frac * maxR * (0.9f + 0.1f * sin(t + i)) * boost.coerceAtMost(1.3f)
        val x = center.x + cos(angle) * r
        val y = center.y + sin(angle) * r * if (preset == ParticlePreset.COMET_ORBITS) 0.65f else 1f
        val c = when (i % 3) {
            0 -> theme.primaryNeon
            1 -> theme.secondaryNeon
            else -> theme.tertiaryNeon
        }
        drawCircle(c.copy(alpha = 0.22f), radius = seeds[i].radius * 2.2f, center = Offset(x, y))
        drawCircle(c.copy(alpha = 0.82f), radius = seeds[i].radius * 0.8f, center = Offset(x, y))
    }
}

private fun DrawScope.drawBarsAndScans(
    count: Int,
    t: Float,
    boost: Float,
    theme: JarvisThemeSpec,
    isBars: Boolean
) {
    if (isBars) {
        val cols = count.coerceIn(12, 28)
        val barW = size.width / (cols * 1.6f)
        for (i in 0 until cols) {
            val h = size.height * (0.08f + 0.18f * abs(sin(t * 2.4f + i * 0.55f)) * boost)
            val x = (i + 0.3f) * (size.width / cols)
            val color = if (i % 2 == 0) theme.primaryNeon else theme.secondaryNeon
            drawRect(
                color = color.copy(alpha = 0.24f),
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h)
            )
        }
    } else {
        val y1 = fract(t * 0.18f) * size.height
        val y2 = fract(t * 0.18f + 0.5f) * size.height
        drawLine(theme.primaryNeon.copy(alpha = 0.35f), Offset(0f, y1), Offset(size.width, y1), 2.dp.toPx())
        drawLine(theme.secondaryNeon.copy(alpha = 0.25f), Offset(0f, y2), Offset(size.width, y2), 1.5.dp.toPx())
    }
}

private fun DrawScope.drawArcsAndCircuits(
    seeds: List<SeedNode>,
    count: Int,
    t: Float,
    boost: Float,
    theme: JarvisThemeSpec,
    isArcs: Boolean
) {
    val center = Offset(size.width * 0.5f, size.height * 0.42f)
    if (isArcs) {
        for (i in 0 until 6) {
            val r = size.minDimension * (0.18f + i * 0.06f) * boost.coerceAtMost(1.25f)
            drawArc(
                color = (if (i % 2 == 0) theme.primaryNeon else theme.tertiaryNeon).copy(alpha = 0.36f),
                startAngle = t * (40f + i * 12f),
                sweepAngle = 75f,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2, r * 2),
                style = Stroke(width = 2.5.dp.toPx())
            )
        }
    } else {
        for (i in 0 until (count / 2).coerceAtLeast(8)) {
            val s = seeds[i]
            val sx = s.x * size.width
            val sy = s.y * size.height
            val seg = 48.dp.toPx()
            val alpha = 0.18f + 0.28f * abs(sin(t * 1.5f + s.phase))
            val c = if (i % 2 == 0) theme.primaryNeon else theme.secondaryNeon
            drawLine(c.copy(alpha = alpha), Offset(sx, sy), Offset(sx + seg, sy), 1.5.dp.toPx())
            drawLine(c.copy(alpha = alpha), Offset(sx + seg, sy), Offset(sx + seg, sy + seg), 1.5.dp.toPx())
            drawCircle(c.copy(alpha = alpha * 1.6f), radius = 3.dp.toPx(), center = Offset(sx + seg, sy + seg))
        }
    }
}

private fun fract(x: Float): Float = x - kotlin.math.floor(x)
