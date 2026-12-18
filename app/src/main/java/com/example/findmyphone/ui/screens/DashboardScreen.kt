package com.example.findmyphone.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwipeDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.findmyphone.data.AppSettings
import com.example.findmyphone.data.LogEntity
import com.example.findmyphone.service.SecurityStatus
import com.example.findmyphone.ui.MainViewModel
import com.example.findmyphone.ui.components.GuardToggleCard
import com.example.findmyphone.ui.components.StatusBadge
import com.example.findmyphone.ui.theme.ShieldAmber
import com.example.findmyphone.ui.theme.ShieldCrimson
import com.example.findmyphone.ui.theme.ShieldEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    onOpenPermissions: () -> Unit = {},
    onOpenTest: () -> Unit = {},
    onSwitchTab: (Int) -> Unit = {}
) {
    val logs by viewModel.logs.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val securityStatus by viewModel.securityStatus.collectAsState()
    val isAlarmActive by viewModel.isAlarmActive.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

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
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Find My Phone",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            if (settings.protectionEnabled) "Anti-Theft Shield Armed" else "Protection Paused",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (settings.protectionEnabled) ShieldEmerald else ShieldAmber
                        )
                    }
                },
                actions = {
                    Switch(
                        checked = settings.protectionEnabled,
                        onCheckedChange = { viewModel.setProtectionEnabled(it) },
                        modifier = Modifier.padding(end = 12.dp)
                    )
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
            if (isAlarmActive) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = ShieldCrimson)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Emergency Alarm Active",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    "Tap Stop to silence siren and restore audio",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            Button(
                                onClick = { viewModel.stopActiveAlarm() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = ShieldCrimson
                                )
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Stop", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                SecurityHeroCard(
                    settings = settings,
                    status = securityStatus,
                    onFixPermissions = onOpenPermissions
                )
            }

            item {
                Text(
                    "Lock Screen Guards",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                GuardToggleCard(
                    title = "Control Panel Lock",
                    subtitle = "Block Quick Settings & notification pull-down on lock screen",
                    icon = Icons.Default.SwipeDown,
                    checked = settings.blockQuickSettingsOnLock,
                    enabled = settings.protectionEnabled,
                    badgeText = if (securityStatus.accessibilityEnabled) "READY" else "NEEDS ACCESSIBILITY",
                    badgePositive = securityStatus.accessibilityEnabled,
                    onCheckedChange = { viewModel.setBlockQuickSettingsOnLock(it) }
                )
            }

            item {
                GuardToggleCard(
                    title = "Power Menu Guard",
                    subtitle = "Block Power Off / Restart menu while phone is locked",
                    icon = Icons.Default.PowerSettingsNew,
                    checked = settings.blockPowerMenuOnLock,
                    enabled = settings.protectionEnabled,
                    badgeText = if (securityStatus.accessibilityEnabled) "READY" else "NEEDS ACCESSIBILITY",
                    badgePositive = securityStatus.accessibilityEnabled,
                    onCheckedChange = { viewModel.setBlockPowerMenuOnLock(it) }
                )
            }

            item {
                Text(
                    "Quick Tools",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickTileCard(
                        title = "Permissions",
                        subtitle = "${securityStatus.activeShieldCount}/${securityStatus.totalShieldCount} active",
                        icon = Icons.Default.Security,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenPermissions
                    )
                    QuickTileCard(
                        title = "Diagnostics",
                        subtitle = "Test Alarm & GPS",
                        icon = Icons.Default.BugReport,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenTest
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickTileCard(
                        title = "Lock Guard",
                        subtitle = if (settings.hasSecurityPin) "PIN Active" else "No PIN set",
                        icon = Icons.Default.Lock,
                        modifier = Modifier.weight(1f),
                        onClick = { onSwitchTab(1) }
                    )
                    QuickTileCard(
                        title = "Activity Logs",
                        subtitle = "${logs.size} event(s)",
                        icon = Icons.Default.History,
                        modifier = Modifier.weight(1f),
                        onClick = { onSwitchTab(2) }
                    )
                }
            }

            item {
                ActiveTriggersCard(
                    alarmKeyword = settings.alarmKeyword,
                    locateKeyword = settings.locateKeyword,
                    contactCount = settings.contacts.size,
                    lastLog = logs.firstOrNull(),
                    onOpenSettings = { onSwitchTab(3) }
                )
            }
        }
    }
}

@Composable
private fun SecurityHeroCard(
    settings: AppSettings,
    status: SecurityStatus,
    onFixPermissions: () -> Unit
) {
    val isHealthy = settings.protectionEnabled &&
        status.notificationListenerEnabled &&
        status.accessibilityEnabled &&
        status.locationGranted &&
        status.backgroundLocationGranted &&
        status.smsGranted &&
        status.dndAccessGranted

    val accentColor = when {
        !settings.protectionEnabled -> ShieldAmber
        isHealthy -> ShieldEmerald
        else -> ShieldAmber
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isHealthy) Icons.Default.GppGood else Icons.Default.Warning,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            !settings.protectionEnabled -> "Protection Disarmed"
                            isHealthy -> "Device Fully Protected"
                            else -> "Setup Incomplete"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Readiness Score: ${status.scorePercent}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(
                    label = "${status.scorePercent}%",
                    containerColor = accentColor.copy(alpha = 0.2f),
                    contentColor = accentColor
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            LinearProgressIndicator(
                progress = { status.scorePercent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = accentColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatusPill(
                    label = "Listener",
                    ok = status.notificationListenerEnabled,
                    modifier = Modifier.weight(1f)
                )
                MiniStatusPill(
                    label = "Lock Guard",
                    ok = status.accessibilityEnabled,
                    modifier = Modifier.weight(1f)
                )
                MiniStatusPill(
                    label = "GPS+SMS",
                    ok = status.locationGranted && status.smsGranted,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!isHealthy && settings.protectionEnabled) {
                Spacer(modifier = Modifier.height(14.dp))
                FilledTonalButton(
                    onClick = onFixPermissions,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Complete Missing Permissions", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MiniStatusPill(label: String, ok: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = if (ok) ShieldEmerald else ShieldAmber
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1
        )
    }
}

@Composable
private fun QuickTileCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActiveTriggersCard(
    alarmKeyword: String,
    locateKeyword: String,
    contactCount: Int,
    lastLog: LogEntity?,
    onOpenSettings: () -> Unit
) {
    Card(
        onClick = onOpenSettings,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Active Trigger Configuration",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TriggerPill(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    label = "Alarm: $alarmKeyword",
                    modifier = Modifier.weight(1f)
                )
                TriggerPill(
                    icon = Icons.Default.LocationOn,
                    label = "Locate: $locateKeyword",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Monitors all apps (WhatsApp, Instagram, Telegram, SMS & more)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Emergency Contacts: $contactCount • Last event: ${
                    lastLog?.let { "${it.triggerType} (${formatTime(it.timestamp)})" } ?: "None yet"
                }",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TriggerPill(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

fun formatTime(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000}m ago"
        diff < 86_400_000 -> "${diff / 3_600_000}h ago"
        else -> "${diff / 86_400_000}d ago"
    }
}
