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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Upcoming
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.daykeeper.ui.components.GlassButton
import com.daykeeper.ui.components.GlassIconButton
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
    onEditEvent: (Long) -> Unit = {},
    viewModel: UpcomingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val isMl = LocalIsMalayalam.current
    var menuExpanded by remember { mutableStateOf(false) }

    val today = Clock.System.now().toLocalDateTime(istZone).date
    val tomorrow = today.plus(1, DateTimeUnit.DAY)
    // Group strictly day-by-day in ascending chronological order
    val groupedByDate = uiState.items
        .sortedWith(compareBy({ it.date }, { it.time }))
        .groupBy { it.date }
        .toSortedMap()
    var itemToDelete by remember { mutableStateOf<CalendarItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }
    LaunchedEffect(isMl, uiState.items.size) {
        viewModel.setLanguageMode(isMl)
    }

    itemToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = {
                Text(
                    text = if (isMl) "ഡിലീറ്റ് ചെയ്യട്ടെ?" else "Delete Item?",
                    style = KuttappiType.cardHeading
                )
            },
            text = {
                Text(
                    text = if (isMl) {
                        "\"${target.title}\" ഡിലീറ്റ് ചെയ്യണമെന്ന് ഉറപ്പാണോ?"
                    } else {
                        "Are you sure you want to delete \"${target.title}\"?"
                    },
                    style = KuttappiType.body
                )
            },
            confirmButton = {
                GlassButton(
                    onClick = {
                        viewModel.deleteItem(target)
                        itemToDelete = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    containerColor = KuttappiColors.Error
                ) {
                    Text(
                        if (isMl) "ഡിലീറ്റ്" else "Delete",
                        color = Color.White,
                        style = KuttappiType.buttonLabel
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text(if (isMl) "റദ്ദാക്കുക" else "Cancel")
                }
            }
        )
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
                        start = 10.dp,
                        end = 10.dp,
                        bottom = KuttappiSpacing.section
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    groupedByDate.forEach { (date, dayItems) ->
                        val header = when (date) {
                            today -> if (isMl) "ഇന്ന് • ${formatShortDayDate(date)}" else "TODAY • ${formatShortDayDate(date)}"
                            tomorrow -> if (isMl) "നാളെ • ${formatShortDayDate(date)}" else "TOMORROW • ${formatShortDayDate(date)}"
                            else -> formatDayHeader(date).uppercase()
                        }
                        item(key = date.toString()) {
                            AgendaSection(
                                title = header,
                                items = dayItems,
                                onEdit = { onEditEvent(it.id) },
                                onDelete = { itemToDelete = it }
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
    onEdit: (CalendarItem) -> Unit,
    onDelete: (CalendarItem) -> Unit
) {
    Column {
        IosSectionHeader(title = title)
        IosCard(contentPadding = 0.dp) {
            items.forEachIndexed { index, item ->
                UpcomingRow(
                    item = item,
                    onEdit = { onEdit(item) },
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
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isMl = LocalIsMalayalam.current
    val accent = MaterialTheme.colorScheme.primary
    val timeLabel = formatTimeLocalized(item.time, isMl)
    val monthShort = item.date.month.name.take(3)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Responsive Numeric Date Badge (never clips on tablets or large font scales)
        Column(
            modifier = Modifier
                .widthIn(min = 54.dp)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(accent.copy(alpha = 0.12f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = item.date.dayOfMonth.toString(),
                style = TextStyle(
                    fontSize = 18.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = monthShort,
                style = TextStyle(
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent.copy(alpha = 0.85f),
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Full-width readable event details: Title -> Time + Alert ticks -> Location
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.title,
                style = KuttappiType.cardHeading.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 2
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = timeLabel,
                    style = KuttappiType.secondary.copy(
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                if (item.hasAlarm) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Alarm, contentDescription = "Alarm set", tint = KuttappiColors.Warning, modifier = Modifier.size(14.dp))
                        Icon(Icons.Filled.Check, contentDescription = null, tint = KuttappiColors.Success, modifier = Modifier.size(11.dp))
                    }
                }
                if (item.hasNotification) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, contentDescription = "Notification set", tint = KuttappiColors.Success, modifier = Modifier.size(14.dp))
                        Icon(Icons.Filled.Check, contentDescription = null, tint = KuttappiColors.Success, modifier = Modifier.size(11.dp))
                    }
                }
            }
            if (item.location.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = item.location,
                        style = KuttappiType.caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        maxLines = 2
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Compact right-aligned vertical action pair maximizes text width
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GlassIconButton(
                onClick = onEdit,
                size = 34.dp,
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                isAccent = false
            ) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = "Edit",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp)
                )
            }
            GlassIconButton(
                onClick = onDelete,
                size = 34.dp,
                containerColor = KuttappiColors.Error.copy(alpha = 0.14f),
                isAccent = false
            ) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "Delete",
                    tint = KuttappiColors.Error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun formatTimeLocalized(time: LocalTime, isMl: Boolean): String {
    val hour12 = when {
        time.hour == 0 -> 12
        time.hour > 12 -> time.hour - 12
        else -> time.hour
    }
    return if (isMl) {
        val period = when {
            time.hour < 12 -> "രാവിലെ"
            time.hour < 16 -> "ഉച്ചയ്ക്ക്"
            time.hour < 20 -> "വൈകിട്ട്"
            else -> "രാത്രി"
        }
        "$period %d:%02d".format(hour12, time.minute)
    } else {
        val ampm = if (time.hour >= 12) "PM" else "AM"
        "%d:%02d %s".format(hour12, time.minute, ampm)
    }
}

private fun formatShortDayDate(date: LocalDate): String {
    val dow = date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    val mon = date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "$dow, ${date.dayOfMonth} $mon"
}

private fun formatDayHeader(date: LocalDate): String {
    val dow = date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    val mon = date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "$dow, ${date.dayOfMonth} $mon ${date.year}"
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
