package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.JarvisUserPreferences
import com.example.model.AiOrbState
import com.example.services.FloatingOverlayState
import com.example.ui.components.HoloTopBar
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun FloatingAssistantScreen(
    prefs: JarvisUserPreferences,
    overlayState: FloatingOverlayState,
    hasOverlayPermission: Boolean,
    accessibilityEnabled: Boolean,
    onToggleOverlay: () -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfoRestricted: () -> Unit,
    onOpenAiCall: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HoloTopBar(
                title = "Floating Assistant",
                subtitle = "Holographic Orb Over Any App",
                onBack = onBack,
                trailing = {
                    V3StatusPill(
                        label = if (overlayState.isRunning) "Active" else "Standby",
                        color = if (overlayState.isRunning) palette.success else palette.textMuted
                    )
                }
            )

            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                elevated = true,
                accentBorder = true,
                contentPadding = PaddingValues(18.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    JarvisAiOrb(
                        state = if (overlayState.isRunning) AiOrbState.SPEAKING else AiOrbState.IDLE,
                        audioLevel = if (overlayState.isRunning) 0.48f else 0.1f,
                        quality = prefs.animationQuality,
                        size = 128.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = overlayState.lastStatus.ifBlank { "Floating holographic bubble ready" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Floating Orb", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text(
                                text = "Drag anywhere, expand quick chat, open apps, or jump straight into AI Call.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        Switch(
                            checked = overlayState.isRunning,
                            onCheckedChange = { onToggleOverlay() },
                            modifier = Modifier.testTag("floating_assistant_switch")
                        )
                    }
                }
            }

            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = palette.accentCyan)
                        Text("Display Over Other Apps", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    V3StatusPill(
                        label = if (hasOverlayPermission) "Granted" else "Required",
                        color = if (hasOverlayPermission) palette.success else palette.warning
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (!hasOverlayPermission) {
                    Button(
                        onClick = onOpenOverlayPermission,
                        modifier = Modifier.fillMaxWidth().testTag("floating_grant_overlay_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Grant Overlay Permission")
                    }
                }
            }

            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = palette.accent)
                        Text("On-Screen Context & Control", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    V3StatusPill(
                        label = if (accessibilityEnabled) "Connected" else "Optional",
                        color = if (accessibilityEnabled) palette.success else palette.textMuted
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Allows the floating Orb to read active UI text, tap controls, scroll, and assist inside any open app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenAppInfoRestricted,
                        modifier = Modifier.weight(1f)
                    ) { Text("App Info") }
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier.weight(1f).testTag("floating_acc_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentCyan, contentColor = palette.onAccent)
                    ) { Text("Accessibility") }
                }
            }

            Button(
                onClick = onOpenAiCall,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("floating_open_call_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = palette.surfaceElevated, contentColor = palette.accentCyan)
            ) {
                Icon(Icons.Rounded.Call, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Test Direct AI Call Screen")
            }
        }
    }
}
