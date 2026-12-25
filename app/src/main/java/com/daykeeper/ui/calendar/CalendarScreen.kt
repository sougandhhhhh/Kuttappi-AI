package com.daykeeper.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daykeeper.ui.components.GlassButton
import com.daykeeper.ui.components.GlassIconButton
import com.daykeeper.ui.components.IosCard
import com.daykeeper.ui.components.IosHairlineDivider
import com.daykeeper.ui.theme.KuttappiColors
import com.daykeeper.ui.theme.KuttappiRadius
import com.daykeeper.ui.theme.KuttappiSpacing
import com.daykeeper.ui.theme.KuttappiType
import com.daykeeper.ui.theme.LocalIsMalayalam
import com.daykeeper.util.TimeUtils
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import java.time.YearMonth

@Composable
fun CalendarScreen(
    @Suppress("UNUSED_PARAMETER") onEventClick: (Long) -> Unit = {},
    onAddClick: () -> Unit = {},
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val isMl = LocalIsMalayalam.current
    val currentMonth = uiState.currentMonth
    val selectedDate = uiState.selectedDate
    val itemsByDate = uiState.allItems.groupBy { it.date }
    val selectedItems = itemsByDate[selectedDate].orEmpty().sortedBy { it.time }
    var itemToDelete by remember { mutableStateOf<CalendarItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshEvents()
    }
    LaunchedEffect(isMl, uiState.allItems.size) {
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
                    .padding(horizontal = KuttappiSpacing.lg)
            ) {
            Spacer(modifier = Modifier.height(KuttappiSpacing.md))

            // Clean iOS-style month header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${currentMonth.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${currentMonth.year}",
                    style = KuttappiType.pageTitle.copy(color = MaterialTheme.colorScheme.onBackground)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassIconButton(
                        onClick = { viewModel.onPreviousMonth() },
                        size = 38.dp,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month", modifier = Modifier.size(20.dp))
                    }
                    GlassIconButton(
                        onClick = { viewModel.onNextMonth() },
                        size = 38.dp,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = "Next month", modifier = Modifier.size(20.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(KuttappiSpacing.sm))

            // Grouped white calendar card with horizontal swipe support
            IosCard(contentPadding = KuttappiSpacing.md) {
                WeekHeader()
                Spacer(modifier = Modifier.height(KuttappiSpacing.xs))

                MonthGrid(
                    currentMonth = currentMonth,
                    itemsByDate = itemsByDate,
                    selectedDate = selectedDate,
                    onDateClick = { viewModel.onDayClick(it) },
                    onNextMonth = { viewModel.onNextMonth() },
                    onPreviousMonth = { viewModel.onPreviousMonth() }
                )
            }

            Spacer(modifier = Modifier.height(KuttappiSpacing.lg))

            DayDetailsSection(
                date = selectedDate,
                items = selectedItems,
                onEdit = { onEventClick(it.id) },
                onDelete = { itemToDelete = it },
                onAddClick = onAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            Spacer(modifier = Modifier.height(KuttappiSpacing.sm))
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(KuttappiSpacing.xs))
        Text(
            text = label,
            style = KuttappiType.metadata.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
        )
    }
}

@Composable
private fun WeekHeader() {
    val days = listOf("M", "T", "W", "T", "F", "S", "S")
    Row(modifier = Modifier.fillMaxWidth()) {
        days.forEach { day ->
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = day,
                    style = KuttappiType.metadata.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}

@Composable
private fun MonthGrid(
    currentMonth: LocalDate,
    itemsByDate: Map<LocalDate, List<CalendarItem>>,
    selectedDate: LocalDate,
    onDateClick: (LocalDate) -> Unit,
    onNextMonth: () -> Unit,
    onPreviousMonth: () -> Unit
) {
    val zone = TimeZone.of("Asia/Kolkata")
    val today = Clock.System.now().toLocalDateTime(zone).date
    val firstDayOfMonth = LocalDate(currentMonth.year, currentMonth.monthNumber, 1)
    val leadingEmpty = (firstDayOfMonth.dayOfWeek.value - 1) % 7
    val daysInMonth = YearMonth.of(currentMonth.year, currentMonth.monthNumber).lengthOfMonth()
    val rows = (leadingEmpty + daysInMonth + 6) / 7
    var dragDelta by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(currentMonth) {
                detectHorizontalDragGestures(
                    onDragStart = { dragDelta = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragDelta += dragAmount },
                    onDragEnd = {
                        val threshold = 80f
                        when {
                            dragDelta < -threshold -> onNextMonth()
                            dragDelta > threshold -> onPreviousMonth()
                        }
                        dragDelta = 0f
                    },
                    onDragCancel = { dragDelta = 0f }
                )
            },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (row in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0..6) {
                    val day = row * 7 + col - leadingEmpty + 1
                    val date = if (day in 1..daysInMonth) {
                        LocalDate(currentMonth.year, currentMonth.monthNumber, day)
                    } else null
                    val dayItems = date?.let { itemsByDate[it] }.orEmpty()

                    DayCell(
                        date = date,
                        hasAlarm = dayItems.any { it.type == CalendarItemType.ALARM },
                        hasReminder = dayItems.any { it.type == CalendarItemType.REMINDER },
                        hasEvent = dayItems.any { it.type == CalendarItemType.EVENT },
                        isSelected = date == selectedDate,
                        isToday = date == today,
                        onClick = { date?.let(onDateClick) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate?,
    hasAlarm: Boolean,
    hasReminder: Boolean,
    hasEvent: Boolean,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textColor = when {
        date == null -> Color.Transparent
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isToday -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .aspectRatio(1.05f)
            .padding(2.dp)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(enabled = date != null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (date != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = KuttappiType.body.copy(
                        color = textColor,
                        fontWeight = if (isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                )
                if (hasAlarm || hasReminder || hasEvent) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (hasAlarm) IndicatorDot(if (isSelected) Color.White else KuttappiColors.Warning)
                        if (hasReminder) IndicatorDot(if (isSelected) Color.White else KuttappiColors.Success)
                        if (hasEvent) IndicatorDot(if (isSelected) Color.White else KuttappiColors.Info)
                    }
                }
            }
        }
    }
}

@Composable
private fun IndicatorDot(color: Color) {
    Box(
        modifier = Modifier
            .size(4.5.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
private fun DayDetailsSection(
    date: LocalDate,
    items: List<CalendarItem>,
    onEdit: (CalendarItem) -> Unit,
    onDelete: (CalendarItem) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val zone = TimeZone.of("Asia/Kolkata")
    val isMl = LocalIsMalayalam.current
    val nowIst = Clock.System.now().toLocalDateTime(TimeZone.of("Asia/Kolkata"))
    // Upcoming events first (earliest -> latest), then expired events at the bottom
    val sortedItems = items.sortedWith(
        compareBy<CalendarItem>(
            { it.date < nowIst.date || (it.date == nowIst.date && it.time < nowIst.time) },
            { it.time }
        )
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(KuttappiRadius.card),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(KuttappiSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = TimeUtils.formatDate(date.atStartOfDayIn(zone), zone),
                        style = KuttappiType.cardHeading.copy(color = MaterialTheme.colorScheme.onSurface)
                    )
                    Text(
                        text = if (items.isEmpty()) {
                            if (isMl) "പരിപാടികൾ ഒന്നും ഇല്ല" else "No scheduled items"
                        } else {
                            if (isMl) "${items.size} പരിപാടികൾ" else "${items.size} item${if (items.size != 1) "s" else ""}"
                        },
                        style = KuttappiType.caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
                GlassButton(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(KuttappiRadius.pill),
                    contentPadding = PaddingValues(horizontal = KuttappiSpacing.md, vertical = KuttappiSpacing.sm)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(KuttappiSpacing.xs))
                    Text(
                        if (isMl) "ചേർക്കുക" else "Add",
                        color = Color.White,
                        style = KuttappiType.caption.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            Spacer(modifier = Modifier.height(KuttappiSpacing.md))
            IosHairlineDivider()

            if (items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (isMl) "ഈ ദിവസം പരിപാടികൾ ഒന്നും ഇല്ല." else "Nothing scheduled for this date.",
                        style = KuttappiType.secondary.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(sortedItems, key = { "${it.type}_${it.id}" }) { item ->
                        val isExpired = item.date < nowIst.date || (item.date == nowIst.date && item.time < nowIst.time)
                        val accent = if (isExpired) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                        val monthShort = item.date.month.name.take(3)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (isExpired) 0.58f else 1f)
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Responsive Numeric Date Badge (never clips on tablets or large font scales)
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 52.dp)
                                    .heightIn(min = 54.dp)
                                    .clip(RoundedCornerShape(12.dp))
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
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.title,
                                    style = KuttappiType.cardHeading.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 2
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = formatTime12(item.time),
                                        style = KuttappiType.secondary.copy(
                                            color = accent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    if (isExpired) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = if (isMl) "കഴിഞ്ഞു" else "Ended",
                                                style = KuttappiType.metadata.copy(
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                        }
                                    }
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
                                            modifier = Modifier.size(13.dp),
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
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                GlassIconButton(
                                    onClick = { onEdit(item) },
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
                                    onClick = { onDelete(item) },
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
                        IosHairlineDivider()
                    }
                }
            }
        }
    }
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
