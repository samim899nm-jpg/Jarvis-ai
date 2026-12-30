package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.ContactItem
import com.example.ui.components.HoloTopBar
import com.example.ui.components.V3StatusPill
import com.example.ui.components.V3SurfaceCard
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun ContactsCallingScreen(
    contacts: List<ContactItem>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onRefreshContacts: () -> Unit,
    onCallTarget: (String) -> Unit,
    onPrepareSms: (phone: String, body: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current

    var hasContactsPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val contactsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPerm = granted
        if (granted) onRefreshContacts()
    }

    var dialInput by remember { mutableStateOf("") }
    var smsTarget by remember { mutableStateOf<ContactItem?>(null) }
    var smsBody by remember { mutableStateOf("") }

    LaunchedEffect(hasContactsPerm) {
        if (hasContactsPerm && contacts.isEmpty()) {
            onRefreshContacts()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            HoloTopBar(
                title = "Contacts & Calling",
                subtitle = "${contacts.size} synced contacts • Confirmed Dialing & SMS",
                onBack = onBack,
                trailing = {
                    IconButton(
                        onClick = onRefreshContacts,
                        modifier = Modifier.testTag("contacts_refresh_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Contacts", tint = palette.accent)
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Direct Number Dialpad Card
                item {
                    V3SurfaceCard(elevated = true, accentBorder = true) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Dialpad, contentDescription = null, tint = palette.accentCyan)
                            Text("Quick Dial or Message", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = dialInput,
                            onValueChange = { dialInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contacts_dial_input"),
                            placeholder = { Text("Enter phone number or contact name...") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val target = dialInput.trim()
                                    if (target.isNotBlank()) onCallTarget(target)
                                },
                                enabled = dialInput.isNotBlank(),
                                modifier = Modifier.weight(1f).testTag("contacts_direct_call_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Call")
                            }
                            OutlinedButton(
                                onClick = {
                                    val target = dialInput.trim()
                                    if (target.isNotBlank()) {
                                        smsTarget = ContactItem("manual", target, target)
                                        smsBody = ""
                                    }
                                },
                                enabled = dialInput.isNotBlank(),
                                modifier = Modifier.weight(1f).testTag("contacts_direct_sms_btn")
                            ) {
                                Icon(Icons.Rounded.Sms, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("SMS")
                            }
                        }
                    }
                }

                if (!hasContactsPerm) {
                    item {
                        V3SurfaceCard(accentBorder = true) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Contacts, contentDescription = null, tint = palette.warning)
                                Text("Contacts Access Needed", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Grant Read Contacts permission to browse people and match voice commands like \"Call Mom\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
                                modifier = Modifier.fillMaxWidth().testTag("contacts_grant_perm_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Text("Allow Contacts Access")
                            }
                        }
                    }
                } else {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contacts_search_input"),
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            placeholder = { Text("Search contacts by name or number...") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }

                    if (contacts.isEmpty()) {
                        item {
                            V3SurfaceCard {
                                Text(
                                    text = if (searchQuery.isBlank()) "No contacts found on this device." else "No contacts match \"$searchQuery\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    } else {
                        items(contacts, key = { "${it.id}_${it.phoneNumber}" }) { contact ->
                            V3SurfaceCard(contentPadding = PaddingValues(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = contact.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = contact.phoneNumber,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(onClick = { onCallTarget(contact.phoneNumber) }) {
                                            Icon(Icons.Rounded.Call, contentDescription = "Call ${contact.name}", tint = palette.accent)
                                        }
                                        IconButton(onClick = {
                                            smsTarget = contact
                                            smsBody = ""
                                        }) {
                                            Icon(Icons.Rounded.Sms, contentDescription = "SMS ${contact.name}", tint = palette.accentCyan)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    smsTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { smsTarget = null },
            containerColor = palette.surface,
            title = { Text("Compose SMS to ${target.name}", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    V3StatusPill(label = target.phoneNumber, color = palette.accentCyan)
                    OutlinedTextField(
                        value = smsBody,
                        onValueChange = { smsBody = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Type message...") },
                        maxLines = 4
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPrepareSms(target.phoneNumber, smsBody.trim())
                        smsTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) { Text("Open Messages") }
            },
            dismissButton = {
                TextButton(onClick = { smsTarget = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }
}
