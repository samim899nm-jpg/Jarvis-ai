package com.example.ui.screens

import android.Manifest
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ActionCategory
import com.example.model.AllowlistedActionId
import com.example.model.CapturedNotification
import com.example.model.InstalledAppInfo
import com.example.model.StructuredAction
import com.example.ui.components.HudPanelCard
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudEmerald
import com.example.viewmodel.JarvisDashboardState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsAndCommsScreen(
    state: JarvisDashboardState,
    notifications: List<CapturedNotification>,
    onAppQueryChanged: (String) -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onOpenAppSettings: (InstalledAppInfo) -> Unit,
    onReloadApps: () -> Unit,
    onRequestPermission: (String) -> Unit,
    onContactQueryChanged: (String) -> Unit,
    onRequestCall: (String) -> Unit,
    onPrepareSms: (String, String) -> Unit,
    onRequestDirectSms: (String, String) -> Unit,
    onShareText: (String) -> Unit,
    onExecuteAction: (StructuredAction) -> Unit,
    onOpenSystemSettings: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by remember { mutableIntStateOf(0) }
    var inspectedApp by remember { mutableStateOf<InstalledAppInfo?>(null) }

    var smsPhone by remember { mutableStateOf("") }
    var smsBody by remember { mutableStateOf("") }
    var callInput by remember { mutableStateOf("") }
    var shareInput by remember { mutableStateOf("Status update from Jarvis Android Assistant") }

    val filteredApps = remember(state.installedApps, state.appSearchQuery) {
        val q = state.appSearchQuery.trim()
        if (q.isBlank()) state.installedApps
        else state.installedApps.filter {
            it.appName.contains(q, ignoreCase = true) ||
                it.packageName.contains(q, ignoreCase = true)
        }
    }

    val hasContactsPerm = state.permissions.any {
        it.runtimePermission == Manifest.permission.READ_CONTACTS && it.isGranted
    }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedSubTab) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                text = { Text("Apps (${filteredApps.size})") },
                icon = { Icon(Icons.Default.Apps, contentDescription = null) }
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                text = { Text("Comms & Alerts") },
                icon = { Icon(Icons.Default.Chat, contentDescription = null) }
            )
        }

        if (selectedSubTab == 0) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("installed_apps_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = state.appSearchQuery,
                        onValueChange = onAppQueryChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_search_field"),
                        placeholder = { Text("Search installed applications...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                onExecuteAction(
                                    StructuredAction(
                                        actionId = AllowlistedActionId.GO_HOME,
                                        category = ActionCategory.ACCESSIBILITY,
                                        summary = "Return to Home screen"
                                    )
                                )
                            }
                        ) { Text("Home Screen") }
                        FilledTonalButton(
                            onClick = {
                                onExecuteAction(
                                    StructuredAction(
                                        actionId = AllowlistedActionId.OPEN_RECENTS,
                                        category = ActionCategory.ACCESSIBILITY,
                                        summary = "Open Recent Apps"
                                    )
                                )
                            }
                        ) { Text("Recent Apps") }
                        OutlinedButton(onClick = onReloadApps) {
                            Text("Rescan Apps")
                        }
                    }
                }

                items(filteredApps, key = { it.packageName }) { app ->
                    HudPanelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (app.iconBitmap != null) {
                                Image(
                                    bitmap = app.iconBitmap.asImageBitmap(),
                                    contentDescription = "${app.appName} icon",
                                    modifier = Modifier.size(42.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Apps,
                                    contentDescription = app.appName,
                                    tint = HudCyan,
                                    modifier = Modifier.size(42.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${app.packageName} • v${app.versionName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { inspectedApp = app }) {
                                Icon(Icons.Default.Info, contentDescription = "Show ${app.appName} info", tint = HudCyan)
                            }
                            IconButton(onClick = { onOpenAppSettings(app) }) {
                                Icon(Icons.Default.OpenInNew, contentDescription = "Open ${app.appName} settings", tint = HudAmber)
                            }
                            FilledTonalButton(onClick = { onLaunchApp(app) }) {
                                Text("Open")
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("comms_screen_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Quick Communication Apps & Sharesheet
                item {
                    HudPanelCard(borderColor = HudCyan) {
                        Text(
                            text = "COMMUNICATION & SHARESHEET",
                            style = MaterialTheme.typography.labelMedium,
                            color = HudCyan
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    onExecuteAction(
                                        StructuredAction(
                                            actionId = AllowlistedActionId.OPEN_CONTACTS,
                                            category = ActionCategory.COMMUNICATION,
                                            summary = "Open Contacts"
                                        )
                                    )
                                }
                            ) {
                                Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Contacts")
                            }
                            FilledTonalButton(
                                onClick = {
                                    onExecuteAction(
                                        StructuredAction(
                                            actionId = AllowlistedActionId.OPEN_WHATSAPP,
                                            category = ActionCategory.COMMUNICATION,
                                            summary = "Open WhatsApp"
                                        )
                                    )
                                }
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("WhatsApp")
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = shareInput,
                            onValueChange = { shareInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Text for Android Sharesheet") },
                            trailingIcon = {
                                IconButton(onClick = { onShareText(shareInput) }) {
                                    Icon(Icons.Default.Share, contentDescription = "Share via Android Sharesheet", tint = HudCyan)
                                }
                            }
                        )
                    }
                }

                // Contacts & Confirmed Calling
                item {
                    HudPanelCard(borderColor = HudEmerald) {
                        Text(
                            text = "CONFIRMED CALLING & CONTACTS",
                            style = MaterialTheme.typography.labelMedium,
                            color = HudEmerald
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = callInput,
                                onValueChange = { callInput = it },
                                modifier = Modifier.weight(1f),
                                label = { Text("Phone number or contact name") },
                                singleLine = true
                            )
                            Button(
                                onClick = { if (callInput.isNotBlank()) onRequestCall(callInput) }
                            ) {
                                Icon(Icons.Default.Call, contentDescription = "Call", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Call")
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (!hasContactsPerm) {
                            OutlinedButton(
                                onClick = { onRequestPermission(Manifest.permission.READ_CONTACTS) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Grant Contacts Permission to Browse Contacts")
                            }
                        } else {
                            OutlinedTextField(
                                value = state.contactSearchQuery,
                                onValueChange = onContactQueryChanged,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Filter Contacts") },
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            state.contacts.take(6).forEach { contact ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(contact.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            contact.phoneNumber,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(onClick = { onRequestCall(contact.phoneNumber) }) {
                                        Text("Call")
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    OutlinedButton(onClick = { smsPhone = contact.phoneNumber }) {
                                        Text("SMS")
                                    }
                                }
                            }
                        }
                    }
                }

                // SMS Preparation & Confirmed Direct Send
                item {
                    HudPanelCard(borderColor = HudCyan) {
                        Text(
                            text = "PREPARE OR SEND SMS",
                            style = MaterialTheme.typography.labelMedium,
                            color = HudCyan
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = smsPhone,
                            onValueChange = { smsPhone = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Recipient Phone Number") },
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = smsBody,
                            onValueChange = { smsBody = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Message Body") }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPrepareSms(smsPhone, smsBody) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open SMS App")
                            }
                            Button(
                                onClick = { onRequestDirectSms(smsPhone, smsBody) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Confirm & Send")
                            }
                        }
                    }
                }

                // Notification Reader (Gated strictly behind Notification Access)
                item {
                    HudPanelCard(borderColor = HudAmber) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Notifications, contentDescription = null, tint = HudAmber)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "NOTIFICATION READER",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HudAmber
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    onOpenSystemSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                }
                            ) {
                                Text(if (state.telemetry.notificationListenerEnabled) "Manage" else "Enable Access")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (!state.telemetry.notificationListenerEnabled) {
                            Text(
                                text = "Notification Access is disabled. Jarvis never reads notifications unless you explicitly grant Notification Listener access in Android Settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (notifications.isEmpty()) {
                            Text(
                                text = "Notification Listener active — no unread status bar notifications right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            notifications.take(8).forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${item.appLabel} • ${item.title}",
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            onExecuteAction(
                                                StructuredAction(
                                                    actionId = AllowlistedActionId.OPEN_APP,
                                                    category = ActionCategory.APP_CONTROL,
                                                    parameters = mapOf("appName" to item.appLabel),
                                                    summary = "Open ${item.appLabel}"
                                                )
                                            )
                                        }
                                    ) {
                                        Text("Open App")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { inspectedApp = null },
            title = { Text(app.appName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Package: ${app.packageName}")
                    Text("Version: ${app.versionName} (${app.versionCode})")
                    Text("Target SDK: ${app.targetSdk}")
                    Text("Type: ${if (app.isSystemApp) "System / Preinstalled" else "User Installed"}")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLaunchApp(app)
                        inspectedApp = null
                    }
                ) { Text("Launch") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onOpenAppSettings(app)
                        inspectedApp = null
                    }
                ) { Text("App Settings") }
            }
        )
    }
}
