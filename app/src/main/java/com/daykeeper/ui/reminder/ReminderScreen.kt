package com.daykeeper.ui.reminder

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daykeeper.domain.model.Reminder
import com.daykeeper.ui.theme.Typography
import com.daykeeper.util.TimeUtils

@Composable
fun ReminderScreen(viewModel: ReminderViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("Reminders", style = Typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ReminderTab(
                    text = "Pending",
                    count = uiState.pendingReminders.size,
                    isSelected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                ReminderTab(
                    text = "Overdue",
                    count = uiState.overdueReminders.size,
                    isSelected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    badgeColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                ReminderTab(
                    text = "Snoozed",
                    count = uiState.snoozedReminders.size,
                    isSelected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    badgeColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                ReminderTab(
                    text = "Done",
                    count = uiState.deliveredReminders.size,
                    isSelected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val reminders = when (selectedTab) {
                0 -> uiState.pendingReminders
                1 -> uiState.overdueReminders
                2 -> uiState.snoozedReminders
                else -> uiState.deliveredReminders
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentPadding = PaddingValues(0.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (reminders.isEmpty()) {
                    item {
                        EmptyReminderState(
                            title = when (selectedTab) {
                                0 -> "No pending reminders"
                                1 -> "No overdue reminders"
                                2 -> "No snoozed reminders"
                                else -> "No completed reminders"
                            },
                            subtitle = when (selectedTab) {
                                0 -> "You're all caught up!"
                                1 -> "Great job staying on track"
                                2 -> "Snoozed reminders will appear here"
                                else -> "Completed reminders will appear here"
                            }
                        )
                    }
                } else {
                    items(reminders) { reminder ->
                        ReminderCard(
                            reminder = reminder,
                            isOverdue = selectedTab == 1,
                            onSnooze10m = { viewModel.onSnooze(reminder, 10) },
                            onSnooze1h = { viewModel.onSnooze(reminder, 60) },
                            onComplete = { viewModel.onComplete(reminder) },
                            onDismiss = { viewModel.onDismiss(reminder) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ReminderTab(
    text: String,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeColor: Color = MaterialTheme.colorScheme.primary
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.padding(vertical = 8.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text,
                style = Typography.labelLarge.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) badgeColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .height(16.dp)
                        .background(
                            badgeColor.copy(alpha = if (isSelected) 1f else 0.2f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        count.toString(),
                        style = Typography.labelSmall.copy(
                            color = if (isSelected) Color.White else badgeColor,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ReminderCard(
    reminder: Reminder,
    isOverdue: Boolean,
    onSnooze10m: () -> Unit,
    onSnooze1h: () -> Unit,
    onComplete: () -> Unit,
    onDismiss: () -> Unit
) {
    val timeText = TimeUtils.formatDateTime(reminder.triggerAt)
    val iconColor = when {
        isOverdue -> MaterialTheme.colorScheme.error
        reminder.isSnoozed -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = iconColor.copy(alpha = 0.1f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when {
                            isOverdue -> Icons.Filled.Warning
                            reminder.isSnoozed -> Icons.Filled.HourglassBottom
                            else -> Icons.Filled.Schedule
                        },
                        contentDescription = "Reminder",
                        tint = iconColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            "Reminder",
                            style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium, color = iconColor)
                        )
                        Text(timeText, style = Typography.bodySmall)
                    }
                }
                Text(
                    when {
                        isOverdue -> "Overdue"
                        reminder.isSnoozed -> "Snoozed"
                        else -> "Pending"
                    },
                    style = Typography.labelSmall.copy(color = iconColor, fontWeight = FontWeight.Medium)
                )
            }

            if (isOverdue || !reminder.isDelivered) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onSnooze10m) { Text("10m", style = Typography.labelMedium) }
                    TextButton(onClick = onSnooze1h) { Text("1h", style = Typography.labelMedium) }
                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = onComplete,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                    ) { Text("Done", style = Typography.labelMedium) }
                    TextButton(onClick = onDismiss) { Text("Dismiss", style = Typography.labelMedium) }
                }
            }
        }
    }
}

@Composable
fun EmptyReminderState(title: String, subtitle: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(title, style = Typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                subtitle,
                style = Typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
            )
        }
    }
}
