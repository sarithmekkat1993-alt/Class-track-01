package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ServerConfig
import com.example.data.model.SyncState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.RoleBadge
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.UserStatusPill
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfileSettingsScreen(
    profile: UserProfile,
    config: ServerConfig,
    pendingSyncCount: Int,
    serverStatusMessage: String?,
    isBusy: Boolean,
    currentLang: String,
    syncState: SyncState,
    onToggleLanguage: (String) -> Unit,
    onSaveContact: (String, String) -> Unit,
    onTestServer: (String) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onSyncNow: () -> Unit,
    onTriggerBackup: () -> Unit,
    onSignOut: () -> Unit,
) {
    val s = LocalAppStrings.current
    var name by remember(profile.name) { mutableStateOf(profile.name) }
    var phone by remember(profile.phone) { mutableStateOf(profile.phone) }
    var serverUrl by remember(config.serverUrl) { mutableStateOf(config.serverUrl) }
    val fmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.US) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(18.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(56.dp).clip(CircleShape).background(NavyContainer),
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.name, style = MaterialTheme.typography.titleLarge)
                        Text(profile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RoleBadge(profile.parsedRole)
                            UserStatusPill(profile.parsedStatus)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Translate, null, tint = NavyPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(s.languageLabel, style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(selected = currentLang == "en", onClick = { onToggleLanguage("en") }, label = { Text("English") }, modifier = Modifier.testTag("lang_en_chip"))
                        FilterChip(selected = currentLang == "ml", onClick = { onToggleLanguage("ml") }, label = { Text("മലയാളം") }, modifier = Modifier.testTag("lang_ml_chip"))
                    }
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Dns, null, tint = NavyPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Local VPN Server & Sync", style = MaterialTheme.typography.titleMedium)
                        }
                        SyncStatusPill(syncState)
                    }

                    Text(
                        text = if (config.usesRemoteVpnServer) {
                            val last = if (config.lastSyncMs > 0L) fmt.format(Date(config.lastSyncMs)) else "Never"
                            "Connected mode • Queued offline: $pendingSyncCount • Last sync: $last"
                        } else {
                            "On-Device Local Mode (Room SQLite). Enter your college WireGuard/LAN server URL below to sync across phones."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("VPN / LAN Server URL") },
                        placeholder = { Text("http://10.8.0.1:8080") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_server_url_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onSaveServerUrl(serverUrl) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Save URL") }
                        Button(
                            onClick = { onTestServer(serverUrl) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("profile_test_server_button"),
                        ) { Text("Test Connection") }
                    }

                    if (!serverStatusMessage.isNullOrBlank()) {
                        Text(
                            text = serverStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (serverStatusMessage.startsWith("Connected") || serverStatusMessage.startsWith("Saved") || serverStatusMessage.startsWith("Switched")) {
                                EmeraldPositive
                            } else {
                                CrimsonAlert
                            },
                        )
                    }

                    if (config.usesRemoteVpnServer) {
                        Button(
                            onClick = onSyncNow,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPositive),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sync_now_button"),
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (pendingSyncCount > 0) "Sync Now ($pendingSyncCount queued)" else "Sync Now")
                        }
                    }

                    if (profile.parsedRole == UserRole.ADMIN && config.usesRemoteVpnServer) {
                        OutlinedButton(
                            onClick = onTriggerBackup,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("server_backup_button"),
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Backup College Server")
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Account Details", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(s.fullName) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(s.phoneNumber) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { onSaveContact(name, phone) },
                        enabled = name.trim().length >= 2,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(s.save) }
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, null, tint = NavyPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Local Security Architecture", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "• Institution: ${s.collegeName}\n• On-device Room SQLite storage (100% offline-ready)\n• PBKDF2 / scrypt salted password hashing\n• Server-side RBAC + immutable mark audit trail\n• Works privately over WireGuard / OpenVPN / Tailscale",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                border = BorderStroke(1.dp, CrimsonAlert),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CrimsonAlert)
                Spacer(Modifier.width(8.dp))
                Text(s.signOut, color = CrimsonAlert)
            }
        }
    }
}
