package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.services.JarvisTaskNotifier
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette

internal fun areSystemAnimationsRemoved(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

@Composable
fun PermissionOnboardingScreen(
    fileAccessAcknowledged: Boolean,
    onAcknowledgeFileAccess: () -> Unit,
    onContinue: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduceMotion = remember(context) { areSystemAnimationsRemoved(context) }

    var refreshTick by remember { mutableIntStateOf(0) }
    var notifPromptAttempted by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micAllowed = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }
    val notificationsAllowed = remember(refreshTick) {
        JarvisTaskNotifier.hasNotificationPermission(context)
    }
    val overlayAllowed = remember(refreshTick) {
        Settings.canDrawOverlays(context)
    }
    val mediaAllowed = fileAccessAcknowledged

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifPromptAttempted = !granted
        refreshTick++
    }

    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshTick++ }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) {
        onAcknowledgeFileAccess()
        refreshTick++
    }

    val skippedWarnings = buildList {
        if (!micAllowed) add("voice input")
        if (!notificationsAllowed) add("reply & reminder alerts")
        if (!overlayAllowed) add("floating assistant orb")
        if (!mediaAllowed) add("photo/file attachments")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.onboarding_permissions_title),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary
            )
            Text(
                text = "Allow the core access Jarvis needs. Every item is optional right now—you can review or change any permission later in Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )

            MainPermissionCard(
                title = "Microphone",
                reason = "Listen to your voice commands and inline chat dictation.",
                icon = Icons.Rounded.Mic,
                allowed = micAllowed,
                reduceMotion = reduceMotion,
                cardTag = "perm_onboarding_card_mic",
                buttonTag = "perm_onboarding_allow_mic",
                onAllow = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        refreshTick++
                    }
                }
            )

            MainPermissionCard(
                title = "Notifications",
                reason = "Deliver background AI replies, reminders, and Always Listen controls.",
                icon = Icons.Rounded.NotificationsActive,
                allowed = notificationsAllowed,
                reduceMotion = reduceMotion,
                cardTag = "perm_onboarding_card_notifications",
                buttonTag = "perm_onboarding_allow_notifications",
                onAllow = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifPromptAttempted) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        runCatching {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                            } else {
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                )
                            }
                            overlayLauncher.launch(intent)
                        }
                    }
                }
            )

            MainPermissionCard(
                title = "Display Over Other Apps",
                reason = "Show the floating Jarvis assistant bubble on top of other apps.",
                icon = Icons.Rounded.Layers,
                allowed = overlayAllowed,
                reduceMotion = reduceMotion,
                cardTag = "perm_onboarding_card_overlay",
                buttonTag = "perm_onboarding_allow_overlay",
                onAllow = {
                    runCatching {
                        overlayLauncher.launch(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }
                }
            )

            MainPermissionCard(
                title = "Media & Chosen Files",
                reason = "Share images and documents you pick using Android's secure picker.",
                icon = Icons.Rounded.FolderOpen,
                allowed = mediaAllowed,
                reduceMotion = reduceMotion,
                cardTag = "perm_onboarding_card_media",
                buttonTag = "perm_onboarding_allow_media",
                onAllow = {
                    onAcknowledgeFileAccess()
                    runCatching {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                }
            )

            if (skippedWarnings.isNotEmpty()) {
                V3SurfaceCard(
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Skipped permissions stay non-blocking. Features currently limited until allowed: ${skippedWarnings.joinToString(", ")}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("perm_onboarding_continue_btn"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Continue")
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun MainPermissionCard(
    title: String,
    reason: String,
    icon: ImageVector,
    allowed: Boolean,
    reduceMotion: Boolean,
    cardTag: String,
    buttonTag: String,
    onAllow: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val allowedGreen = Color(0xFF16A34A)

    val containerColor = if (reduceMotion) {
        if (allowed) allowedGreen.copy(alpha = 0.16f) else palette.surface
    } else {
        animateColorAsState(
            targetValue = if (allowed) allowedGreen.copy(alpha = 0.16f) else palette.surface,
            animationSpec = tween(durationMillis = 280),
            label = "permCardBg"
        ).value
    }

    val borderColor = if (reduceMotion) {
        if (allowed) allowedGreen.copy(alpha = 0.65f) else palette.border
    } else {
        animateColorAsState(
            targetValue = if (allowed) allowedGreen.copy(alpha = 0.65f) else palette.border,
            animationSpec = tween(durationMillis = 280),
            label = "permCardBorder"
        ).value
    }

    val badgeScale = if (reduceMotion) {
        1f
    } else {
        animateFloatAsState(
            targetValue = if (allowed) 1f else 0.9f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "permCheckScale"
        ).value
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTag),
        color = containerColor,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (allowed) allowedGreen.copy(alpha = 0.22f)
                        else palette.accent.copy(alpha = 0.14f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (allowed) allowedGreen else palette.accent,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (allowed) "Allowed" else "Not allowed",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (allowed) allowedGreen else palette.warning
                )
            }

            if (allowed) {
                if (reduceMotion) {
                    AllowedBadge(allowedGreen = allowedGreen, scale = 1f)
                } else {
                    AnimatedVisibility(
                        visible = true,
                        enter = scaleIn(
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                        ) + fadeIn()
                    ) {
                        AllowedBadge(allowedGreen = allowedGreen, scale = badgeScale)
                    }
                }
            } else {
                Button(
                    onClick = onAllow,
                    modifier = Modifier.testTag(buttonTag),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Allow")
                }
            }
        }
    }
}

@Composable
private fun AllowedBadge(allowedGreen: Color, scale: Float) {
    Row(
        modifier = Modifier
            .scale(scale)
            .clip(RoundedCornerShape(12.dp))
            .background(allowedGreen.copy(alpha = 0.2f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = "Allowed",
            tint = allowedGreen,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "Allowed",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = allowedGreen
        )
    }
}
