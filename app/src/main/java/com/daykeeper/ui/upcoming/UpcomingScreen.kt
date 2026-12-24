package com.daykeeper.ui.upcoming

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Upcoming
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import com.daykeeper.ui.components.glassBorder
import com.daykeeper.ui.components.glassGradient
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daykeeper.ui.calendar.CalendarItem
import com.daykeeper.ui.calendar.CalendarItemType
import com.daykeeper.ui.components.IosCard
import com.daykeeper.ui.components.IosHairlineDivider
import com.daykeeper.ui.components.IosSectionHeader
import com.daykeeper.ui.theme.KuttappiColors
import com.daykeeper.ui.theme.KuttappiRadius
import com.daykeeper.ui.theme.KuttappiSpacing
import com.daykeeper.ui.theme.KuttappiType
import com.daykeeper.ui.theme.LocalIsMalayalam
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

private val istZone = TimeZone.of("Asia/Kolkata")

@Composable
fun UpcomingScreen(
    viewModel: UpcomingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val isMl = LocalIsMalayalam.current
    var menuExpanded by remember { mutableStateOf(false) }

    val today = Clock.System.now().toLocalDateTime(istZone).date
    val tomorrow = today.plus(1, DateTimeUnit.DAY)
    val todayItems = uiState.items.filter { it.date == today }
    val tomorrowItems = uiState.items.filter { it.date == tomorrow }
    val laterItems = uiState.items.filter { it.date > tomorrow }

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
            ) {
            // Clean iOS-style header with top-right range dropdown
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = KuttappiSpacing.lg, vertical = KuttappiSpacing.md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isMl) "വരാനിരിക്കുന്നത്" else "Upcoming",
                    style = KuttappiType.display.copy(
                        fontSize = KuttappiType.pageTitle.fontSize,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                )

                Box {
                    Surface(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.shadow(
                            elevation = 5.dp,
                            shape = RoundedCornerShape(KuttappiRadius.pill),
                            ambientColor = Color.Black.copy(alpha = 0.08f),
                            spotColor = Color.Black.copy(alpha = 0.10f)
                        ),
                        shape = RoundedCornerShape(KuttappiRadius.pill),
                        color = Color.Transparent,
                        border = glassBorder(isAccent = false)
                    ) {
                        Row(
                            modifier = Modifier
                                .background(glassGradient(MaterialTheme.colorScheme.surface, isAccent = false))
                                .padding(horizontal = KuttappiSpacing.md, vertical = KuttappiSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.selectedRange.label,
                                style = KuttappiType.caption.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = "Select time frame",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        UpcomingRange.entries.forEach { range ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = range.label,
                                        style = KuttappiType.body.copy(
                                            fontWeight = if (range == uiState.selectedRange)
                                                FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (range == uiState.selectedRange)
                                                MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                },
                                onClick = {
                                    viewModel.onRangeSelected(range)
                                    menuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            if (uiState.items.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(KuttappiSpacing.xxl)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(KuttappiRadius.card))
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Upcoming,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                        Spacer(modifier = Modifier.height(KuttappiSpacing.lg))
                        Text(
                            text = if (isMl) "പരിപാടികൾ ഒന്നുമില്ല" else "Nothing coming up",
                            style = KuttappiType.cardHeading.copy(color = MaterialTheme.colorScheme.onBackground)
                        )
                        Spacer(modifier = Modifier.height(KuttappiSpacing.xs))
                        Text(
                            text = if (isMl) "തിരഞ്ഞെടുത്ത സമയത്ത് പരിപാടികൾ ഒന്നുമില്ല."
                            else "No items scheduled for ${uiState.selectedRange.label.lowercase()}.",
                            style = KuttappiType.secondary.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = KuttappiSpacing.lg,
                        end = KuttappiSpacing.lg,
                        bottom = KuttappiSpacing.section
                    ),
                    verticalArrangement = Arrangement.spacedBy(KuttappiSpacing.md)
                ) {
                    if (todayItems.isNotEmpty()) {
                        item {
                            AgendaSection(
                                title = if (isMl) "ഇന്ന്" else "TODAY",
                                items = todayItems,
                                showDate = false,
                                onToggleAlarm = { id, en -> viewModel.toggleAlarm(id, en) },
                                onComplete = { viewModel.completeItem(it) },
                                onDelete = { viewModel.deleteItem(it) }
                            )
                        }
                    }
                    if (tomorrowItems.isNotEmpty()) {
                        item {
                            AgendaSection(
                                title = if (isMl) "നാളെ" else "TOMORROW",
                                items = tomorrowItems,
                                showDate = false,
                                onToggleAlarm = { id, en -> viewModel.toggleAlarm(id, en) },
                                onComplete = { viewModel.completeItem(it) },
                                onDelete = { viewModel.deleteItem(it) }
                            )
                        }
                    }
                    if (laterItems.isNotEmpty()) {
                        item {
                            AgendaSection(
                                title = if (isMl) "പിന്നീട്" else "LATER",
                                items = laterItems,
                                showDate = true,
                                onToggleAlarm = { id, en -> viewModel.toggleAlarm(id, en) },
                                onComplete = { viewModel.completeItem(it) },
                                onDelete = { viewModel.deleteItem(it) }
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun AgendaSection(
    title: String,
    items: List<CalendarItem>,
    showDate: Boolean,
    onToggleAlarm: (Long, Boolean) -> Unit,
    onComplete: (CalendarItem) -> Unit,
    onDelete: (CalendarItem) -> Unit
) {
    Column {
        IosSectionHeader(title = title)
        IosCard(contentPadding = 0.dp) {
            items.forEachIndexed { index, item ->
                UpcomingRow(
                    item = item,
                    showDate = showDate,
                    onToggleAlarm = { onToggleAlarm(item.id, it) },
                    onComplete = { onComplete(item) },
                    onDelete = { onDelete(item) }
                )
                if (index < items.lastIndex) {
                    IosHairlineDivider(modifier = Modifier.padding(start = 56.dp))
                }
            }
        }
    }
}

@Composable
private fun UpcomingRow(
    item: CalendarItem,
    showDate: Boolean,
    onToggleAlarm: (Boolean) -> Unit,
    onComplete: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = when (item.type) {
        CalendarItemType.ALARM -> KuttappiColors.Warning
        CalendarItemType.REMINDER -> KuttappiColors.Success
        CalendarItemType.EVENT -> KuttappiColors.Info
    }
    val icon = when (item.type) {
        CalendarItemType.ALARM -> Icons.Filled.Alarm
        CalendarItemType.REMINDER -> Icons.Filled.Notifications
        CalendarItemType.EVENT -> Icons.Filled.Event
    }
    val timeLabel = if (showDate) {
        "${formatDatePretty(item.date)} • ${formatTime12(item.time)}"
    } else {
        formatTime12(item.time)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = KuttappiSpacing.lg, vertical = KuttappiSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(KuttappiSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = KuttappiType.cardHeading.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
            )
            Text(
                text = timeLabel,
                style = KuttappiType.secondary.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
            )
            if (item.location.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = item.location,
                        style = KuttappiType.caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            }
        }
        if (item.type == CalendarItemType.ALARM) {
            Switch(checked = item.isEnabled, onCheckedChange = onToggleAlarm)
        } else if (!item.isCompleted) {
            IconButton(onClick = onComplete, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "Complete",
                    tint = KuttappiColors.Success,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Filled.DeleteOutline,
                contentDescription = "Delete",
                tint = KuttappiColors.Error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun formatDatePretty(date: LocalDate): String {
    val mon = date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "${date.dayOfMonth} $mon"
}

private fun formatTime12(time: LocalTime): String {
    val hour12 = when {
        time.hour == 0 -> 12
        time.hour > 12 -> time.hour - 12
        else -> time.hour
    }
    val ampm = if (time.hour >= 12) "PM" else "AM"
    return "%d:%02d %s".format(hour12, time.minute, ampm)
}
