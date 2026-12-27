package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ServerConfig
import com.example.data.model.UserProfile
import com.example.data.model.UserStatus
import com.example.ui.components.LanguageToggleChip
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyPrimary

private enum class AuthMode { SIGN_IN, REGISTER_TEACHER, SETUP_ADMIN }

@Composable
fun AuthScreen(
    config: ServerConfig,
    hasAnyUsers: Boolean,
    serverNeedsSetup: Boolean?,
    serverStatusMessage: String?,
    authError: String?,
    isBusy: Boolean,
    currentLang: String,
    onToggleLanguage: (String) -> Unit,
    onTestServer: (String) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onLogin: (email: String, password: String) -> Unit,
    onRegisterTeacher: (name: String, email: String, phone: String, password: String) -> Unit,
    onSetupAdmin: (name: String, email: String, phone: String, password: String) -> Unit,
    onClearError: () -> Unit,
) {
    val s = LocalAppStrings.current
    val needsSetup = serverNeedsSetup ?: (!config.usesRemoteVpnServer && !hasAnyUsers)
    var mode by remember(needsSetup) {
        mutableStateOf(if (needsSetup) AuthMode.SETUP_ADMIN else AuthMode.SIGN_IN)
    }

    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var showServerConfig by remember { mutableStateOf(false) }
    var serverUrlInput by remember(config.serverUrl) { mutableStateOf(config.serverUrl) }

    LaunchedEffect(mode) { onClearError() }

    val previewHero = if (LocalInspectionMode.current) painterResource(R.drawable.img_college_hero) else null
    val previewLogo = if (LocalInspectionMode.current) painterResource(R.drawable.ic_classtrack_logo) else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NavyDeep, NavyPrimary, MaterialTheme.colorScheme.background)
                )
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().widthIn(max = 540.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = R.drawable.ic_classtrack_logo,
                        contentDescription = "Class Track logo",
                        placeholder = previewLogo,
                        error = previewLogo,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(s.appName, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(s.collegeLocation, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                    }
                }
                LanguageToggleChip(currentLang = currentLang, onToggle = onToggleLanguage)
            }

            Spacer(Modifier.height(18.dp))

            Surface(
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().widthIn(max = 540.dp),
            ) {
                Column {
                    Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 7.5f)) {
                        AsyncImage(
                            model = R.drawable.img_college_hero,
                            contentDescription = "Dr. Ambedkar College Pattambi illustration",
                            placeholder = previewHero,
                            error = previewHero,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(s.collegeName, style = MaterialTheme.typography.labelLarge, color = EmeraldPositive, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(4.dp))
                        Text(s.appName, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FeatureHighlight(Icons.Filled.Storage, "Local SQLite", Modifier.weight(1f))
                            FeatureHighlight(Icons.Filled.Dns, "LAN / VPN Sync", Modifier.weight(1f))
                            FeatureHighlight(Icons.Filled.Security, "Audit RBAC", Modifier.weight(1f))
                        }

                        Spacer(Modifier.height(14.dp))

                        // Mode chip bar
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        ) {
                            FilterChip(
                                selected = mode == AuthMode.SIGN_IN,
                                onClick = { mode = AuthMode.SIGN_IN },
                                label = { Text("Sign In") },
                                modifier = Modifier.testTag("mode_sign_in_chip"),
                            )
                            FilterChip(
                                selected = mode == AuthMode.REGISTER_TEACHER,
                                onClick = { mode = AuthMode.REGISTER_TEACHER },
                                label = { Text("Teacher Sign Up") },
                                modifier = Modifier.testTag("mode_register_chip"),
                            )
                            if (needsSetup) {
                                FilterChip(
                                    selected = mode == AuthMode.SETUP_ADMIN,
                                    onClick = { mode = AuthMode.SETUP_ADMIN },
                                    label = { Text("Setup Admin") },
                                    leadingIcon = { Icon(Icons.Filled.AdminPanelSettings, null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("mode_setup_admin_chip"),
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        if (mode == AuthMode.SETUP_ADMIN) {
                            Surface(
                                color = EmeraldContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "First-time setup: create the Super Admin account for ${if (config.usesRemoteVpnServer) "your Local VPN server" else "this device"}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NavyDeep,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        }

                        if (mode != AuthMode.SIGN_IN) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text(s.fullName) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("auth_name_input"),
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text(s.phoneNumber) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.fillMaxWidth().testTag("auth_phone_input"),
                            )
                            Spacer(Modifier.height(10.dp))
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                        )
                        Spacer(Modifier.height(10.dp))

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                        )

                        if (authError != null) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = CrimsonContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = authError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                when (mode) {
                                    AuthMode.SIGN_IN -> onLogin(email, password)
                                    AuthMode.REGISTER_TEACHER -> onRegisterTeacher(name, email, phone, password)
                                    AuthMode.SETUP_ADMIN -> onSetupAdmin(name, email, phone, password)
                                }
                            },
                            enabled = !isBusy && email.contains("@") && password.length >= 6 &&
                                (mode == AuthMode.SIGN_IN || name.trim().length >= 2),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("auth_submit_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Please wait...")
                            } else {
                                Text(
                                    text = when (mode) {
                                        AuthMode.SIGN_IN -> "Sign In"
                                        AuthMode.REGISTER_TEACHER -> s.submitRegistration
                                        AuthMode.SETUP_ADMIN -> "Create Super Admin"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // Local VPN Server settings toggle
                        TextButton(
                            onClick = { showServerConfig = !showServerConfig },
                            modifier = Modifier.testTag("toggle_vpn_config_button"),
                        ) {
                            Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (config.usesRemoteVpnServer) "VPN Server: ${config.serverUrl}"
                                else "Mode: On-Device Local (Tap to set VPN Server)"
                            )
                        }

                        AnimatedVisibility(visible = showServerConfig) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "Optional College Local VPN / LAN Server URL (leave blank for standalone offline mode).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    OutlinedTextField(
                                        value = serverUrlInput,
                                        onValueChange = { serverUrlInput = it },
                                        placeholder = { Text("http://10.8.0.1:8080") },
                                        label = { Text("Server URL") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("auth_server_url_input"),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = {
                                                serverUrlInput = ""
                                                onSaveServerUrl("")
                                            },
                                            modifier = Modifier.weight(1f).height(48.dp),
                                        ) {
                                            Text("Use Offline")
                                        }
                                        Button(
                                            onClick = { onTestServer(serverUrlInput) },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("auth_test_server_button"),
                                        ) {
                                            Text("Connect & Test")
                                        }
                                    }
                                    if (!serverStatusMessage.isNullOrBlank()) {
                                        Text(
                                            text = serverStatusMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (serverStatusMessage.startsWith("Connected") || serverStatusMessage.startsWith("Switched")) {
                                                EmeraldPositive
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Private institutional backend — no Play Store or public cloud required.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureHighlight(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

@Composable
fun PendingApprovalScreen(
    profile: UserProfile,
    usesRemoteServer: Boolean,
    isBusy: Boolean,
    onRefreshStatus: () -> Unit,
    onSignOut: () -> Unit,
) {
    val s = LocalAppStrings.current
    val rejected = profile.parsedStatus == UserStatus.REJECTED || profile.parsedStatus == UserStatus.INACTIVE

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(28.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(if (rejected) CrimsonContainer else AmberContainer),
                ) {
                    Icon(
                        imageVector = Icons.Filled.HourglassTop,
                        contentDescription = null,
                        tint = if (rejected) MaterialTheme.colorScheme.error else AmberWarning,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (rejected) "Account ${profile.parsedStatus.name}" else s.pendingApprovalTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = s.pendingApprovalBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(profile.name, style = MaterialTheme.typography.titleMedium)
                        Text(profile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (usesRemoteServer) {
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onRefreshStatus,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pending_refresh_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isBusy) "Checking..." else "Check Approval Status")
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pending_sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.signOut)
                }
            }
        }
    }
}
