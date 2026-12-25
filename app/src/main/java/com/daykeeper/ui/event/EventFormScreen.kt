package com.daykeeper.ui.event

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.graphics.SolidColor
import com.daykeeper.ui.components.GlassButton
import com.daykeeper.ui.components.glassBorder
import com.daykeeper.ui.components.glassGradient
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.daykeeper.domain.model.ReminderPreset
import com.daykeeper.ui.components.IosCard
import com.daykeeper.ui.components.IosHairlineDivider
import com.daykeeper.ui.components.IosSectionHeader
import com.daykeeper.ui.components.IosSegmentedToggle
import com.daykeeper.ui.theme.KuttappiColors
import com.daykeeper.ui.theme.KuttappiSpacing
import com.daykeeper.ui.theme.KuttappiType
import com.daykeeper.ui.theme.LocalIsMalayalam
import com.daykeeper.ui.theme.Typography
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

@Composable
fun EventFormScreen(
    eventId: Long? = null,
    onSave: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onCancel: () -> Unit = {},
    onAddWithAi: () -> Unit = {},
    viewModel: EventFormViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val isMl = LocalIsMalayalam.current
    val context = LocalContext.current
    var showTimeDialog by remember { mutableStateOf(false) }
    var showCustomAlarmDialog by remember { mutableStateOf(false) }
    var showCustomNotifDialog by remember { mutableStateOf(false) }
    var showUnsaveConfirm by remember { mutableStateOf(false) }
    val isEditing = eventId != null || uiState.editingEventId != null

    if (showUnsaveConfirm) {
        AlertDialog(
            onDismissRequest = { showUnsaveConfirm = false },
            title = {
                Text(
                    if (isMl) "പരിപാടി നീക്കം ചെയ്യട്ടെ?" else "Unsave Event?",
                    style = KuttappiType.cardHeading
                )
            },
            text = {
                Text(
                    if (isMl) "ഈ പരിപാടി സേവ് ലിസ്റ്റിൽ നിന്ന് നീക്കം ചെയ്യണമെന്ന് ഉറപ്പാണോ?"
                    else "Remove this event from all synced devices?",
                    style = KuttappiType.body
                )
            },
            confirmButton = {
                GlassButton(
                    onClick = {
                        showUnsaveConfirm = false
                        viewModel.deleteEditingEvent()
                    },
                    shape = RoundedCornerShape(12.dp),
                    containerColor = KuttappiColors.Error
                ) {
                    Text(if (isMl) "നീക്കം ചെയ്യുക" else "Unsave", color = Color.White, style = KuttappiType.buttonLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnsaveConfirm = false }) {
                    Text(if (isMl) "റദ്ദാക്കുക" else "Cancel")
                }
            }
        )
    }

    LaunchedEffect(eventId) {
        if (eventId != null) {
            viewModel.loadEventForEdit(eventId)
        }
    }

    LaunchedEffect(uiState.saveSuccess) {
        if (uiState.saveSuccess) {
            viewModel.resetForm()
            onSave()
        }
    }

    fun oneHourBefore(time: LocalTime): LocalTime {
        val total = (time.hour * 60 + time.minute - 60).coerceAtLeast(0)
        return LocalTime(total / 60, total % 60)
    }

    fun openDatePicker() {
        DatePickerDialog(
            context,
            { _, year, month, day -> viewModel.onEventDateChange(LocalDate(year, month + 1, day)) },
            uiState.eventDate.year,
            uiState.eventDate.monthNumber - 1,
            uiState.eventDate.dayOfMonth
        ).show()
    }

    if (showTimeDialog) {
        KuttappiTimePickerDialog(
            initialTime = uiState.eventTime,
            onDismiss = { showTimeDialog = false },
            onConfirm = { picked ->
                viewModel.onEventTimeChange(picked)
                showTimeDialog = false
            }
        )
    }

    if (showCustomAlarmDialog) {
        KuttappiDigitalTimerDialog(
            title = if (isMl) "അലാറം സമയം" else "Alarm Alert Time",
            initialTime = uiState.customAlarmTime ?: oneHourBefore(uiState.eventTime),
            maxTime = uiState.eventTime,
            onDismiss = { showCustomAlarmDialog = false },
            onConfirm = { picked ->
                viewModel.onCustomAlarmTimeSelected(picked)
                showCustomAlarmDialog = false
            }
        )
    }

    if (showCustomNotifDialog) {
        KuttappiDigitalTimerDialog(
            title = if (isMl) "നോട്ടിഫിക്കേഷൻ സമയം" else "Notification Time",
            initialTime = uiState.customNotificationTime ?: oneHourBefore(uiState.eventTime),
            maxTime = uiState.eventTime,
            onDismiss = { showCustomNotifDialog = false },
            onConfirm = { picked ->
                viewModel.onCustomNotificationTimeSelected(picked)
                showCustomNotifDialog = false
            }
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            // Bold iOS Large Title
            item {
                Text(
                    text = when {
                        isEditing && isMl -> "പരിപാടി തിരുത്തുക"
                        isEditing -> "Edit Event"
                        isMl -> "പുതിയ പരിപാടി"
                        else -> "New Event"
                    },
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                )
            }

            // Quick option: Add with Kuttappi AI voice assistant (shown only when creating new)
            if (!isEditing) item {
                Surface(
                    onClick = onAddWithAi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 6.dp,
                            shape = RoundedCornerShape(18.dp),
                            ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ),
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Transparent,
                    border = glassBorder(isAccent = false, width = 0.9.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(glassGradient(MaterialTheme.colorScheme.primaryContainer, isAccent = false))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isMl) "കുട്ടാപ്പി AI വഴി ചേർക്കുക" else "Add with Kuttappi AI",
                                style = KuttappiType.cardHeading.copy(
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                            Text(
                                text = if (isMl) "സംസാരിച്ച് എളുപ്പത്തിൽ സെറ്റ് ചെയ്യൂ"
                                else "Speak naturally to set event & alarm",
                                style = KuttappiType.caption.copy(
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                )
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Validation error
            uiState.validationError?.let { err ->
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            err,
                            style = KuttappiType.secondary.copy(color = MaterialTheme.colorScheme.onErrorContainer),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Group 1: 1. Event Name & 3. Location (Clean iOS Inset Grouped Inputs)
            item {
                IosCard(contentPadding = 0.dp) {
                    IosInputRow(
                        icon = Icons.Filled.Event,
                        iconTint = KuttappiColors.Info,
                        placeholder = if (isMl) "1. പരിപാടിയുടെ പേര്" else "1. Event Name",
                        value = uiState.eventName,
                        onValueChange = { viewModel.onEventNameChange(it) }
                    )
                    IosHairlineDivider(modifier = Modifier.padding(start = 58.dp))
                    IosInputRow(
                        icon = Icons.Filled.LocationOn,
                        iconTint = KuttappiColors.Success,
                        placeholder = if (isMl) "3. സ്ഥലം" else "3. Location",
                        value = uiState.location,
                        onValueChange = { viewModel.onLocationChange(it) }
                    )
                }
            }

            // Group 2: 2. Event Time (Date & Time)
            item {
                Column {
                    IosSectionHeader(title = if (isMl) "2. പരിപാടിയുടെ സമയം" else "2. Event Time")
                    IosCard(contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IosDateTimePill(
                                label = if (isMl) "തീയതി" else "Date",
                                value = formatDatePretty(uiState.eventDate),
                                icon = Icons.Filled.Event,
                                tint = KuttappiColors.Info,
                                onClick = { openDatePicker() },
                                modifier = Modifier.weight(1.1f)
                            )
                            IosDateTimePill(
                                label = if (isMl) "സമയം" else "Time",
                                value = formatTime12(uiState.eventTime),
                                icon = Icons.Filled.AccessTime,
                                tint = KuttappiColors.Warning,
                                onClick = { showTimeDialog = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Group 3: 4. Alert Details — independent Alarm & Notification Yes/No toggles
            item {
                Column {
                    IosSectionHeader(title = if (isMl) "4. അലർട്ട് വിശദാംശങ്ങൾ" else "4. Alert Details")
                    IosCard(contentPadding = 14.dp) {
                        // Alarm section (independent Yes/No)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Alarm,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = KuttappiColors.Warning
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (isMl) "അലാറം" else "Alarm",
                                    style = KuttappiType.cardHeading.copy(fontSize = 15.sp)
                                )
                            }
                            if (uiState.alarmEnabled) {
                                IosPillChip(
                                    label = uiState.customAlarmTime?.let {
                                        if (isMl) "കസ്റ്റം (${formatTime12(it)})" else "Custom (${formatTime12(it)})"
                                    } ?: if (isMl) "കസ്റ്റം" else "Custom",
                                    selected = uiState.customAlarmTime != null,
                                    onClick = { showCustomAlarmDialog = true }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        IosSegmentedToggle(
                            firstLabel = if (isMl) "വേണ്ട" else "No",
                            secondLabel = if (isMl) "വേണം" else "Yes",
                            isSecondSelected = uiState.alarmEnabled,
                            onSelectFirst = { viewModel.onAlarmEnabledChange(false) },
                            onSelectSecond = { viewModel.onAlarmEnabledChange(true) }
                        )
                        AnimatedVisibility(visible = uiState.alarmEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AlertPresetMinutes.entries.forEach { preset ->
                                    IosPillChip(
                                        label = if (isMl) "${preset.minutes} മിനിറ്റ്" else "${preset.minutes} min",
                                        selected = uiState.customAlarmTime == null && uiState.alarmPreset == preset,
                                        onClick = { viewModel.onAlarmPresetChange(preset) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        IosHairlineDivider()
                        Spacer(modifier = Modifier.height(16.dp))

                        // Notification section (independent Yes/No)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Notifications,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = KuttappiColors.Success
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (isMl) "നോട്ടിഫിക്കേഷൻ" else "Notification",
                                    style = KuttappiType.cardHeading.copy(fontSize = 15.sp)
                                )
                            }
                            if (uiState.notificationEnabled) {
                                IosPillChip(
                                    label = uiState.customNotificationTime?.let {
                                        if (isMl) "കസ്റ്റം (${formatTime12(it)})" else "Custom (${formatTime12(it)})"
                                    } ?: if (isMl) "കസ്റ്റം" else "Custom",
                                    selected = uiState.customNotificationTime != null,
                                    onClick = { showCustomNotifDialog = true }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        IosSegmentedToggle(
                            firstLabel = if (isMl) "വേണ്ട" else "No",
                            secondLabel = if (isMl) "വേണം" else "Yes",
                            isSecondSelected = uiState.notificationEnabled,
                            onSelectFirst = { viewModel.onNotificationEnabledChange(false) },
                            onSelectSecond = { viewModel.onNotificationEnabledChange(true) }
                        )
                        AnimatedVisibility(visible = uiState.notificationEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AlertPresetMinutes.entries.forEach { preset ->
                                    IosPillChip(
                                        label = if (isMl) "${preset.minutes} മിനിറ്റ്" else "${preset.minutes} min",
                                        selected = uiState.customNotificationTime == null && uiState.notificationPreset == preset,
                                        onClick = { viewModel.onNotificationPresetChange(preset) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Crisp iOS Glass Primary CTA Button
            item {
                Spacer(modifier = Modifier.height(4.dp))
                GlassButton(
                    onClick = { viewModel.onSaveEvent() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    enabled = !uiState.isSaving,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    isAccent = true
                ) {
                    if (uiState.isSaving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            text = when {
                                isEditing && isMl -> "മാറ്റങ്ങൾ സേവ് ചെയ്യുക"
                                isEditing -> "Update Event"
                                isMl -> "പരിപാടി സേവ് ചെയ്യുക"
                                else -> "Save Event"
                            },
                            color = Color.White,
                            style = KuttappiType.buttonLabel.copy(fontSize = 16.sp)
                        )
                    }
                }
            }

            // Unsave Event button shown only while editing an existing event
            if (isEditing) {
                item {
                    GlassButton(
                        onClick = { showUnsaveConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        enabled = !uiState.isSaving,
                        shape = RoundedCornerShape(16.dp),
                        containerColor = KuttappiColors.Error,
                        isAccent = true
                    ) {
                        Text(
                            if (isMl) "പരിപാടി നീക്കം ചെയ്യുക" else "Unsave Event",
                            color = Color.White,
                            style = KuttappiType.buttonLabel.copy(fontSize = 15.sp)
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun IosInputRow(
    icon: ImageVector,
    iconTint: Color,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = KuttappiType.body.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = KuttappiType.body.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun IosDateTimePill(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(14.dp),
                ambientColor = Color.Black.copy(alpha = 0.06f),
                spotColor = Color.Black.copy(alpha = 0.08f)
            )
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = glassBorder(isAccent = false, width = 0.8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(glassGradient(MaterialTheme.colorScheme.surfaceVariant, isAccent = false))
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(17.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    label,
                    style = KuttappiType.metadata.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                )
                Text(
                    value,
                    style = KuttappiType.cardHeading.copy(fontSize = 14.sp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun IosPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.shadow(
            elevation = if (selected) 5.dp else 2.dp,
            shape = RoundedCornerShape(999.dp),
            ambientColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.06f),
            spotColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.08f)
        ),
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        border = glassBorder(isAccent = selected, width = 0.8.dp)
    ) {
        Box(
            modifier = Modifier
                .background(
                    glassGradient(
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        isAccent = selected
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = KuttappiType.caption.copy(
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

private fun englishShortPreset(preset: ReminderPreset): String = when (preset.minutesBefore) {
    15L -> "15 min"
    30L -> "30 min"
    60L -> "1 hour"
    else -> preset.name
}

private fun formatDatePretty(date: LocalDate): String {
    val mon = date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "${date.dayOfMonth} $mon ${date.year}"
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

/**
 * Digital timer input dialog (NO analog clock dial) restricted so custom alert time
 * cannot be set after the event's time.
 */
@Composable
private fun KuttappiDigitalTimerDialog(
    title: String,
    initialTime: LocalTime,
    maxTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit
) {
    val isMl = LocalIsMalayalam.current
    val state = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = false
    )
    val picked = LocalTime(state.hour, state.minute)
    val isAfterEvent = picked > maxTime

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = Typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isMl) "പരിപാടി സമയം: ${formatTime12(maxTime)}" else "Event time: ${formatTime12(maxTime)}",
                    style = KuttappiType.caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                TimeInput(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        timeSelectorSelectedContentColor = MaterialTheme.colorScheme.primary,
                        periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.primary,
                        periodSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimary
                    )
                )

                if (isAfterEvent) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isMl) "പരിപാടി സമയത്തിന് ശേഷം അലർട്ട് വെക്കാൻ കഴിയില്ല."
                        else "Alert time cannot be after the event time.",
                        style = KuttappiType.caption.copy(color = KuttappiColors.Error),
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(if (isMl) "റദ്ദാക്കുക" else "Cancel", style = Typography.labelLarge)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    GlassButton(
                        enabled = !isAfterEvent,
                        onClick = { onConfirm(picked) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text(
                            if (isMl) "ശരി" else "OK",
                            color = Color.White,
                            style = Typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KuttappiTimePickerDialog(
    initialTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit
) {
    val isMl = LocalIsMalayalam.current
    val state = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = false
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isMl) "സമയം തിരഞ്ഞെടുക്കുക" else "Select Time",
                    style = Typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                TimePicker(
                    state = state,
                    layoutType = androidx.compose.material3.TimePickerLayoutType.Vertical,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        selectorColor = MaterialTheme.colorScheme.primary,
                        timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        timeSelectorSelectedContentColor = MaterialTheme.colorScheme.primary,
                        periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.primary,
                        periodSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimary
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(if (isMl) "റദ്ദാക്കുക" else "Cancel", style = Typography.labelLarge)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    GlassButton(
                        onClick = { onConfirm(LocalTime(state.hour, state.minute)) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text(
                            if (isMl) "ശരി" else "OK",
                            color = Color.White,
                            style = Typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}
