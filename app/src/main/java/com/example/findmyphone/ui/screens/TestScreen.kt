package com.example.findmyphone.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.findmyphone.ui.theme.ShieldAmber
import com.example.findmyphone.ui.theme.ShieldCrimson
import com.example.findmyphone.ui.theme.ShieldEmerald
import com.example.findmyphone.ui.viewmodels.TestViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestScreen(
    onBack: () -> Unit,
    viewModel: TestViewModel = hiltViewModel()
) {
    val contacts by viewModel.contacts.collectAsState()
    val testResult by viewModel.testResult.collectAsState()
    val isAlarmActive by viewModel.isAlarmActive.collectAsState()
    val isListenerBound by viewModel.isListenerBound.collectAsState()
    val status by viewModel.securityStatus.collectAsState()
    var showContactPicker by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(testResult) {
        if (testResult.isNotEmpty()) {
            snackbarHostState.showSnackbar(
                message = testResult,
                duration = SnackbarDuration.Short
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostics & Testing", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Guard Self-Check", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        SelfCheckRow("Accessibility Lock Guard (QS & Power)", status.accessibilityEnabled)
                        SelfCheckRow("Notification Access Permission", status.notificationListenerEnabled)
                        SelfCheckRow("All-App Listener Bound (WA/IG/TG/SMS)", isListenerBound)
                        SelfCheckRow("Do Not Disturb Override Access", status.dndAccessGranted)
                        SelfCheckRow("Precise + Background Location", status.locationGranted && status.backgroundLocationGranted)
                        SelfCheckRow("SMS Alert Permission", status.smsGranted)
                        SelfCheckRow("Device Admin Anti-Uninstall", status.deviceAdminEnabled)
                    }
                }
            }

            item {
                Text(
                    "Interactive Tests",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                DiagnosticActionCard(
                    title = if (isAlarmActive) "Stop Test Alarm" else "Test Siren Alarm",
                    subtitle = if (isAlarmActive) "Alarm is ringing — tap to silence and restore audio"
                    else "Plays alarm ringtone + vibration with current DND/Volume settings",
                    icon = if (isAlarmActive) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                    highlighted = isAlarmActive,
                    onClick = { viewModel.testAlarmToggle() }
                )
            }

            item {
                DiagnosticActionCard(
                    title = "Test GPS Location",
                    subtitle = "Checks if current device coordinates can be acquired",
                    icon = Icons.Default.LocationOn,
                    onClick = { viewModel.testLocation() }
                )
            }

            item {
                DiagnosticActionCard(
                    title = "Test Emergency SMS",
                    subtitle = if (contacts.isEmpty()) "Add emergency contacts in Settings first"
                    else "Send a test alert SMS to a selected contact",
                    icon = Icons.Default.Sms,
                    enabled = contacts.isNotEmpty(),
                    onClick = { showContactPicker = true }
                )
            }

            item {
                DiagnosticActionCard(
                    title = "Simulate App Message Trigger",
                    subtitle = if (contacts.isEmpty()) "Add emergency contacts in Settings first"
                    else "Simulates an incoming WhatsApp/Instagram/Telegram locate keyword",
                    icon = Icons.Default.WorkOutline,
                    enabled = contacts.isNotEmpty(),
                    onClick = { viewModel.simulateAnyAppKeywordTrigger() }
                )
            }

            item {
                DiagnosticActionCard(
                    title = "Run Full Locate Workflow",
                    subtitle = if (contacts.isEmpty()) "Add emergency contacts in Settings first"
                    else "Runs LocateWorker end-to-end (GPS + SMS + Room log)",
                    icon = Icons.Default.WorkOutline,
                    enabled = contacts.isNotEmpty(),
                    onClick = { viewModel.triggerLocateWorker() }
                )
            }

            if (testResult.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = testResult,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }

    if (showContactPicker) {
        AlertDialog(
            onDismissRequest = { showContactPicker = false },
            title = { Text("Select Emergency Contact") },
            text = {
                LazyColumn {
                    items(contacts) { contact ->
                        TextButton(
                            onClick = {
                                viewModel.testSms(contact)
                                showContactPicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(contact)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showContactPicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SelfCheckRow(label: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (ok) ShieldEmerald else ShieldAmber,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (ok) "OK" else "Missing",
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) ShieldEmerald else ShieldAmber,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DiagnosticActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) ShieldCrimson.copy(alpha = 0.14f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            if (highlighted) ShieldCrimson else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = when {
                    highlighted -> ShieldCrimson
                    enabled -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
