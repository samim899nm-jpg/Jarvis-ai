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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.AiOrbState
import com.example.ui.components.HoloTopBar
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.ModelManagerUiState

@Composable
fun AboutScreen(
    modelState: ModelManagerUiState,
    installedAppsCount: Int,
    onOpenPermissions: () -> Unit,
    onOpenModelManager: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 740.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HoloTopBar(
                title = "About JARVIS 5.0",
                subtitle = "Architecture, Engines & Platform Boundaries",
                onBack = onBack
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
                        state = AiOrbState.IDLE,
                        audioLevel = 0.15f,
                        size = 112.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "JARVIS 5.0",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        V3StatusPill(
                            label = modelState.activeProviderType.shortName,
                            color = palette.accent
                        )
                        V3StatusPill(
                            label = "$installedAppsCount Apps Indexed",
                            color = palette.accentCyan
                        )
                    }
                }
            }

            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent)
                    Text("Core Capabilities", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "• Multi-Provider AI Gateway (13+ API providers with dynamic model discovery & latency failover)\n" +
                        "• Persistent Cross-Session Memory & Notes Vault (Room SQLite + Encrypted Credentials)\n" +
                        "• Real-Time Two-Way AI Calling, Male & Female Neural TTS, & Multilingual EN/BN/HI Recognition\n" +
                        "• Full PackageManager App Discovery, Multi-Browser Launching, Live Web Search & SAF PDF Viewer",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }

            V3SurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = palette.warning)
                    Text("Honest Android & Provider Boundaries", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "• Android 10+ prevents apps from toggling Wi-Fi, Mobile Data, or Airplane Mode silently; JARVIS opens the exact Settings Panel instead.\n" +
                        "• Android 13+ locks Accessibility for sideloaded APKs until 'Allow restricted settings' is unlocked inside App Info.\n" +
                        "• Device-local Female/Male voices depend on installed system TTS voice packs; Gemini Natural Voice fills gaps when online with a TTS-capable model.\n" +
                        "• AI speed and rate limits are governed by your chosen API key provider and active network connection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenPermissions,
                    modifier = Modifier.weight(1f).testTag("about_permissions_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null)
                    Text(" Permissions")
                }
                OutlinedButton(
                    onClick = onOpenModelManager,
                    modifier = Modifier.weight(1f).testTag("about_models_btn")
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null)
                    Text(" Models")
                }
            }
        }
    }
}
