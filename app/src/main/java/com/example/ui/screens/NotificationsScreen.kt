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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CapturedNotification
import com.example.ui.components.HoloTopBar
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationsScreen(
    notifications: List<CapturedNotification>,
    listenerEnabled: Boolean,
    onOpenListenerSettings: () -> Unit,
    onRefresh: () -> Unit,
    onReadAloud: (String) -> Unit,
    onAskAi: (CapturedNotification) -> Unit,
    onDismissOne: (String) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            HoloTopBar(
                title = "Notifications Hub",
                subtitle = if (listenerEnabled) "${notifications.size} active notifications" else "Notification Access Off",
                onBack = onBack,
                trailing = {
                    Row {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("notifications_refresh_btn")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh notifications", tint = palette.accent)
                        }
                        if (notifications.isNotEmpty()) {
                            IconButton(
                                onClick = onClearAll,
                                modifier = Modifier.testTag("notifications_clear_btn")
                            ) {
                                Icon(Icons.Rounded.ClearAll, contentDescription = "Clear all notifications", tint = palette.silver)
                            }
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!listenerEnabled) {
                    item {
                        V3SurfaceCard(accentBorder = true, elevated = true) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = palette.warning)
                                Text("Enable Notification Access", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Grant Notification Access so JARVIS can read alerts aloud, summarize messages, and help triage updates.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = onOpenListenerSettings,
                                modifier = Modifier.fillMaxWidth().testTag("notifications_enable_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Text("Open Notification Access Settings")
                            }
                        }
                    }
                } else if (notifications.isEmpty()) {
                    item {
                        V3SurfaceCard {
                            Text(
                                text = "No active status bar notifications right now.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                        }
                    }
                } else {
                    item {
                        Button(
                            onClick = {
                                val summarySpeech = notifications.take(5).joinToString(". ") { n ->
                                    "From ${n.appLabel}: ${n.title}, ${n.text}"
                                }
                                onReadAloud(summarySpeech)
                            },
                            modifier = Modifier.fillMaxWidth().testTag("notifications_read_all_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentCyan, contentColor = palette.onAccent)
                        ) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Read Top ${notifications.take(5).size} Aloud")
                        }
                    }

                    items(notifications, key = { it.key }) { item ->
                        V3SurfaceCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                V3StatusPill(label = item.appLabel, color = palette.accent)
                                Text(
                                    text = formatNotifTime(item.postTime),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary
                            )
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onReadAloud("${item.appLabel}. ${item.title}. ${item.text}") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.VolumeUp, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Speak")
                                }
                                OutlinedButton(
                                    onClick = { onAskAi(item) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ask AI")
                                }
                                IconButton(onClick = { onDismissOne(item.key) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss notification", tint = palette.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatNotifTime(ts: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ts))
