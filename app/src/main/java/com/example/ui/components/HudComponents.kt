package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.VerificationStatus
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudAmberContainer
import com.example.ui.theme.HudCobalt
import com.example.ui.theme.HudCrimson
import com.example.ui.theme.HudCrimsonContainer
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudDeepSlate
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudOutline
import com.example.ui.theme.HudOutlineBright
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceElevated

fun Modifier.hudGridBackground(): Modifier = this.drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(HudObsidian, HudDeepSlate, HudObsidian)
        )
    )
    val gridStep = 40.dp.toPx()
    val lineColor = HudOutline.copy(alpha = 0.22f)
    var x = 0f
    while (x <= size.width) {
        drawLine(lineColor, start = Offset(x, 0f), end = Offset(x, size.height), strokeWidth = 1f)
        x += gridStep
    }
    var y = 0f
    while (y <= size.height) {
        drawLine(lineColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1f)
        y += gridStep
    }
}

@Composable
fun HudPanelCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val activeTheme = com.example.ui.theme.LocalJarvisTheme.current
    val resolvedBorder = borderColor ?: activeTheme.primaryNeon
    val resolvedContainer = containerColor ?: activeTheme.glassTint
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = resolvedContainer.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, resolvedBorder.copy(alpha = activeTheme.borderAlpha)),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun SampleAiNoticeBanner(
    noticeText: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sample_ai_notice_banner"),
        shape = MaterialTheme.shapes.small,
        color = HudAmberContainer.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, HudAmber.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Sample AI mode notice",
                tint = HudAmber,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = noticeText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun VerificationBadge(
    status: VerificationStatus,
    modifier: Modifier = Modifier
) {
    val (label, color, icon) = when (status) {
        VerificationStatus.VERIFIED -> Triple("VERIFIED", HudEmerald, Icons.Default.CheckCircle)
        VerificationStatus.OPENED_SYSTEM_PANEL -> Triple("SYSTEM PANEL", HudCobalt, Icons.Default.OpenInNew)
        VerificationStatus.NEEDS_PERMISSION -> Triple("NEEDS PERMISSION", HudAmber, Icons.Default.Warning)
        VerificationStatus.CONFIRMATION_REQUIRED -> Triple("CONFIRM", HudAmber, Icons.Default.Shield)
        VerificationStatus.RESTRICTED_BY_OS -> Triple("OS RESTRICTED", HudAmber, Icons.Default.Lock)
        VerificationStatus.BLOCKED -> Triple("ALLOWLIST BLOCKED", HudCrimson, Icons.Default.Shield)
        VerificationStatus.FAILED -> Triple("UNAVAILABLE", HudCrimson, Icons.Default.Error)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun TelemetryTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(onClick = onClick)
                        .minimumInteractiveComponentSize()
                } else Modifier
            ),
        shape = MaterialTheme.shapes.medium,
        color = HudSurfaceElevated.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = accentColor.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun VoiceReactorButton(
    isListening: Boolean,
    rmsLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "voice_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val ringColor by animateColorAsState(
        targetValue = if (isListening) HudEmerald else HudCyan,
        label = "ring_color"
    )

    Box(
        modifier = modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(ringColor.copy(alpha = 0.16f))
            .border(1.5.dp, ringColor, CircleShape)
            .clickable(onClick = onClick)
            .testTag("voice_command_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(56.dp)) {
            val factor = if (isListening) (pulse + rmsLevel * 0.25f) else 1f
            drawCircle(
                color = ringColor.copy(alpha = if (isListening) 0.35f else 0.15f),
                radius = (size.minDimension / 2.2f) * factor.coerceAtMost(1.35f),
                style = Stroke(width = 2.dp.toPx())
            )
        }
        Icon(
            imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.Mic,
            contentDescription = if (isListening) "Stop voice command" else "Start voice command",
            tint = ringColor,
            modifier = Modifier.size(26.dp)
        )
    }
}
