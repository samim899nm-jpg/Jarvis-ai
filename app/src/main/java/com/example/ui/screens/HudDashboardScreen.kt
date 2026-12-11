package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.SampleAiCommandInterpreter
import com.example.controllers.SpeechUiState
import com.example.data.local.ActionLogEntity
import com.example.model.CommandSource
import com.example.model.VerificationStatus
import com.example.ui.components.HudPanelCard
import com.example.ui.components.SampleAiNoticeBanner
import com.example.ui.components.TelemetryTile
import com.example.ui.components.VerificationBadge
import com.example.ui.components.VoiceReactorButton
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCobalt
import com.example.ui.theme.HudCrimson
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudOutline
import com.example.ui.theme.HudOutlineBright
import com.example.ui.theme.HudSurfaceElevated
import com.example.viewmodel.JarvisDashboardState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val quickCommands = listOf(
    "Jarvis, what is my battery percentage?",
    "Jarvis, turn on flashlight",
    "Jarvis, increase brightness",
    "Jarvis, open Bluetooth settings",
    "Jarvis, open YouTube",
    "Jarvis, open WhatsApp",
    "Jarvis, set an alarm for 7 AM",
    "Jarvis, turn on Do Not Disturb",
    "Jarvis, open camera"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HudDashboardScreen(
    state: JarvisDashboardState,
    speechState: SpeechUiState,
    recentLogs: List<ActionLogEntity>,
    onCommandInputChanged: (String) -> Unit,
    onSubmitCommand: (String) -> Unit,
    onToggleVoice: () -> Unit,
    onRefreshTelemetry: () -> Unit,
    onOpenFallbackSettings: (String) -> Unit,
    onClearLogs: () -> Unit,
    onNavigateToControls: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = state.telemetry
    val grantedPerms = state.permissions.count { it.isGranted }
    val totalPerms = state.permissions.size

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("hud_dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero HUD Core Banner
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                shape = MaterialTheme.shapes.large,
                color = HudObsidian,
                border = BorderStroke(1.dp, HudCyan.copy(alpha = 0.45f))
            ) {
                Box(modifier = Modifier.height(148.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_jarvis_core_1796965747102),
                        contentDescription = "Jarvis HUD core artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        HudObsidian.copy(alpha = 0.92f),
                                        HudObsidian.copy(alpha = 0.55f),
                                        HudObsidian.copy(alpha = 0.35f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "JARVIS CORE // OS MODULE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HudCyan
                                )
                                Text(
                                    text = "Device Command HUD",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            IconButton(
                                onClick = onRefreshTelemetry,
                                modifier = Modifier.testTag("refresh_telemetry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh device telemetry",
                                    tint = HudCyan
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = "PERMS $grantedPerms/$totalPerms",
                                color = if (grantedPerms == totalPerms) HudEmerald else HudAmber
                            )
                            StatusPill(
                                label = if (telemetry.accessibilityEnabled) "ACCESSIBILITY ON" else "ACCESSIBILITY OFF",
                                color = if (telemetry.accessibilityEnabled) HudEmerald else HudCobalt
                            )
                            StatusPill(
                                label = if (telemetry.canWriteSettings) "DIRECT SYS" else "PANEL MODE",
                                color = if (telemetry.canWriteSettings) HudCyan else HudAmber
                            )
                        }
                    }
                }
            }
        }

        // 2. Required Sample AI Mode Notice
        item {
            SampleAiNoticeBanner(
                noticeText = stringResource(id = R.string.ai_sample_notice)
            )
        }

        // 3. Voice & Natural-Language Command Console
        item {
            HudPanelCard(borderColor = HudCyan) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "COMMAND CONSOLE",
                        style = MaterialTheme.typography.labelMedium,
                        color = HudCyan
                    )
                    if (speechState.isListening) {
                        Text(
                            text = "LISTENING...",
                            style = MaterialTheme.typography.labelMedium,
                            color = HudEmerald
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VoiceReactorButton(
                        isListening = speechState.isListening,
                        rmsLevel = speechState.rmsLevel,
                        onClick = onToggleVoice
                    )
                    OutlinedTextField(
                        value = if (speechState.isListening && speechState.partialTranscript.isNotBlank()) {
                            speechState.partialTranscript
                        } else {
                            state.commandInput
                        },
                        onValueChange = onCommandInputChanged,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("command_input_field"),
                        placeholder = {
                            Text(
                                text = stringResource(id = R.string.command_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = { onSubmitCommand(state.commandInput) }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HudCyan,
                            unfocusedBorderColor = HudOutlineBright
                        ),
                        trailingIcon = {
                            IconButton(
                                onClick = { onSubmitCommand(state.commandInput) },
                                modifier = Modifier.testTag("send_command_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Execute command",
                                    tint = HudCyan
                                )
                            }
                        }
                    )
                }

                AnimatedVisibility(visible = !speechState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = speechState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = HudAmber,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "QUICK VOICE PROMPTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickCommands.forEach { sample ->
                        AssistChip(
                            onClick = {
                                onCommandInputChanged(sample)
                                onSubmitCommand(sample)
                            },
                            label = {
                                Text(
                                    text = sample.removePrefix("Jarvis, "),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = HudSurfaceElevated,
                                labelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, HudOutlineBright)
                        )
                    }
                }
            }
        }

        // 4. AI Action Pipeline & Verification Output
        if (state.lastAiResult != null || state.lastOutcome != null) {
            item {
                val ai = state.lastAiResult
                val outcome = state.lastOutcome
                HudPanelCard(
                    borderColor = when (outcome?.verificationStatus) {
                        VerificationStatus.VERIFIED -> HudEmerald
                        VerificationStatus.BLOCKED, VerificationStatus.FAILED -> HudCrimson
                        else -> HudAmber
                    },
                    modifier = Modifier.testTag("action_pipeline_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ACTION PIPELINE",
                            style = MaterialTheme.typography.labelMedium,
                            color = HudCyan
                        )
                        if (outcome != null) {
                            VerificationBadge(status = outcome.verificationStatus)
                        }
                    }
                    if (ai != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "[Sample AI Preview] Intent: ${ai.intentLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = HudAmber
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = HudObsidian,
                            border = BorderStroke(1.dp, HudOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = ai.structuredJsonPreview,
                                style = MaterialTheme.typography.labelSmall,
                                color = HudCyan,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (outcome != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = outcome.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = outcome.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!outcome.fallbackSettingsAction.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            FilledTonalButton(
                                onClick = { onOpenFallbackSettings(outcome.fallbackSettingsAction) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.OpenInNew,
                                    contentDescription = "Open settings",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Android Settings")
                            }
                        }
                    }
                }
            }
        }

        // 5. Live Device Telemetry Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LIVE DEVICE TELEMETRY",
                        style = MaterialTheme.typography.labelMedium,
                        color = HudCyan
                    )
                    OutlinedButton(onClick = onNavigateToControls) {
                        Text("Manual Panel")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryTile(
                        title = "Battery",
                        value = "${telemetry.batteryPercent}%",
                        subtitle = if (telemetry.isCharging) "Charging" else if (telemetry.powerSaveMode) "Saver On" else "${telemetry.batteryTempC}°C",
                        icon = if (telemetry.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                        accentColor = if (telemetry.batteryPercent < 20) HudCrimson else HudEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToControls
                    )
                    TelemetryTile(
                        title = "Network",
                        value = telemetry.networkType,
                        subtitle = "Wi-Fi: ${telemetry.wifiStatusLabel}",
                        icon = Icons.Default.Wifi,
                        accentColor = if (telemetry.networkConnected) HudCyan else HudAmber,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToControls
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryTile(
                        title = "Bluetooth",
                        value = telemetry.bluetoothStatusLabel,
                        subtitle = if (telemetry.airplaneModeOn) "Airplane ON" else "Radio Ready",
                        icon = Icons.Default.Bluetooth,
                        accentColor = if (telemetry.bluetoothEnabled) HudCobalt else HudAmber,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToControls
                    )
                    TelemetryTile(
                        title = "Brightness",
                        value = "${telemetry.brightnessPercent}%",
                        subtitle = if (telemetry.autoBrightness) "Adaptive" else "Manual",
                        icon = Icons.Default.Brightness6,
                        accentColor = HudCyan,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToControls
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryTile(
                        title = "Media Vol",
                        value = "${telemetry.mediaVolume}/${telemetry.mediaMaxVolume}",
                        subtitle = "Ringer: ${telemetry.ringerModeLabel}",
                        icon = Icons.Default.VolumeUp,
                        accentColor = HudCobalt,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToControls
                    )
                    TelemetryTile(
                        title = "Flashlight",
                        value = when {
                            !telemetry.flashlightAvailable -> "No Flash"
                            telemetry.flashlightOn -> "ON"
                            else -> "OFF"
                        },
                        subtitle = if (telemetry.dndActive) "DND Active" else "DND Off",
                        icon = Icons.Default.FlashlightOn,
                        accentColor = if (telemetry.flashlightOn) HudAmber else HudEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToControls
                    )
                }
            }
        }

        // 6. Recent JARVIS Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RECENT JARVIS ACTIONS",
                    style = MaterialTheme.typography.labelMedium,
                    color = HudCyan
                )
                if (recentLogs.isNotEmpty()) {
                    IconButton(onClick = onClearLogs) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear recent action logs",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (recentLogs.isEmpty()) {
            item {
                HudPanelCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Empty log",
                            tint = HudCyan
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No commands executed yet. Tap the mic or select a quick prompt above to test Jarvis.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(recentLogs.take(15), key = { it.id }) { log ->
                ActionLogRow(log = log)
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ActionLogRow(log: ActionLogEntity) {
    val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
    val statusEnum = runCatching { VerificationStatus.valueOf(log.status) }
        .getOrDefault(VerificationStatus.OPENED_SYSTEM_PANEL)

    HudPanelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${log.source} • $timeText",
                style = MaterialTheme.typography.labelSmall,
                color = HudCyan
            )
            VerificationBadge(status = statusEnum)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = log.commandText,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = log.detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
