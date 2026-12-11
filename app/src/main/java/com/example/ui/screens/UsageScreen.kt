package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.UsageSessionEntity
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LocalJarvisTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UsageScreen(
    appSessionStartMs: Long,
    totalRequests: Int,
    sessions: List<UsageSessionEntity>,
    onClearUsage: () -> Unit
) {
    val theme = LocalJarvisTheme.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val liveSessionElapsed = (nowMs - appSessionStartMs).coerceAtLeast(0L)
    val totalHistoryMs = sessions.sumOf { it.durationMs } + liveSessionElapsed
    val totalChats = sessions.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "AI Usage",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Live activity of your Gemini assistant",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (sessions.isNotEmpty()) {
                IconButton(
                    onClick = onClearUsage,
                    modifier = Modifier.testTag("usage_clear_btn")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear usage stats", tint = theme.secondaryNeon)
                }
            }
        }

        // Hero Session Clock Card
        NeonGlassCard(borderColor = theme.primaryNeon, cornerRadius = 24.dp) {
            Text(
                text = "APP SESSION",
                style = MaterialTheme.typography.labelSmall,
                color = theme.primaryNeon,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formatHms(liveSessionElapsed),
                style = MaterialTheme.typography.displayMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = theme.primaryNeon
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Active Gemini 4 Hydrogen • App Check Verified",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 3 Stat Row (AI TIME, REQUESTS, CHATS)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UsageStatCard(
                label = "AI TIME",
                value = formatHms(totalHistoryMs),
                accent = theme.secondaryNeon,
                modifier = Modifier.weight(1f)
            )
            UsageStatCard(
                label = "REQUESTS",
                value = totalRequests.toString(),
                accent = theme.tertiaryNeon,
                modifier = Modifier.weight(1f)
            )
            UsageStatCard(
                label = "CHATS",
                value = totalChats.toString(),
                accent = theme.primaryNeon,
                modifier = Modifier.weight(1f)
            )
        }

        // Trading-Style Candle Chart (ported from UsageChartView in MainActivity_9b607115.java)
        NeonGlassCard(borderColor = theme.secondaryNeon, cornerRadius = 24.dp) {
            Text(
                text = "Chat activity",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Each candle is one chat session. Green = longer than previous, crimson = shorter.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (sessions.isEmpty()) {
                Text(
                    text = "Chat with Gemini AI to see your live trading-style activity chart here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 36.dp)
                )
            } else {
                val window = sessions.takeLast(20)
                val maxDur = window.maxOfOrNull { it.durationMs }?.coerceAtLeast(1_000L) ?: 1_000L
                val upColor = Color(0xFF22E07A)
                val downColor = Color(0xFFFF4D6D)
                val lineColor = Color(0x9900FFA3)
                val gridColor = Color(0x2839FF14)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .testTag("usage_candle_chart")
                ) {
                    val padL = 8.dp.toPx()
                    val padR = 8.dp.toPx()
                    val padT = 12.dp.toPx()
                    val padB = 12.dp.toPx()
                    val plotW = (size.width - padL - padR).coerceAtLeast(1f)
                    val plotH = (size.height - padT - padB).coerceAtLeast(1f)

                    for (g in 0..4) {
                        val gy = padT + plotH * g / 4f
                        drawLine(
                            color = gridColor,
                            start = Offset(padL, gy),
                            end = Offset(size.width - padR, gy),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val m = window.size
                    val slot = plotW / m.toFloat()
                    val bw = maxOf(6.dp.toPx(), slot * 0.52f)
                    val centers = mutableListOf<Offset>()

                    for (k in 0 until m) {
                        val close = window[k].durationMs
                        val open = if (k == 0) close else window[k - 1].durationMs
                        val isUp = close >= open
                        val cColor = if (isUp) upColor else downColor

                        val cx = padL + slot * k + slot / 2f
                        val yo = padT + plotH - plotH * (open.toFloat() / maxDur.toFloat())
                        val yc = padT + plotH - plotH * (close.toFloat() / maxDur.toFloat())
                        var top = minOf(yo, yc)
                        var bot = maxOf(yo, yc)
                        if (bot - top < 4.dp.toPx()) {
                            top -= 2.dp.toPx()
                            bot += 2.dp.toPx()
                        }

                        drawLine(
                            color = cColor,
                            start = Offset(cx, (top - 6.dp.toPx()).coerceAtLeast(padT)),
                            end = Offset(cx, (bot + 6.dp.toPx()).coerceAtMost(padT + plotH)),
                            strokeWidth = 1.6.dp.toPx()
                        )
                        drawRect(
                            color = cColor,
                            topLeft = Offset(cx - bw / 2f, top),
                            size = Size(bw, (bot - top).coerceAtLeast(3.dp.toPx()))
                        )
                        centers += Offset(cx, yc)
                    }

                    for (k in 1 until centers.size) {
                        drawLine(
                            color = lineColor,
                            start = centers[k - 1],
                            end = centers[k],
                            strokeWidth = 1.8.dp.toPx()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                val df = remember { SimpleDateFormat("dd MMM", Locale.ENGLISH) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(df.format(Date(window.first().startedAtMs)), style = MaterialTheme.typography.labelSmall)
                    Text("Peak: ${formatHms(maxDur)}", style = MaterialTheme.typography.labelSmall, color = theme.primaryNeon)
                    Text(df.format(Date(window.last().startedAtMs)), style = MaterialTheme.typography.labelSmall)
                }

                val latest = window.last()
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Latest: ${latest.subject} • ${formatHms(latest.durationMs)} • ${latest.requestCount} prompts",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.primaryNeon,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(76.dp))
    }
}

@Composable
private fun UsageStatCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    NeonGlassCard(
        borderColor = accent,
        cornerRadius = 18.dp,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1
        )
    }
}

private fun formatHms(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}
