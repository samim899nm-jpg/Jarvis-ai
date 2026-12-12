package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.avatar.CartoonAvatar2D
import com.example.avatar.CartoonAvatarBadge
import com.example.model.AssistantLanguage
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarState
import com.example.model.DeviceTelemetry
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.VoiceReactorButton
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudEmerald
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalJarvisTheme
import com.example.voice.FemaleVoiceUiState

private data class ExploreTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val action: () -> Unit
)

@Composable
fun HomeDashboardScreen(
    commandInput: String,
    telemetry: DeviceTelemetry,
    voiceState: FemaleVoiceUiState,
    avatarState: AvatarState,
    avatarConfig: AvatarAppearanceConfig,
    geminiHealthMessage: String,
    isTestingGemini: Boolean,
    overlayRunning: Boolean,
    savedKeyCount: Int = 0,
    liteModeEnabled: Boolean = true,
    onCommandChanged: (String) -> Unit,
    onSubmitCommand: (String) -> Unit,
    onToggleVoice: () -> Unit,
    onToggleFloatingOverlay: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onOpenSubjectChat: (subject: String, lang: AssistantLanguage?) -> Unit,
    onStartVoiceCall: () -> Unit,
    onVerifyGemini: () -> Unit,
    onOpenAppInfo: () -> Unit = {},
    onNavigateRoute: (String) -> Unit,
    onAvatarTapped: () -> Unit
) {
    val theme = LocalJarvisTheme.current
    val isDark = LocalIsDarkTheme.current

    val exploreTiles = listOf(
        ExploreTile(
            title = "General AI",
            subtitle = "Ask Gemini anything",
            icon = Icons.AutoMirrored.Filled.Chat,
            accent = theme.primaryNeon,
            action = { onOpenSubjectChat("General", null) }
        ),
        ExploreTile(
            title = "Coding Studio",
            subtitle = "11 languages + HTML",
            icon = Icons.Default.Code,
            accent = theme.secondaryNeon,
            action = { onNavigateRoute("coding") }
        ),
        ExploreTile(
            title = "Vision & OCR",
            subtitle = "Camera & Screen AI",
            icon = Icons.Default.Visibility,
            accent = theme.tertiaryNeon,
            action = { onNavigateRoute("vision") }
        ),
        ExploreTile(
            title = "Device Control",
            subtitle = "System & Quick Apps",
            icon = Icons.Default.Tune,
            accent = Color(0xFF00E5FF),
            action = { onNavigateRoute("device") }
        ),
        ExploreTile(
            title = "Bengali Tutor",
            subtitle = "বাংলায় কথা বলুন",
            icon = Icons.Default.Translate,
            accent = Color(0xFFFF6D00),
            action = { onOpenSubjectChat("Bengali", AssistantLanguage.BENGALI) }
        ),
        ExploreTile(
            title = "Mathematics",
            subtitle = "Step-by-step solver",
            icon = Icons.Default.Calculate,
            accent = Color(0xFF39FF14),
            action = { onOpenSubjectChat("Mathematics", null) }
        ),
        ExploreTile(
            title = "Physics & Sci",
            subtitle = "Concepts & formulas",
            icon = Icons.Default.Science,
            accent = Color(0xFFB388FF),
            action = { onOpenSubjectChat("Physics", null) }
        ),
        ExploreTile(
            title = "Biology",
            subtitle = "Life & medical guide",
            icon = Icons.Default.Biotech,
            accent = Color(0xFF00FFA3),
            action = { onOpenSubjectChat("Biology", null) }
        ),
        ExploreTile(
            title = "English Guide",
            subtitle = "Grammar & writing",
            icon = Icons.Default.MenuBook,
            accent = Color(0xFF38BDF8),
            action = { onOpenSubjectChat("English", AssistantLanguage.ENGLISH) }
        ),
        ExploreTile(
            title = "Web Assistant",
            subtitle = "Browse & summarize",
            icon = Icons.Default.Language,
            accent = Color(0xFFFFC400),
            action = { onNavigateRoute("browser") }
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Branded Modern Header (inspired by buildHome() in MainActivity_9b607115.java)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                CartoonAvatarBadge(
                    avatarState = avatarState,
                    appearance = avatarConfig,
                    size = 48.dp,
                    modifier = Modifier.clickable { onNavigateRoute("avatar") }
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Jarvis AI",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (liteModeEnabled) "Female AI Robot • Gemini Lite" else "Female AI Robot • Gemini Pro",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.primaryNeon
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onStartVoiceCall,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(theme.primaryNeon.copy(alpha = 0.14f))
                        .testTag("home_voice_call_btn")
                ) {
                    Icon(Icons.Default.Call, contentDescription = "Start Voice Call", tint = theme.primaryNeon)
                }
                IconButton(
                    onClick = onToggleDarkMode,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(theme.secondaryNeon.copy(alpha = 0.14f))
                        .testTag("home_theme_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Toggle Dark or Light Mode",
                        tint = theme.secondaryNeon
                    )
                }
            }
        }

        // Active Gemini Status Card (like AI Teacher Pro active model banner)
        NeonGlassCard(
            borderColor = theme.secondaryNeon,
            cornerRadius = 22.dp,
            modifier = Modifier.clickable { onVerifyGemini() }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(theme.primaryNeon, theme.secondaryNeon)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isTestingGemini) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = Color.Black
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Gemini Engine",
                            tint = Color.Black,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Gemini AI Engine",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = geminiHealthMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = theme.primaryNeon.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, theme.primaryNeon.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .clickable { onNavigateRoute("settings") }
                        .testTag("home_manage_keys_pill")
                ) {
                    Text(
                        text = if (savedKeyCount > 0) "Keys ($savedKeyCount)" else "Add Key",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.primaryNeon,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (!telemetry.accessibilityEnabled) {
            NeonGlassCard(
                borderColor = HudAmber,
                cornerRadius = 18.dp,
                modifier = Modifier
                    .clickable { onOpenAppInfo() }
                    .testTag("home_restricted_fix_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Accessibility Restricted on Android 13?",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HudAmber
                        )
                        Text(
                            text = "Tap to open App Info -> ⋮ Menu -> 'Allow restricted settings', then enable Accessibility.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "FIX",
                        style = MaterialTheme.typography.labelMedium,
                        color = HudAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Background Floating Vision HUD Toggle Card
        NeonGlassCard(
            borderColor = if (overlayRunning) HudEmerald else theme.tertiaryNeon,
            cornerRadius = 20.dp,
            modifier = Modifier
                .clickable { onToggleFloatingOverlay() }
                .testTag("home_floating_hud_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = "Floating Vision HUD",
                        tint = if (overlayRunning) HudEmerald else theme.tertiaryNeon
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Background Vision Floating Orb",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (overlayRunning) {
                                "Active over all apps • Voice, Screen Read & Code Fix Ready"
                            } else {
                                "Tap to hover JARVIS Vision & Coding Fix over other apps"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
                Text(
                    text = if (overlayRunning) "ON" else "START",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (overlayRunning) HudEmerald else theme.tertiaryNeon,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 2D Animated Cartoon Female AI Avatar Hero Card + Instant Command Input
        NeonGlassCard(cornerRadius = 24.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                theme.primaryNeon.copy(alpha = 0.14f),
                                theme.bgTop.copy(alpha = if (isDark) 0.72f else 0.12f)
                            )
                        )
                    )
            ) {
                CartoonAvatar2D(
                    avatarState = avatarState,
                    lipSyncLevel = voiceState.liveLipSyncLevel,
                    appearance = avatarConfig,
                    onToggleFullscreen = { onNavigateRoute("avatar") },
                    onAvatarTapped = onAvatarTapped,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VoiceReactorButton(
                    isListening = voiceState.isListening,
                    rmsLevel = voiceState.rmsLevel,
                    onClick = onToggleVoice
                )
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = onCommandChanged,
                    label = { Text("Ask Gemini or control phone...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSubmitCommand(commandInput) }),
                    shape = RoundedCornerShape(18.dp),
                    trailingIcon = {
                        IconButton(
                            onClick = { onSubmitCommand(commandInput) },
                            modifier = Modifier.testTag("home_send_command_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send command",
                                tint = theme.primaryNeon
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_command_input")
                )
            }
            if (voiceState.partialTranscript.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Listening: \"${voiceState.partialTranscript}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = HudEmerald
                )
            }
        }

        // Explore Capabilities & Subjects (2-Column Neon Rainbow Grid from MainActivity_9b607115.java)
        Text(
            text = "Explore Assistant Modes",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        exploreTiles.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { tile ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 116.dp)
                            .clickable(onClick = tile.action)
                            .testTag("explore_tile_${tile.title.lowercase().replace(" ", "_")}"),
                        shape = RoundedCornerShape(22.dp),
                        color = if (isDark) theme.glassTint.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.92f),
                        border = BorderStroke(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(tile.accent, tile.accent.copy(alpha = 0.35f), Color.White.copy(alpha = 0.45f))
                            )
                        ),
                        tonalElevation = 4.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tile.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = tile.icon,
                                    contentDescription = tile.title,
                                    tint = tile.accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = tile.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tile.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // Compact Telemetry Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeonGlassCard(
                borderColor = theme.primaryNeon,
                cornerRadius = 18.dp,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onNavigateRoute("device") }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = theme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("${telemetry.batteryPercent}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(if (telemetry.isCharging) "Charging" else "Battery", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            NeonGlassCard(
                borderColor = theme.secondaryNeon,
                cornerRadius = 18.dp,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onNavigateRoute("device") }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = theme.secondaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(telemetry.networkType, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(telemetry.wifiStatusLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(76.dp))
    }
}
