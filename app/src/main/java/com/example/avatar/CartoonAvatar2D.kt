package com.example.avatar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarQualityMode
import com.example.model.AvatarState
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCrimson
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalJarvisTheme
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * 2D Animated Cartoon Female AI Avatar rendered in Jetpack Compose Canvas.
 * Replaces 3D GLB rendering with smooth cel-shaded anime/cartoon animation:
 * blinking eyes, iris gaze, dynamic eyebrows, real-time lip-sync mouth, breathing motion,
 * tap greeting wave/sparkle, and drag-parallax tilt.
 */
@Composable
fun CartoonAvatar2D(
    avatarState: AvatarState,
    lipSyncLevel: Float,
    appearance: AvatarAppearanceConfig,
    modifier: Modifier = Modifier,
    isFullscreen: Boolean = false,
    showControls: Boolean = true,
    onToggleFullscreen: (() -> Unit)? = null,
    onAvatarTapped: () -> Unit = {}
) {
    val theme = LocalJarvisTheme.current
    var dragTiltX by remember { mutableFloatStateOf(0f) }
    var dragTiltY by remember { mutableFloatStateOf(0f) }
    var blinkPhase by remember { mutableFloatStateOf(0f) }
    var tapBoost by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2800L + (0..1800).random())
            blinkPhase = 1f
            delay(135L)
            blinkPhase = 0f
        }
    }

    LaunchedEffect(tapBoost) {
        if (tapBoost) {
            delay(650L)
            tapBoost = false
        }
    }

    val blinkClose by animateFloatAsState(
        targetValue = blinkPhase,
        animationSpec = tween(durationMillis = 85),
        label = "cartoon_blink"
    )
    val mouthOpen by animateFloatAsState(
        targetValue = when (avatarState) {
            AvatarState.SPEAKING -> lipSyncLevel.coerceIn(0.15f, 1f)
            AvatarState.LISTENING -> 0.12f
            else -> 0.0f
        },
        animationSpec = tween(durationMillis = 70),
        label = "cartoon_mouth"
    )
    val smoothTiltX by animateFloatAsState(
        targetValue = dragTiltX,
        animationSpec = spring(stiffness = 220f),
        label = "tilt_x"
    )
    val smoothTiltY by animateFloatAsState(
        targetValue = dragTiltY,
        animationSpec = spring(stiffness = 220f),
        label = "tilt_y"
    )

    val transition = rememberInfiniteTransition(label = "cartoon_idle")
    val breath by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    val ringSpin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (avatarState) {
                    AvatarState.THINKING -> 4200
                    AvatarState.SPEAKING, AvatarState.LISTENING -> 5600
                    else -> 11000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "halo_spin"
    )
    val scanLine by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vision_scan"
    )

    val stateAccent by animateColorAsState(
        targetValue = when (avatarState) {
            AvatarState.LISTENING -> HudEmerald
            AvatarState.SPEAKING -> theme.primaryNeon
            AvatarState.THINKING -> theme.secondaryNeon
            AvatarState.VISION -> theme.tertiaryNeon
            AvatarState.CODING -> HudAmber
            AvatarState.SUCCESS -> HudEmerald
            AvatarState.ERROR -> HudCrimson
            AvatarState.OFFLINE -> Color(0xFF64748B)
            AvatarState.IDLE -> theme.primaryNeon
        },
        label = "avatar_accent"
    )

    val hairBase = Color(
        appearance.hairTint.rgb.first,
        appearance.hairTint.rgb.second,
        appearance.hairTint.rgb.third
    )
    val eyeGlow = Color(
        appearance.eyeColor.rgb.first,
        appearance.eyeColor.rgb.second,
        appearance.eyeColor.rgb.third
    )
    val outfitColor = Color(
        appearance.outfitStyle.tintRgb.first,
        appearance.outfitStyle.tintRgb.second,
        appearance.outfitStyle.tintRgb.third
    )

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        dragTiltX = 0f
                        dragTiltY = 0f
                    },
                    onDragCancel = {
                        dragTiltX = 0f
                        dragTiltY = 0f
                    }
                ) { change, dragAmount ->
                    change.consume()
                    dragTiltX = (dragTiltX + dragAmount.x * 0.08f).coerceIn(-18f, 18f)
                    dragTiltY = (dragTiltY + dragAmount.y * 0.08f).coerceIn(-14f, 14f)
                }
            }
            .clickable {
                tapBoost = true
                onAvatarTapped()
            }
            .testTag("cartoon_avatar_viewport")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f + smoothTiltX
            val baseCy = h * 0.48f + smoothTiltY + breath * (h * 0.015f)
            val s = minOf(w, h) * 0.40f

            // 1. Optional Holographic Aura Rings
            if (appearance.showBackdropAura) {
                val auraR = s * 1.38f * (1f + lipSyncLevel * 0.14f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            stateAccent.copy(alpha = (0.28f * appearance.hologramIntensity).coerceIn(0.05f, 0.45f)),
                            Color.Transparent
                        ),
                        center = Offset(cx, baseCy),
                        radius = auraR
                    ),
                    radius = auraR,
                    center = Offset(cx, baseCy)
                )
                if (appearance.qualityMode != AvatarQualityMode.LOW) {
                    rotate(ringSpin, pivot = Offset(cx, baseCy)) {
                        drawArc(
                            color = stateAccent.copy(alpha = 0.55f),
                            startAngle = 15f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(cx - s * 1.18f, baseCy - s * 1.18f),
                            size = Size(s * 2.36f, s * 2.36f),
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = theme.secondaryNeon.copy(alpha = 0.45f),
                            startAngle = 195f,
                            sweepAngle = 100f,
                            useCenter = false,
                            topLeft = Offset(cx - s * 1.18f, baseCy - s * 1.18f),
                            size = Size(s * 2.36f, s * 2.36f),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // 2. Back Cartoon Hair Silhouette
            val backHair = Path().apply {
                moveTo(cx - s * 0.62f, baseCy - s * 0.08f)
                cubicTo(
                    cx - s * 0.72f, baseCy - s * 0.85f,
                    cx + s * 0.72f, baseCy - s * 0.85f,
                    cx + s * 0.62f, baseCy - s * 0.08f
                )
                cubicTo(
                    cx + s * 0.78f, baseCy + s * 0.52f,
                    cx + s * 0.56f, baseCy + s * 0.85f,
                    cx + s * 0.42f, baseCy + s * 0.88f
                )
                lineTo(cx - s * 0.42f, baseCy + s * 0.88f)
                cubicTo(
                    cx - s * 0.56f, baseCy + s * 0.85f,
                    cx - s * 0.78f, baseCy + s * 0.52f,
                    cx - s * 0.62f, baseCy - s * 0.08f
                )
                close()
            }
            drawPath(
                path = backHair,
                brush = Brush.verticalGradient(
                    colors = listOf(hairBase, hairBase.copy(alpha = 0.85f))
                )
            )
            drawPath(
                path = backHair,
                color = stateAccent.copy(alpha = 0.35f),
                style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
            )

            // 3. Futuristic Cartoon Outfit & Shoulders
            val shoulders = Path().apply {
                moveTo(cx - s * 0.72f, baseCy + s * 1.05f)
                cubicTo(
                    cx - s * 0.64f, baseCy + s * 0.62f,
                    cx - s * 0.25f, baseCy + s * 0.54f,
                    cx, baseCy + s * 0.56f
                )
                cubicTo(
                    cx + s * 0.25f, baseCy + s * 0.54f,
                    cx + s * 0.64f, baseCy + s * 0.62f,
                    cx + s * 0.72f, baseCy + s * 1.05f
                )
                close()
            }
            drawPath(
                path = shoulders,
                brush = Brush.linearGradient(
                    colors = listOf(
                        outfitColor.copy(alpha = 0.92f),
                        Color(0xFF0A141E)
                    )
                )
            )
            drawPath(
                path = shoulders,
                color = stateAccent.copy(alpha = 0.8f),
                style = Stroke(width = 2.2.dp.toPx())
            )

            // Glowing Chest Core Emblem
            val coreCenter = Offset(cx, baseCy + s * 0.82f)
            drawCircle(
                color = stateAccent.copy(alpha = 0.28f),
                radius = s * 0.14f,
                center = coreCenter
            )
            drawCircle(
                color = stateAccent,
                radius = s * 0.085f,
                center = coreCenter,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = Color.White,
                radius = s * 0.04f,
                center = coreCenter
            )

            // 4. Neck & Cartoon Face
            drawRoundRect(
                color = Color(0xFFF3C6AD),
                topLeft = Offset(cx - s * 0.13f, baseCy + s * 0.38f),
                size = Size(s * 0.26f, s * 0.26f),
                cornerRadius = CornerRadius(s * 0.08f, s * 0.08f)
            )
            drawOval(
                color = Color(0x33B06B54),
                topLeft = Offset(cx - s * 0.12f, baseCy + s * 0.42f),
                size = Size(s * 0.24f, s * 0.09f)
            )

            val headShiftX = smoothTiltX * 0.25f
            val headCenter = Offset(cx + headShiftX, baseCy - s * 0.02f)

            // Face contour
            val facePath = Path().apply {
                moveTo(headCenter.x - s * 0.45f, headCenter.y - s * 0.18f)
                cubicTo(
                    headCenter.x - s * 0.45f, headCenter.y - s * 0.62f,
                    headCenter.x + s * 0.45f, headCenter.y - s * 0.62f,
                    headCenter.x + s * 0.45f, headCenter.y - s * 0.18f
                )
                cubicTo(
                    headCenter.x + s * 0.46f, headCenter.y + s * 0.28f,
                    headCenter.x + s * 0.18f, headCenter.y + s * 0.50f,
                    headCenter.x, headCenter.y + s * 0.52f
                )
                cubicTo(
                    headCenter.x - s * 0.18f, headCenter.y + s * 0.50f,
                    headCenter.x - s * 0.46f, headCenter.y + s * 0.28f,
                    headCenter.x - s * 0.45f, headCenter.y - s * 0.18f
                )
                close()
            }
            drawPath(
                path = facePath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFE1D0), Color(0xFFFAD1BA))
                )
            )
            drawPath(
                path = facePath,
                color = Color(0x55D49A7C),
                style = Stroke(width = 1.4.dp.toPx())
            )

            // Soft Cartoon Cheek Blush
            drawOval(
                color = Color(0x44FF6B8B),
                topLeft = Offset(headCenter.x - s * 0.34f, headCenter.y + s * 0.09f),
                size = Size(s * 0.15f, s * 0.075f)
            )
            drawOval(
                color = Color(0x44FF6B8B),
                topLeft = Offset(headCenter.x + s * 0.19f, headCenter.y + s * 0.09f),
                size = Size(s * 0.15f, s * 0.075f)
            )

            // 5. Cyber Headset Earpieces
            drawRoundRect(
                color = Color(0xFF0E1B28),
                topLeft = Offset(headCenter.x - s * 0.52f, headCenter.y - s * 0.14f),
                size = Size(s * 0.10f, s * 0.24f),
                cornerRadius = CornerRadius(s * 0.05f, s * 0.05f)
            )
            drawRoundRect(
                color = stateAccent,
                topLeft = Offset(headCenter.x - s * 0.50f, headCenter.y - s * 0.08f),
                size = Size(s * 0.045f, s * 0.12f),
                cornerRadius = CornerRadius(s * 0.02f, s * 0.02f)
            )
            drawRoundRect(
                color = Color(0xFF0E1B28),
                topLeft = Offset(headCenter.x + s * 0.42f, headCenter.y - s * 0.14f),
                size = Size(s * 0.10f, s * 0.24f),
                cornerRadius = CornerRadius(s * 0.05f, s * 0.05f)
            )
            drawRoundRect(
                color = stateAccent,
                topLeft = Offset(headCenter.x + s * 0.455f, headCenter.y - s * 0.08f),
                size = Size(s * 0.045f, s * 0.12f),
                cornerRadius = CornerRadius(s * 0.02f, s * 0.02f)
            )

            // 6. Expressive Cartoon Eyes + Gaze + Blink
            val gazeX = when (avatarState) {
                AvatarState.THINKING -> s * 0.025f
                AvatarState.CODING -> -s * 0.01f
                else -> (smoothTiltX * 0.12f).coerceIn(-s * 0.03f, s * 0.03f)
            }
            val gazeY = when (avatarState) {
                AvatarState.THINKING -> -s * 0.022f
                AvatarState.CODING -> s * 0.018f
                else -> (smoothTiltY * 0.10f).coerceIn(-s * 0.02f, s * 0.02f)
            }

            drawCartoonEye(
                center = Offset(headCenter.x - s * 0.19f, headCenter.y - s * 0.03f),
                eyeWidth = s * 0.17f,
                eyeHeight = s * 0.19f,
                blinkClose = blinkClose,
                irisColor = eyeGlow,
                gazeOffset = Offset(gazeX, gazeY)
            )
            drawCartoonEye(
                center = Offset(headCenter.x + s * 0.19f, headCenter.y - s * 0.03f),
                eyeWidth = s * 0.17f,
                eyeHeight = s * 0.19f,
                blinkClose = blinkClose,
                irisColor = eyeGlow,
                gazeOffset = Offset(gazeX, gazeY)
            )

            // 7. Eyebrows reacting to state
            val browLiftL = when (avatarState) {
                AvatarState.LISTENING, AvatarState.SUCCESS -> -s * 0.03f
                AvatarState.THINKING -> -s * 0.04f
                AvatarState.ERROR -> s * 0.015f
                else -> 0f
            }
            val browLiftR = when (avatarState) {
                AvatarState.LISTENING, AvatarState.SUCCESS -> -s * 0.03f
                AvatarState.THINKING -> 0f
                AvatarState.ERROR -> s * 0.015f
                else -> 0f
            }
            drawPath(
                path = Path().apply {
                    moveTo(headCenter.x - s * 0.29f, headCenter.y - s * 0.16f + browLiftL)
                    quadraticTo(
                        headCenter.x - s * 0.19f,
                        headCenter.y - s * 0.21f + browLiftL,
                        headCenter.x - s * 0.09f,
                        headCenter.y - s * 0.16f + browLiftL
                    )
                },
                color = hairBase.copy(alpha = 0.95f),
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = Path().apply {
                    moveTo(headCenter.x + s * 0.09f, headCenter.y - s * 0.16f + browLiftR)
                    quadraticTo(
                        headCenter.x + s * 0.19f,
                        headCenter.y - s * 0.21f + browLiftR,
                        headCenter.x + s * 0.29f,
                        headCenter.y - s * 0.16f + browLiftR
                    )
                },
                color = hairBase.copy(alpha = 0.95f),
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // Subtle Cute Nose Dot/Curve
            drawPath(
                path = Path().apply {
                    moveTo(headCenter.x - s * 0.015f, headCenter.y + s * 0.11f)
                    quadraticTo(
                        headCenter.x + s * 0.01f,
                        headCenter.y + s * 0.14f,
                        headCenter.x - s * 0.01f,
                        headCenter.y + s * 0.16f
                    )
                },
                color = Color(0x88B8725A),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // 8. Lip-Synced Cartoon Mouth
            val mouthY = headCenter.y + s * 0.29f
            if (avatarState == AvatarState.SPEAKING && mouthOpen > 0.08f) {
                val mw = s * (0.14f + mouthOpen * 0.07f)
                val mh = s * (0.04f + mouthOpen * 0.12f)
                drawOval(
                    color = Color(0xFF9C2C49),
                    topLeft = Offset(headCenter.x - mw, mouthY - mh * 0.45f),
                    size = Size(mw * 2f, mh)
                )
                drawOval(
                    color = Color(0xFFFF7A9A),
                    topLeft = Offset(headCenter.x - mw * 0.55f, mouthY + mh * 0.05f),
                    size = Size(mw * 1.1f, mh * 0.45f)
                )
                drawOval(
                    color = Color(0xFFB54860),
                    topLeft = Offset(headCenter.x - mw, mouthY - mh * 0.45f),
                    size = Size(mw * 2f, mh),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            } else {
                val smileCurve = when (avatarState) {
                    AvatarState.ERROR -> -s * 0.03f
                    AvatarState.THINKING -> 0f
                    AvatarState.SUCCESS -> s * 0.08f
                    else -> if (tapBoost) s * 0.085f else s * 0.055f
                }
                drawPath(
                    path = Path().apply {
                        moveTo(headCenter.x - s * 0.11f, mouthY)
                        quadraticTo(
                            headCenter.x,
                            mouthY + smileCurve,
                            headCenter.x + s * 0.11f,
                            mouthY
                        )
                    },
                    color = Color(0xFFC44D69),
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 9. Stylized Front Cartoon Bangs & Neon Hair Highlights
            val bangs = Path().apply {
                moveTo(headCenter.x - s * 0.48f, headCenter.y - s * 0.10f)
                cubicTo(
                    headCenter.x - s * 0.52f, headCenter.y - s * 0.68f,
                    headCenter.x + s * 0.52f, headCenter.y - s * 0.68f,
                    headCenter.x + s * 0.48f, headCenter.y - s * 0.10f
                )
                // Swooping bangs across forehead
                cubicTo(
                    headCenter.x + s * 0.34f, headCenter.y - s * 0.32f,
                    headCenter.x + s * 0.22f, headCenter.y - s * 0.14f,
                    headCenter.x + s * 0.12f, headCenter.y - s * 0.22f
                )
                quadraticTo(
                    headCenter.x, headCenter.y - s * 0.11f,
                    headCenter.x - s * 0.12f, headCenter.y - s * 0.24f
                )
                cubicTo(
                    headCenter.x - s * 0.24f, headCenter.y - s * 0.13f,
                    headCenter.x - s * 0.36f, headCenter.y - s * 0.30f,
                    headCenter.x - s * 0.48f, headCenter.y - s * 0.10f
                )
                close()
            }
            drawPath(
                path = bangs,
                brush = Brush.verticalGradient(
                    colors = listOf(hairBase, hairBase.copy(alpha = 0.94f))
                )
            )
            // Glossy anime hair sheen
            drawPath(
                path = Path().apply {
                    moveTo(headCenter.x - s * 0.26f, headCenter.y - s * 0.41f)
                    quadraticTo(
                        headCenter.x,
                        headCenter.y - s * 0.47f,
                        headCenter.x + s * 0.26f,
                        headCenter.y - s * 0.41f
                    )
                },
                color = stateAccent.copy(alpha = 0.55f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // 10. Vision Laser Scan Bar when in VISION state
            if (avatarState == AvatarState.VISION) {
                val yScan = (headCenter.y - s * 0.5f) + scanLine * (s * 1.1f)
                drawLine(
                    color = stateAccent,
                    start = Offset(headCenter.x - s * 0.55f, yScan),
                    end = Offset(headCenter.x + s * 0.55f, yScan),
                    strokeWidth = 2.5.dp.toPx()
                )
            }

            // 11. Tap Sparkles burst
            if (tapBoost) {
                for (i in 0 until 6) {
                    val ang = Math.toRadians(i * 60.0).toFloat()
                    val spPos = Offset(
                        headCenter.x + cos(ang) * s * 0.72f,
                        headCenter.y + sin(ang) * s * 0.65f
                    )
                    drawCircle(color = stateAccent, radius = 3.5.dp.toPx(), center = spPos)
                }
            }
        }

        if (showControls) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = theme.bgTop.copy(alpha = 0.82f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, stateAccent.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = avatarState.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = stateAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (onToggleFullscreen != null) {
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(theme.bgTop.copy(alpha = 0.7f))
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = if (isFullscreen) "Exit Fullscreen" else "Fullscreen Avatar",
                        tint = stateAccent
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawCartoonEye(
    center: Offset,
    eyeWidth: Float,
    eyeHeight: Float,
    blinkClose: Float,
    irisColor: Color,
    gazeOffset: Offset
) {
    val curH = (eyeHeight * (1f - blinkClose * 0.92f)).coerceAtLeast(3f)
    if (blinkClose > 0.78f) {
        drawPath(
            path = Path().apply {
                moveTo(center.x - eyeWidth * 0.55f, center.y)
                quadraticTo(center.x, center.y + eyeHeight * 0.16f, center.x + eyeWidth * 0.55f, center.y)
            },
            color = Color(0xFF1A2230),
            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
        )
        return
    }

    // Sclera (eye white)
    drawOval(
        color = Color.White,
        topLeft = Offset(center.x - eyeWidth * 0.52f, center.y - curH * 0.5f),
        size = Size(eyeWidth * 1.04f, curH)
    )

    // Iris
    val irisCenter = center + gazeOffset
    val irisR = eyeWidth * 0.34f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(irisColor, irisColor.copy(alpha = 0.78f), Color(0xFF0A192F)),
            center = irisCenter,
            radius = irisR
        ),
        radius = irisR,
        center = irisCenter
    )
    // Pupil
    drawCircle(
        color = Color(0xFF07101A),
        radius = irisR * 0.45f,
        center = irisCenter
    )
    // Glossy Cartoon Specular Highlights
    drawCircle(
        color = Color.White,
        radius = irisR * 0.28f,
        center = Offset(irisCenter.x - irisR * 0.35f, irisCenter.y - irisR * 0.35f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = irisR * 0.13f,
        center = Offset(irisCenter.x + irisR * 0.30f, irisCenter.y + irisR * 0.30f)
    )

    // Upper Eyelash Line
    drawPath(
        path = Path().apply {
            moveTo(center.x - eyeWidth * 0.58f, center.y - curH * 0.10f)
            quadraticTo(center.x, center.y - curH * 0.62f, center.x + eyeWidth * 0.58f, center.y - curH * 0.10f)
        },
        color = Color(0xFF151C28),
        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
    )
}

/**
 * Compact circular 2D Cartoon Avatar Badge for TopAppBar & AI Chat bubbles.
 */
@Composable
fun CartoonAvatarBadge(
    avatarState: AvatarState,
    appearance: AvatarAppearanceConfig,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp
) {
    val theme = LocalJarvisTheme.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(theme.bgBottom.copy(alpha = 0.9f))
    ) {
        CartoonAvatar2D(
            avatarState = avatarState,
            lipSyncLevel = if (avatarState == AvatarState.SPEAKING) 0.5f else 0f,
            appearance = appearance.copy(
                qualityMode = AvatarQualityMode.LOW,
                showBackdropAura = false
            ),
            showControls = false,
            modifier = Modifier.fillMaxSize()
        )
    }
}
