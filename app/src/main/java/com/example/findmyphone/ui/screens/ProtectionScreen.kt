package com.example.findmyphone.ui.screens

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SwipeDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.findmyphone.service.AntiTheftAdminReceiver
import com.example.findmyphone.ui.MainViewModel
import com.example.findmyphone.ui.components.GuardToggleCard
import com.example.findmyphone.ui.components.StatusBadge
import com.example.findmyphone.ui.theme.ShieldAmber
import com.example.findmyphone.ui.theme.ShieldEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProtectionScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val status by viewModel.securityStatus.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    var showPinDialog by remember { mutableStateOf(false) }

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSecurityStatus()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSecurityStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text("Lock Guard & Anti-Theft", fontWeight = FontWeight.Bold)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!status.accessibilityEnabled) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Accessibility Guard Required",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Enable \"Find My Phone Lock Guard\" in Android Accessibility Settings to block the Control Panel and Power Menu on your lock screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Open Accessibility Settings")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Lock Screen Controls",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                GuardToggleCard(
                    title = "Block Control Panel on Lock Screen",
                    subtitle = "Automatically collapses Quick Settings, Wi-Fi, Airplane Mode & notification shade when screen is locked",
                    icon = Icons.Default.SwipeDown,
                    checked = settings.blockQuickSettingsOnLock,
                    enabled = settings.protectionEnabled,
                    badgeText = if (status.accessibilityEnabled) "ACTIVE" else "OFF",
                    badgePositive = status.accessibilityEnabled && settings.blockQuickSettingsOnLock,
                    onCheckedChange = { viewModel.setBlockQuickSettingsOnLock(it) }
                )
            }

            item {
                GuardToggleCard(
                    title = "Block Power Menu (Anti-Shutdown)",
                    subtitle = "Dismisses the Power Off / Restart dialog so nobody can turn off your phone",
                    icon = Icons.Default.PowerSettingsNew,
                    checked = settings.blockPowerMenuOnLock,
                    enabled = settings.protectionEnabled,
                    badgeText = if (status.accessibilityEnabled) "ACTIVE" else "OFF",
                    badgePositive = status.accessibilityEnabled && settings.blockPowerMenuOnLock,
                    onCheckedChange = { viewModel.setBlockPowerMenuOnLock(it) }
                )
            }

            item {
                GuardToggleCard(
                    title = "Block Power Menu Even When Unlocked",
                    subtitle = "Off = only blocked on lock screen (recommended so you can restart your phone normally)",
                    icon = Icons.Default.Shield,
                    checked = settings.powerMenuBlockAlways,
                    enabled = settings.protectionEnabled && settings.blockPowerMenuOnLock,
                    onCheckedChange = { viewModel.setPowerMenuBlockAlways(it) }
                )
            }

            item {
                Text(
                    "Tamper Response",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                GuardToggleCard(
                    title = "Sound Alarm on Tamper Attempt",
                    subtitle = "Trigger siren if someone tries to open Power Menu or Quick Settings on lock screen",
                    icon = Icons.Default.NotificationsActive,
                    checked = settings.alarmOnTamper,
                    enabled = settings.protectionEnabled,
                    onCheckedChange = { viewModel.setAlarmOnTamper(it) }
                )
            }

            item {
                GuardToggleCard(
                    title = "SMS Alert on Tamper Attempt",
                    subtitle = "Send an alert SMS to emergency contacts when a locked tamper attempt is blocked",
                    icon = Icons.Default.Sms,
                    checked = settings.tamperAlertSms,
                    enabled = settings.protectionEnabled,
                    badgeText = if (status.smsGranted) null else "NO SMS PERM",
                    badgePositive = false,
                    onCheckedChange = { viewModel.setTamperAlertSms(it) }
                )
            }

            item {
                Text(
                    "App & Uninstall Security",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Anti-Uninstall (Device Admin)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Prevents one-tap uninstallation of Find My Phone",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(
                                label = if (status.deviceAdminEnabled) "ACTIVE" else "INACTIVE",
                                containerColor = if (status.deviceAdminEnabled) ShieldEmerald.copy(alpha = 0.2f) else ShieldAmber.copy(alpha = 0.2f),
                                contentColor = if (status.deviceAdminEnabled) ShieldEmerald else ShieldAmber
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = {
                                val adminComponent = ComponentName(context, AntiTheftAdminReceiver::class.java)
                                if (status.deviceAdminEnabled) {
                                    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                                    dpm.removeActiveAdmin(adminComponent)
                                    viewModel.refreshSecurityStatus()
                                } else {
                                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                                        putExtra(
                                            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                            "Protects Find My Phone from unauthorized removal."
                                        )
                                    }
                                    deviceAdminLauncher.launch(intent)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (status.deviceAdminEnabled) "Disable Device Admin" else "Enable Anti-Uninstall Admin")
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "App Security PIN",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (settings.hasSecurityPin) "PIN protects app launch and settings"
                                    else "Set a 4-8 digit PIN so nobody can disable guards",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(
                                label = if (settings.hasSecurityPin) "SET" else "NONE",
                                containerColor = if (settings.hasSecurityPin) ShieldEmerald.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (settings.hasSecurityPin) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { showPinDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (settings.hasSecurityPin) "Change PIN" else "Set PIN")
                            }
                            if (settings.hasSecurityPin) {
                                OutlinedButton(
                                    onClick = { viewModel.clearSecurityPin() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Remove PIN")
                                }
                            }
                        }
                    }
                }
            }

            if (settings.hasSecurityPin) {
                item {
                    GuardToggleCard(
                        title = "Require PIN to Stop Alarm",
                        subtitle = "Require your Security PIN on the lock-screen alarm UI before silencing",
                        icon = Icons.Default.Lock,
                        checked = settings.requirePinToStopAlarm,
                        onCheckedChange = { viewModel.setRequirePinToStopAlarm(it) }
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "Android Note: Accessibility Lock Guard blocks software Quick Settings and the software Power Menu. Hardware force-restart (holding Power for 10-15s) is handled at chipset level and cannot be blocked by any non-root app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        SetPinDialog(
            onDismiss = { showPinDialog = false },
            onSavePin = { pin ->
                viewModel.setSecurityPin(pin)
                showPinDialog = false
            }
        )
    }
}

@Composable
private fun SetPinDialog(
    onDismiss: () -> Unit,
    onSavePin: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    val valid = pin.length in 4..8 && pin == confirmPin

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Security PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin = it },
                    label = { Text("New PIN (4-8 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text("Confirm PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = confirmPin.isNotEmpty() && pin != confirmPin,
                    supportingText = if (confirmPin.isNotEmpty() && pin != confirmPin) {
                        { Text("PINs do not match") }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSavePin(pin) }, enabled = valid) {
                Text("Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
