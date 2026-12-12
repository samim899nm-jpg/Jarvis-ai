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
 * 2D / 3D-Shaded Cybernetic Female AI Robot Cartoon Face rendered in Jetpack Compose Canvas.
 * Combines glossy 3D metallic-porcelain shading, luminous android panel seams, armored collar
 * and arc-reactor core, holographic headset/visor details, expressive glowing HUD iris eyes
 * with blink + gaze tracking, and real-time voice lip-sync.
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
            delay(130L)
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
        animationSpec = tween(durationMillis = 80),
        label = "robot_blink"
    )
    val mouthOpen by animateFloatAsState(
        targetValue = when (avatarState) {
            AvatarState.SPEAKING -> lipSyncLevel.coerceIn(0.18f, 1f)
            AvatarState.LISTENING -> 0.14f
            else -> 0.0f
        },
        animationSpec = tween(durationMillis = 65),
        label = "robot_mouth"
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

    val transition = rememberInfiniteTransition(label = "robot_idle")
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
                    else -> 11500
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
            val baseCy = h * 0.48f + smoothTiltY + breath * (h * 0.014f)
            val s = minOf(w, h) * 0.40f
            val highDetail = appearance.qualityMode != AvatarQualityMode.LOW

            // 1. Holographic Aura Halo
            if (appearance.showBackdropAura) {
                val auraR = s * 1.42f * (1f + lipSyncLevel * 0.14f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            stateAccent.copy(alpha = (0.30f * appearance.hologramIntensity).coerceIn(0.06f, 0.46f)),
                            Color.Transparent
                        ),
                        center = Offset(cx, baseCy),
                        radius = auraR
                    ),
                    radius = auraR,
                    center = Offset(cx, baseCy)
                )
                if (highDetail) {
                    rotate(ringSpin, pivot = Offset(cx, baseCy)) {
                        drawArc(
                            color = stateAccent.copy(alpha = 0.58f),
                            startAngle = 12f,
                            sweepAngle = 112f,
                            useCenter = false,
                            topLeft = Offset(cx - s * 1.20f, baseCy - s * 1.20f),
                            size = Size(s * 2.40f, s * 2.40f),
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = theme.secondaryNeon.copy(alpha = 0.45f),
                            startAngle = 192f,
                            sweepAngle = 104f,
                            useCenter = false,
                            topLeft = Offset(cx - s * 1.20f, baseCy - s * 1.20f),
                            size = Size(s * 2.40f, s * 2.40f),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // 2. Back Cyber-Anime Hair Crown
            val backHair = Path().apply {
                moveTo(cx - s * 0.62f, baseCy - s * 0.08f)
                cubicTo(
                    cx - s * 0.72f, baseCy - s * 0.86f,
                    cx + s * 0.72f, baseCy - s * 0.86f,
                    cx + s * 0.62f, baseCy - s * 0.08f
                )
                cubicTo(
                    cx + s * 0.76f, baseCy + s * 0.50f,
                    cx + s * 0.54f, baseCy + s * 0.84f,
                    cx + s * 0.40f, baseCy + s * 0.87f
                )
                lineTo(cx - s * 0.40f, baseCy + s * 0.87f)
                cubicTo(
                    cx - s * 0.54f, baseCy + s * 0.84f,
                    cx - s * 0.76f, baseCy + s * 0.50f,
                    cx - s * 0.62f, baseCy - s * 0.08f
                )
                close()
            }
            drawPath(
                path = backHair,
                brush = Brush.verticalGradient(
                    colors = listOf(hairBase, hairBase.copy(alpha = 0.82f), Color(0xFF0A1220))
                )
            )
            drawPath(
                path = backHair,
                color = stateAccent.copy(alpha = 0.42f),
                style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round)
            )

            // 3. 3D-Shaded Armored Female Chassis / Shoulders + Arc-Core
            val shoulders = Path().apply {
                moveTo(cx - s * 0.74f, baseCy + s * 1.05f)
                cubicTo(
                    cx - s * 0.66f, baseCy + s * 0.60f,
                    cx - s * 0.25f, baseCy + s * 0.53f,
                    cx, baseCy + s * 0.55f
                )
                cubicTo(
                    cx + s * 0.25f, baseCy + s * 0.53f,
                    cx + s * 0.66f, baseCy + s * 0.60f,
                    cx + s * 0.74f, baseCy + s * 1.05f
                )
                close()
            }
            drawPath(
                path = shoulders,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF283A52),
                        outfitColor.copy(alpha = 0.94f),
                        Color(0xFF09111C)
                    ),
                    start = Offset(cx - s * 0.5f, baseCy + s * 0.52f),
                    end = Offset(cx + s * 0.5f, baseCy + s * 1.05f)
                )
            )
            // Shoulder armor bevel seams
            drawLine(
                color = stateAccent.copy(alpha = 0.65f),
                start = Offset(cx - s * 0.42f, baseCy + s * 0.62f),
                end = Offset(cx - s * 0.20f, baseCy + s * 0.94f),
                strokeWidth = 1.6.dp.toPx()
            )
            drawLine(
                color = stateAccent.copy(alpha = 0.65f),
                start = Offset(cx + s * 0.42f, baseCy + s * 0.62f),
                end = Offset(cx + s * 0.20f, baseCy + s * 0.94f),
                strokeWidth = 1.6.dp.toPx()
            )
            drawPath(
                path = shoulders,
                color = stateAccent.copy(alpha = 0.85f),
                style = Stroke(width = 2.2.dp.toPx())
            )

            // Chest Arc-Reactor Core
            val coreCenter = Offset(cx, baseCy + s * 0.80f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(stateAccent.copy(alpha = 0.55f), Color.Transparent),
                    center = coreCenter,
                    radius = s * 0.18f
                ),
                radius = s * 0.18f,
                center = coreCenter
            )
            drawCircle(
                color = Color(0xFF0B1522),
                radius = s * 0.11f,
                center = coreCenter
            )
            drawCircle(
                color = stateAccent,
                radius = s * 0.095f,
                center = coreCenter,
                style = Stroke(width = 2.2.dp.toPx())
            )
            drawCircle(
                color = Color.White,
                radius = s * 0.045f * (1f + lipSyncLevel * 0.28f),
                center = coreCenter
            )

            // 4. Articulated Titanium Robot Neck
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFF7D90A8), Color(0xFFCBD8EA), Color(0xFF62758D)),
                    startX = cx - s * 0.13f,
                    endX = cx + s * 0.13f
                ),
                topLeft = Offset(cx - s * 0.13f, baseCy + s * 0.36f),
                size = Size(s * 0.26f, s * 0.26f),
                cornerRadius = CornerRadius(s * 0.08f, s * 0.08f)
            )
            // Neck servo ring
            drawLine(
                color = stateAccent.copy(alpha = 0.85f),
                start = Offset(cx - s * 0.11f, baseCy + s * 0.52f),
                end = Offset(cx + s * 0.11f, baseCy + s * 0.52f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            val headShiftX = smoothTiltX * 0.25f
            val headCenter = Offset(cx + headShiftX, baseCy - s * 0.02f)

            // 5. 3D-Shaded Porcelain-Titanium Female Robot Face Contour
            val facePath = Path().apply {
                moveTo(headCenter.x - s * 0.44f, headCenter.y - s * 0.18f)
                cubicTo(
                    headCenter.x - s * 0.44f, headCenter.y - s * 0.62f,
                    headCenter.x + s * 0.44f, headCenter.y - s * 0.62f,
                    headCenter.x + s * 0.44f, headCenter.y - s * 0.18f
                )
                cubicTo(
                    headCenter.x + s * 0.45f, headCenter.y + s * 0.27f,
                    headCenter.x + s * 0.17f, headCenter.y + s * 0.50f,
                    headCenter.x, headCenter.y + s * 0.52f
                )
                cubicTo(
                    headCenter.x - s * 0.17f, headCenter.y + s * 0.50f,
                    headCenter.x - s * 0.45f, headCenter.y + s * 0.27f,
                    headCenter.x - s * 0.44f, headCenter.y - s * 0.18f
                )
                close()
            }
            // Base 3D shaded porcelain-chrome alloy skin
            drawPath(
                path = facePath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF6FAFF),
                        Color(0xFFDDE8F6),
                        Color(0xFFA7BCD4)
                    ),
                    center = Offset(headCenter.x - s * 0.10f, headCenter.y - s * 0.16f),
                    radius = s * 0.66f
                )
            )
            // Soft neon rim contour on jawline
            drawPath(
                path = facePath,
                color = stateAccent.copy(alpha = 0.68f),
                style = Stroke(width = 1.6.dp.toPx())
            )

            // Cybernetic Cheek & Temple Panel Seams (Robot Identity)
            drawPath(
                path = Path().apply {
                    moveTo(headCenter.x - s * 0.39f, headCenter.y + s * 0.04f)
                    lineTo(headCenter.x - s * 0.26f, headCenter.y + s * 0.18f)
                    lineTo(headCenter.x - s * 0.17f, headCenter.y + s * 0.42f)
                },
                color = stateAccent.copy(alpha = 0.55f),
                style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = Path().apply {
                    moveTo(headCenter.x + s * 0.39f, headCenter.y + s * 0.04f)
                    lineTo(headCenter.x + s * 0.26f, headCenter.y + s * 0.18f)
                    lineTo(headCenter.x + s * 0.17f, headCenter.y + s * 0.42f)
                },
                color = stateAccent.copy(alpha = 0.55f),
                style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Glowing cheek micro-nodes
            drawCircle(
                color = stateAccent.copy(alpha = 0.78f),
                radius = 2.6.dp.toPx(),
                center = Offset(headCenter.x - s * 0.27f, headCenter.y + s * 0.18f)
            )
            drawCircle(
                color = stateAccent.copy(alpha = 0.78f),
                radius = 2.6.dp.toPx(),
                center = Offset(headCenter.x + s * 0.27f, headCenter.y + s * 0.18f)
            )

            // Forehead AI Core Gem / Tiara Sensor
            val tiaraCenter = Offset(headCenter.x, headCenter.y - s * 0.29f)
            val gemPath = Path().apply {
                moveTo(tiaraCenter.x, tiaraCenter.y - s * 0.05f)
                lineTo(tiaraCenter.x + s * 0.04f, tiaraCenter.y)
                lineTo(tiaraCenter.x, tiaraCenter.y + s * 0.05f)
                lineTo(tiaraCenter.x - s * 0.04f, tiaraCenter.y)
                close()
            }
            drawPath(path = gemPath, color = stateAccent)

            // 6. Futuristic Robot Headset Earpieces + Antenna Fins
            // Left Antenna Fin
            drawLine(
                color = stateAccent,
                start = Offset(headCenter.x - s * 0.49f, headCenter.y - s * 0.12f),
                end = Offset(headCenter.x - s * 0.56f, headCenter.y - s * 0.36f),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Right Antenna Fin
            drawLine(
                color = stateAccent,
                start = Offset(headCenter.x + s * 0.49f, headCenter.y - s * 0.12f),
                end = Offset(headCenter.x + s * 0.56f, headCenter.y - s * 0.36f),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Left & Right 3D Shaded Cyber-Ear Modules
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF1F3248), Color(0xFF0A1420))),
                topLeft = Offset(headCenter.x - s * 0.53f, headCenter.y - s * 0.15f),
                size = Size(s * 0.11f, s * 0.26f),
                cornerRadius = CornerRadius(s * 0.055f, s * 0.055f)
            )
            drawRoundRect(
                color = stateAccent,
                topLeft = Offset(headCenter.x - s * 0.505f, headCenter.y - s * 0.09f),
                size = Size(s * 0.045f, s * 0.14f),
                cornerRadius = CornerRadius(s * 0.02f, s * 0.02f)
            )
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF1F3248), Color(0xFF0A1420))),
                topLeft = Offset(headCenter.x + s * 0.42f, headCenter.y - s * 0.15f),
                size = Size(s * 0.11f, s * 0.26f),
                cornerRadius = CornerRadius(s * 0.055f, s * 0.055f)
            )
            drawRoundRect(
                color = stateAccent,
                topLeft = Offset(headCenter.x + s * 0.46f, headCenter.y - s * 0.09f),
                size = Size(s * 0.045f, s * 0.14f),
                cornerRadius = CornerRadius(s * 0.02f, s * 0.02f)
            )

            // 7. Expressive Luminous Robot Visor Eyes + Blink + Gaze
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

            drawRobotFemaleEye(
                center = Offset(headCenter.x - s * 0.19f, headCenter.y - s * 0.03f),
                eyeWidth = s * 0.18f,
                eyeHeight = s * 0.185f,
                blinkClose = blinkClose,
                irisColor = eyeGlow,
                accentColor = stateAccent,
                gazeOffset = Offset(gazeX, gazeY),
                highDetail = highDetail
            )
            drawRobotFemaleEye(
                center = Offset(headCenter.x + s * 0.19f, headCenter.y - s * 0.03f),
                eyeWidth = s * 0.18f,
                eyeHeight = s * 0.185f,
                blinkClose = blinkClose,
                irisColor = eyeGlow,
                accentColor = stateAccent,
                gazeOffset = Offset(gazeX, gazeY),
                highDetail = highDetail
            )

            // 8. State-Reactive Robotic Eyebrows
            val browLiftL = when (avatarState) {
                AvatarState.LISTENING, AvatarState.SUCCESS -> -s * 0.03f
                AvatarState.THINKING -> -s * 0.04f
                AvatarState.ERROR -> s * 0.018f
                else -> 0f
            }
            val browLiftR = when (avatarState) {
                AvatarState.LISTENING, AvatarState.SUCCESS -> -s * 0.03f
                AvatarState.THINKING -> 0f
                AvatarState.ERROR -> s * 0.018f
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
                color = Color(0xFF1F2D42),
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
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
                color = Color(0xFF1F2D42),
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )

            // Sculpted 3D Metallic Nose Highlight
            drawPath(
                path = Path().apply {
                    moveTo(headCenter.x - s * 0.012f, headCenter.y + s * 0.10f)
                    quadraticTo(
                        headCenter.x + s * 0.014f,
                        headCenter.y + s * 0.135f,
                        headCenter.x - s * 0.008f,
                        headCenter.y + s * 0.16f
                    )
                },
                color = Color(0x995B7290),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // 9. Holographic Lip-Synced Robot Mouth
            val mouthY = headCenter.y + s * 0.29f
            if (avatarState == AvatarState.SPEAKING && mouthOpen > 0.08f) {
                val mw = s * (0.145f + mouthOpen * 0.065f)
                val mh = s * (0.045f + mouthOpen * 0.11f)
                drawOval(
                    color = Color(0xFF0A1626),
                    topLeft = Offset(headCenter.x - mw, mouthY - mh * 0.45f),
                    size = Size(mw * 2f, mh)
                )
                // Glowing equalizer voice core inside mouth
                drawOval(
                    color = stateAccent.copy(alpha = 0.85f),
                    topLeft = Offset(headCenter.x - mw * 0.65f, mouthY - mh * 0.15f),
                    size = Size(mw * 1.3f, mh * 0.45f)
                )
                drawOval(
                    color = stateAccent,
                    topLeft = Offset(headCenter.x - mw, mouthY - mh * 0.45f),
                    size = Size(mw * 2f, mh),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            } else {
                val smileCurve = when (avatarState) {
                    AvatarState.ERROR -> -s * 0.03f
                    AvatarState.THINKING -> 0f
                    AvatarState.SUCCESS -> s * 0.075f
                    else -> if (tapBoost) s * 0.08f else s * 0.05f
                }
                drawPath(
                    path = Path().apply {
                        moveTo(headCenter.x - s * 0.105f, mouthY)
                        quadraticTo(
                            headCenter.x,
                            mouthY + smileCurve,
                            headCenter.x + s * 0.105f,
                            mouthY
                        )
                    },
                    color = Color(0xFF284664),
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = Path().apply {
                        moveTo(headCenter.x - s * 0.065f, mouthY + smileCurve * 0.25f)
                        quadraticTo(
                            headCenter.x,
                            mouthY + smileCurve,
                            headCenter.x + s * 0.065f,
                            mouthY + smileCurve * 0.25f
                        )
                    },
                    color = stateAccent.copy(alpha = 0.78f),
                    style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 10. Front Cyber-Anime Bangs + Metallic Neon Edge Sheen
            val bangs = Path().apply {
                moveTo(headCenter.x - s * 0.48f, headCenter.y - s * 0.10f)
                cubicTo(
                    headCenter.x - s * 0.52f, headCenter.y - s * 0.68f,
                    headCenter.x + s * 0.52f, headCenter.y - s * 0.68f,
                    headCenter.x + s * 0.48f, headCenter.y - s * 0.10f
                )
                cubicTo(
                    headCenter.x + s * 0.34f, headCenter.y - s * 0.34f,
                    headCenter.x + s * 0.22f, headCenter.y - s * 0.15f,
                    headCenter.x + s * 0.12f, headCenter.y - s * 0.24f
                )
                quadraticTo(
                    headCenter.x, headCenter.y - s * 0.14f,
                    headCenter.x - s * 0.12f, headCenter.y - s * 0.25f
                )
                cubicTo(
                    headCenter.x - s * 0.24f, headCenter.y - s * 0.14f,
                    headCenter.x - s * 0.36f, headCenter.y - s * 0.31f,
                    headCenter.x - s * 0.48f, headCenter.y - s * 0.10f
                )
                close()
            }
            drawPath(
                path = bangs,
                brush = Brush.verticalGradient(
                    colors = listOf(hairBase, hairBase.copy(alpha = 0.92f), Color(0xFF101C2C))
                )
            )
            // Neon visor-crown sheen
            drawPath(
                path = Path().apply {
                    moveTo(headCenter.x - s * 0.27f, headCenter.y - s * 0.41f)
                    quadraticTo(
                        headCenter.x,
                        headCenter.y - s * 0.47f,
                        headCenter.x + s * 0.27f,
                        headCenter.y - s * 0.41f
                    )
                },
                color = stateAccent.copy(alpha = 0.68f),
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
            )

            // 11. Vision Laser Scan Bar when in VISION state
            if (avatarState == AvatarState.VISION) {
                val yScan = (headCenter.y - s * 0.5f) + scanLine * (s * 1.1f)
                drawLine(
                    color = stateAccent,
                    start = Offset(headCenter.x - s * 0.55f, yScan),
                    end = Offset(headCenter.x + s * 0.55f, yScan),
                    strokeWidth = 2.5.dp.toPx()
                )
            }

            // 12. Tap Sparkles burst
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
                    color = theme.bgTop.copy(alpha = 0.84f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, stateAccent.copy(alpha = 0.75f))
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
                        .background(theme.bgTop.copy(alpha = 0.72f))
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

private fun DrawScope.drawRobotFemaleEye(
    center: Offset,
    eyeWidth: Float,
    eyeHeight: Float,
    blinkClose: Float,
    irisColor: Color,
    accentColor: Color,
    gazeOffset: Offset,
    highDetail: Boolean
) {
    val curH = (eyeHeight * (1f - blinkClose * 0.92f)).coerceAtLeast(3f)
    if (blinkClose > 0.78f) {
        drawPath(
            path = Path().apply {
                moveTo(center.x - eyeWidth * 0.56f, center.y)
                quadraticTo(center.x, center.y + eyeHeight * 0.16f, center.x + eyeWidth * 0.56f, center.y)
            },
            color = Color(0xFF0E1826),
            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
        )
        return
    }

    // Dark Cybernetic Optical Socket Frame
    drawOval(
        color = Color(0xFF0B1422),
        topLeft = Offset(center.x - eyeWidth * 0.55f, center.y - curH * 0.53f),
        size = Size(eyeWidth * 1.10f, curH * 1.06f)
    )
    // Luminous Optical Sclera
    drawOval(
        color = Color(0xFFEAF6FF),
        topLeft = Offset(center.x - eyeWidth * 0.49f, center.y - curH * 0.46f),
        size = Size(eyeWidth * 0.98f, curH * 0.92f)
    )

    // 3D Glowing Android HUD Iris
    val irisCenter = center + gazeOffset
    val irisR = eyeWidth * 0.34f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, irisColor, irisColor.copy(alpha = 0.78f), Color(0xFF061428)),
            center = irisCenter,
            radius = irisR
        ),
        radius = irisR,
        center = irisCenter
    )
    // Glowing HUD Iris Ring
    if (highDetail) {
        drawCircle(
            color = accentColor.copy(alpha = 0.85f),
            radius = irisR * 0.84f,
            center = irisCenter,
            style = Stroke(width = 1.4.dp.toPx())
        )
    }
    // Deep Optical Pupil
    drawCircle(
        color = Color(0xFF050C16),
        radius = irisR * 0.42f,
        center = irisCenter
    )
    // Specular 3D Lens Highlights
    drawCircle(
        color = Color.White,
        radius = irisR * 0.28f,
        center = Offset(irisCenter.x - irisR * 0.34f, irisCenter.y - irisR * 0.34f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = irisR * 0.13f,
        center = Offset(irisCenter.x + irisR * 0.30f, irisCenter.y + irisR * 0.30f)
    )

    // Feminine Curved Cyber Eyelash Frame
    drawPath(
        path = Path().apply {
            moveTo(center.x - eyeWidth * 0.60f, center.y - curH * 0.08f)
            quadraticTo(center.x, center.y - curH * 0.64f, center.x + eyeWidth * 0.60f, center.y - curH * 0.08f)
        },
        color = Color(0xFF0E1726),
        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
    )
}

/**
 * Compact circular 2D/3D-Shaded Female AI Robot Avatar Badge for TopAppBar & AI Chat bubbles.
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
