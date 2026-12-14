package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.DeviceTelemetry
import com.example.services.JarvisTaskNotifier
import com.example.ui.components.V3SectionHeader
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette

private data class JarvisCapabilityItem(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val isActive: Boolean,
    val requirementLabel: String,
    val permissionIdToEnable: String,
    val runtimePermission: String? = null
)

@Composable
fun CapabilitiesScreen(
    telemetry: DeviceTelemetry,
    hasConfiguredApiKey: Boolean,
    alwaysListenEnabled: Boolean,
    fileAccessAcknowledged: Boolean,
    onRefresh: () -> Unit,
    onOpenExactSettings: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenModelSetup: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val notifGranted = JarvisTaskNotifier.hasNotificationPermission(context)
    val overlayGranted = Settings.canDrawOverlays(context)

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefresh() }

    val items = listOf(
        JarvisCapabilityItem(
            id = "ai_chat",
            title = "AI Chat & File Q&A",
            description = "Ask questions, write & explain code, and analyze files with Gemini.",
            icon = Icons.Rounded.ChatBubbleOutline,
            isActive = hasConfiguredApiKey,
            requirementLabel = if (hasConfiguredApiKey) "Gemini connected" else "Needs Gemini API key",
            permissionIdToEnable = "api_key"
        ),
        JarvisCapabilityItem(
            id = "chat_voice",
            title = "Inline Chat Voice Dictation",
            description = "Speak directly into the current chat without switching away to Voice Orb.",
            icon = Icons.Rounded.Mic,
            isActive = micGranted,
            requirementLabel = if (micGranted) "Microphone ready" else "Needs Microphone permission",
            permissionIdToEnable = "record_audio",
            runtimePermission = Manifest.permission.RECORD_AUDIO
        ),
        JarvisCapabilityItem(
            id = "always_listen",
            title = "Always Listen Background Voice",
            description = "Continuous voice service with heads-up replies and 1-tap Stop in notifications.",
            icon = Icons.Rounded.GraphicEq,
            isActive = micGranted && notifGranted && alwaysListenEnabled,
            requirementLabel = when {
                !micGranted -> "Needs Microphone permission"
                !notifGranted -> "Needs Notification permission"
                !alwaysListenEnabled -> "Turn on Always Listen in Settings"
                else -> "Running with notification controls"
            },
            permissionIdToEnable = if (!micGranted) "record_audio" else "post_notifications",
            runtimePermission = when {
                !micGranted -> Manifest.permission.RECORD_AUDIO
                !notifGranted && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU ->
                    Manifest.permission.POST_NOTIFICATIONS
                else -> null
            }
        ),
        JarvisCapabilityItem(
            id = "floating_orb",
            title = "Floating Assistant Over Other Apps",
            description = "Mini assistant bubble for quick questions and screen help anywhere.",
            icon = Icons.Rounded.Layers,
            isActive = overlayGranted,
            requirementLabel = if (overlayGranted) "Overlay granted" else "Needs Display over other apps",
            permissionIdToEnable = "overlay"
        ),
        JarvisCapabilityItem(
            id = "screen_automation",
            title = "On-Screen Multi-Step Automation",
            description = "Navigate apps, scroll, read safe screen context, and paste text on request.",
            icon = Icons.Rounded.AccessibilityNew,
            isActive = telemetry.accessibilityEnabled,
            requirementLabel = if (telemetry.accessibilityEnabled) "Accessibility active" else "Needs Accessibility Service",
            permissionIdToEnable = "accessibility"
        ),
        JarvisCapabilityItem(
            id = "alerts_reminders",
            title = "Heads-Up Replies & Reminders",
            description = "Receive instant notifications when background replies or reminders complete.",
            icon = Icons.Rounded.NotificationsActive,
            isActive = notifGranted,
            requirementLabel = if (notifGranted) "Notifications allowed" else "Needs Notification permission",
            permissionIdToEnable = "post_notifications",
            runtimePermission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.POST_NOTIFICATIONS
            } else null
        ),
        JarvisCapabilityItem(
            id = "vision_docs",
            title = "Photo & Document Analysis",
            description = "Attach photos via Android Photo Picker or code/text files directly in Chat.",
            icon = Icons.Rounded.PhotoCamera,
            isActive = hasConfiguredApiKey && fileAccessAcknowledged,
            requirementLabel = if (fileAccessAcknowledged) "Media picker ready" else "Ready to use picker",
            permissionIdToEnable = "permissions"
        ),
        JarvisCapabilityItem(
            id = "coding_studio",
            title = "Coding & Web Assistant",
            description = "Generate, debug, highlight, copy, and preview HTML/Kotlin/Python code.",
            icon = Icons.Rounded.Code,
            isActive = hasConfiguredApiKey,
            requirementLabel = if (hasConfiguredApiKey) "Active" else "Needs Gemini API key",
            permissionIdToEnable = "api_key"
        )
    )

    val activeItems = items.filter { it.isActive }
    val setupItems = items.filterNot { it.isActive }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("capabilities_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = palette.textPrimary
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "Capabilities",
                                style = MaterialTheme.typography.headlineSmall,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "See what is ready now and enable optional abilities",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                    V3StatusPill(
                        label = "${activeItems.size}/${items.size} Active",
                        color = palette.accent
                    )
                }
            }

            if (activeItems.isNotEmpty()) {
                item {
                    V3SectionHeader(title = "Active Now")
                }
                items(activeItems, key = { "active_${it.id}" }) { cap ->
                    V3SurfaceCard(
                        modifier = Modifier.fillMaxWidth().testTag("cap_active_${cap.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(cap.icon, contentDescription = null, tint = palette.accent)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cap.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.textPrimary
                                )
                                Text(
                                    text = cap.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Active",
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (setupItems.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    V3SectionHeader(title = "Needs Setup")
                }
                items(setupItems, key = { "setup_${it.id}" }) { cap ->
                    V3SurfaceCard(
                        accentBorder = true,
                        modifier = Modifier.fillMaxWidth().testTag("cap_setup_${cap.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(cap.icon, contentDescription = null, tint = palette.warning)
                                Column {
                                    Text(
                                        text = cap.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = cap.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = cap.requirementLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.warning
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    when (cap.permissionIdToEnable) {
                                        "api_key" -> onOpenModelSetup()
                                        "permissions" -> onOpenPermissions()
                                        else -> {
                                            if (!cap.runtimePermission.isNullOrBlank()) {
                                                runtimeLauncher.launch(cap.runtimePermission)
                                            } else {
                                                onOpenExactSettings(cap.permissionIdToEnable)
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("cap_enable_${cap.id}"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accent,
                                    contentColor = palette.onAccent
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }

            item {
                V3SurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenExactSettings("battery_optimization") }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = palette.accentCyan)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Background Reliability",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Tap to open battery optimization settings if Android stops Always Listen in the background.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
