package com.daykeeper.ui.settings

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daykeeper.ui.theme.Typography
import com.daykeeper.util.TimeUtils
import kotlinx.datetime.Instant

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("Settings", style = Typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { SettingsSection("Appearance") }
                item { ThemeSetting(uiState) }
                item { TextSizeSetting(uiState) }
                item { LanguageSetting(uiState) }

                item { SettingsSection("Notifications") }
                item { NotificationSetting(viewModel, uiState) }
                item { DefaultReminderSetting(uiState) }
                item {
                    PermissionStatusCard(
                        title = "Notification Permission",
                        icon = Icons.Filled.Notifications,
                        isGranted = uiState.hasNotificationPermission,
                        onRequest = { viewModel.requestNotificationPermission() }
                    )
                }
                item {
                    PermissionStatusCard(
                        title = "Exact Alarm Permission",
                        icon = Icons.Filled.Security,
                        isGranted = uiState.hasExactAlarmPermission,
                        onRequest = { viewModel.requestExactAlarmPermission() }
                    )
                }

                item { SettingsSection("Voice Assistant") }
                item {
                    PermissionStatusCard(
                        title = "Microphone Permission",
                        icon = Icons.Filled.Mic,
                        isGranted = uiState.hasRecordPermission,
                        onRequest = { viewModel.requestRecordPermission() }
                    )
                }

                item { SettingsSection("Backup & Restore") }
                item { AutoBackupSetting(viewModel, uiState) }
                item { BackupFrequencySetting(uiState) }
                item { BackupRestoreActions(viewModel, uiState) }

                item { SettingsSection("Diagnostics") }
                item { DiagnosticsCard(viewModel, uiState) }

                item { SettingsSection("Danger Zone") }
                item { ClearDataCard() }

                item { SettingsSection("About") }
                item { AboutCard() }
            }
        }
    }
}

@Composable
fun SettingsSection(title: String) {
    Text(
        title,
        style = Typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        ),
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
fun ThemeSetting(uiState: SettingsUiState) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        TextButton(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text("Theme", style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        when (uiState.theme) {
                            1 -> "Light"
                            2 -> "Dark"
                            else -> "System default"
                        },
                        style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
        }
    }
}

@Composable
fun TextSizeSetting(uiState: SettingsUiState) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        TextButton(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text("Text Size", style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        "${(uiState.textScale * 100).toInt()}%",
                        style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
        }
    }
}

@Composable
fun LanguageSetting(uiState: SettingsUiState) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        TextButton(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text("Language", style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        when (uiState.language) {
                            "en" -> "English"
                            "ml" -> "Malayalam"
                            else -> uiState.language
                        },
                        style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationSetting(viewModel: SettingsViewModel, uiState: SettingsUiState) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Notifications", style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        "Receive reminder notifications",
                        style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
            Switch(
                checked = uiState.notificationEnabled,
                onCheckedChange = { viewModel.onNotificationEnabledChange(it) }
            )
        }
    }
}

@Composable
fun DefaultReminderSetting(uiState: SettingsUiState) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        TextButton(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text("Default Reminder", style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        "${uiState.defaultReminderMinutes} minutes before",
                        style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionStatusCard(
    title: String,
    icon: ImageVector,
    isGranted: Boolean,
    onRequest: () -> Unit
) {
    val statusColor = if (isGranted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = statusColor, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(title, style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        if (isGranted) "Granted" else "Not granted",
                        style = Typography.bodySmall.copy(color = statusColor)
                    )
                }
            }
            if (!isGranted) {
                TextButton(onClick = onRequest) { Text("Grant") }
            } else {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = statusColor, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun AutoBackupSetting(viewModel: SettingsViewModel, uiState: SettingsUiState) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Auto Backup", style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        "Automatically backup data",
                        style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
            Switch(
                checked = uiState.autoBackup,
                onCheckedChange = { viewModel.onAutoBackupChange(it) }
            )
        }
    }
}

@Composable
fun BackupFrequencySetting(uiState: SettingsUiState) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        TextButton(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text("Backup Frequency", style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        uiState.backupFrequency.replaceFirstChar { it.uppercase() },
                        style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
        }
    }
}

@Composable
fun BackupRestoreActions(viewModel: SettingsViewModel, uiState: SettingsUiState) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { viewModel.onBackupNow() },
                    modifier = Modifier.weight(1f),
                    enabled = !uiState.isBackingUp
                ) {
                    if (uiState.isBackingUp) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text("Backup Now", style = Typography.labelLarge)
                    }
                }
                Button(
                    onClick = { viewModel.onRestore() },
                    modifier = Modifier.weight(1f),
                    enabled = !uiState.isRestoring,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Text("Restore", style = Typography.labelLarge)
                }
            }
            if (uiState.lastBackupTime > 0L) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Last backup: ${TimeUtils.formatDateTime(Instant.fromEpochMilliseconds(uiState.lastBackupTime))}",
                    style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                )
            }
        }
    }
}

@Composable
fun DiagnosticsCard(viewModel: SettingsViewModel, uiState: SettingsUiState) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Run Diagnostics", style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                }
                Button(
                    onClick = { viewModel.onRunDiagnostics() },
                    enabled = !uiState.isRunningDiagnostics
                ) {
                    if (uiState.isRunningDiagnostics) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text("Run", style = Typography.labelLarge)
                    }
                }
            }

            uiState.diagnostics?.let { diag ->
                Spacer(modifier = Modifier.height(16.dp))
                DiagnosticRow("Exact Alarm Permission", diag.exactAlarmPermission)
                DiagnosticRow("Notification Permission", diag.notificationPermission)
                DiagnosticRow("Battery Optimization Disabled", diag.batteryOptimizationDisabled)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Last run: ${TimeUtils.formatDateTime(Instant.fromEpochMilliseconds(diag.timestamp))}",
                    style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                )
            }
        }
    }
}

@Composable
fun DiagnosticRow(label: String, passed: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = Typography.bodyMedium)
        Icon(
            if (passed) Icons.Filled.CheckCircle else Icons.Filled.Close,
            contentDescription = null,
            tint = if (passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun ClearDataCard() {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        "Clear All Data",
                        style = Typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error
                        )
                    )
                    Text(
                        "Permanently delete all events and reminders",
                        style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
            TextButton(onClick = {}) { Text("Clear") }
        }
    }
}

@Composable
fun AboutCard() {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Kuttappi", style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Version 1.0.0", style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            Text("Your personal event & reminder assistant", style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            Text("Built with Kotlin, Compose, Material 3", style = Typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
    }
}
