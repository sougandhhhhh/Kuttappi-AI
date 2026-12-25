package com.daykeeper.ui.event

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daykeeper.domain.model.Alarm
import com.daykeeper.domain.model.AlarmRepeat
import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.domain.repository.AlarmRepository
import com.daykeeper.domain.repository.EventRepository
import com.daykeeper.domain.usecase.CreateEventUseCase
import com.daykeeper.domain.usecase.DeleteEventUseCase
import com.daykeeper.domain.usecase.UpdateEventUseCase
import com.daykeeper.reminder.scheduler.KuttappiAlarmController
import com.daykeeper.sync.CloudSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import javax.inject.Inject

private val istZone: TimeZone = TimeZone.of("Asia/Kolkata")
private fun nowLocal() = Clock.System.now().toLocalDateTime(istZone)

/** Default alert presets: 10, 20, and 30 minutes before the event. */
enum class AlertPresetMinutes(val minutes: Long) {
    TEN(10L),
    TWENTY(20L),
    THIRTY(30L)
}

@HiltViewModel
class EventFormViewModel @Inject constructor(
    private val createEventUseCase: CreateEventUseCase,
    private val updateEventUseCase: UpdateEventUseCase,
    private val deleteEventUseCase: DeleteEventUseCase,
    private val eventRepository: EventRepository,
    private val alarmRepository: AlarmRepository,
    private val alarmController: KuttappiAlarmController,
    private val cloudSyncManager: CloudSyncManager
) : ViewModel() {

    private var previousSyncId: String? = null

    private val _uiState = MutableStateFlow(EventFormUiState())
    val uiState: StateFlow<EventFormUiState> = _uiState

    fun loadEventForEdit(eventId: Long) {
        if (_uiState.value.editingEventId == eventId) return
        viewModelScope.launch {
            val event = runCatching { eventRepository.getEvent(eventId) }.getOrNull() ?: return@launch
            previousSyncId = cloudSyncManager.syncIdFor(event.title, event.startDateTime.toEpochMilliseconds())
            val dt = event.startDateTime.toLocalDateTime(istZone)
            val desc = event.description
            val hasAlarm = desc.contains("അലാറം") || desc.contains("Alarm", ignoreCase = true)
            val hasNotif = event.reminderIds.isNotEmpty() || desc.contains("നോട്ടിഫിക്കേഷൻ") || desc.contains("Notification", ignoreCase = true)

            val parsedAlarm = parseAlertSelection(desc, listOf("Alarm:", "അലാറം:"))
            val parsedNotif = parseAlertSelection(desc, listOf("Notification:", "നോട്ടിഫിക്കേഷൻ:"))

            _uiState.update {
                it.copy(
                    editingEventId = event.id,
                    eventName = event.title,
                    eventDate = dt.date,
                    eventTime = dt.time,
                    location = event.location,
                    alarmEnabled = hasAlarm,
                    alarmPreset = parsedAlarm.preset ?: AlertPresetMinutes.TEN,
                    customAlarmTime = parsedAlarm.customTime,
                    notificationEnabled = hasNotif,
                    notificationPreset = parsedNotif.preset ?: AlertPresetMinutes.TEN,
                    customNotificationTime = parsedNotif.customTime,
                    validationError = null
                )
            }
        }
    }

    fun deleteEditingEvent() {
        val id = _uiState.value.editingEventId ?: return
        viewModelScope.launch {
            val existing = runCatching { eventRepository.getEvent(id) }.getOrNull()
            runCatching { deleteEventUseCase.execute(id) }
            if (existing != null) {
                val dt = existing.startDateTime.toLocalDateTime(istZone)
                val matchingAlarms = runCatching { alarmRepository.getAllAlarms() }
                    .getOrDefault(emptyList())
                    .filter { it.date == dt.date && it.title.equals(existing.title, ignoreCase = true) }
                matchingAlarms.forEach { a ->
                    alarmController.cancelAlarm(a.id)
                    alarmRepository.deleteAlarm(a.id)
                }
                cloudSyncManager.pushDelete(existing.title, existing.startDateTime.toEpochMilliseconds())
            }
            _uiState.update { it.copy(saveSuccess = true) }
        }
    }

    private data class ParsedAlert(val preset: AlertPresetMinutes?, val customTime: LocalTime?)

    private fun parseAlertSelection(description: String, prefixes: List<String>): ParsedAlert {
        val segment = description.split("•")
            .map { it.trim() }
            .firstOrNull { part -> prefixes.any { p -> part.startsWith(p, ignoreCase = true) } }
            ?: return ParsedAlert(null, null)

        val customRegex = Regex("""\((\d{1,2}):(\d{2})\s*(AM|PM)\)""", RegexOption.IGNORE_CASE)
        customRegex.find(segment)?.let { match ->
            val h12 = match.groupValues[1].toIntOrNull() ?: return@let
            val min = match.groupValues[2].toIntOrNull() ?: return@let
            val ampm = match.groupValues[3].uppercase()
            val h24 = when {
                ampm == "AM" && h12 == 12 -> 0
                ampm == "PM" && h12 < 12 -> h12 + 12
                else -> h12
            }.coerceIn(0, 23)
            return ParsedAlert(null, LocalTime(h24, min.coerceIn(0, 59)))
        }

        val minsRegex = Regex("""(\d+)\s*(min|മിനിറ്റ്)""", RegexOption.IGNORE_CASE)
        minsRegex.find(segment)?.let { match ->
            val mins = match.groupValues[1].toLongOrNull()
            val preset = AlertPresetMinutes.entries.firstOrNull { it.minutes == mins }
            if (preset != null) return ParsedAlert(preset, null)
        }

        return ParsedAlert(null, null)
    }

    fun onEventNameChange(name: String) =
        _uiState.update { it.copy(eventName = name, validationError = null) }

    fun onEventDateChange(date: LocalDate) =
        _uiState.update { it.copy(eventDate = date, validationError = null) }

    fun onEventTimeChange(time: LocalTime) =
        _uiState.update { state ->
            // Clear custom times if they would now be after the new event time
            val alarmCustom = state.customAlarmTime?.takeIf { it <= time }
            val notifCustom = state.customNotificationTime?.takeIf { it <= time }
            state.copy(
                eventTime = time,
                customAlarmTime = alarmCustom,
                customNotificationTime = notifCustom,
                validationError = null
            )
        }

    fun onLocationChange(location: String) =
        _uiState.update { it.copy(location = location, validationError = null) }

    fun onAlarmEnabledChange(enabled: Boolean) =
        _uiState.update { it.copy(alarmEnabled = enabled, validationError = null) }

    fun onNotificationEnabledChange(enabled: Boolean) =
        _uiState.update { it.copy(notificationEnabled = enabled, validationError = null) }

    fun onAlarmPresetChange(preset: AlertPresetMinutes) =
        _uiState.update { it.copy(alarmPreset = preset, customAlarmTime = null) }

    fun onCustomAlarmTimeSelected(time: LocalTime) =
        _uiState.update { it.copy(customAlarmTime = time) }

    fun onNotificationPresetChange(preset: AlertPresetMinutes) =
        _uiState.update { it.copy(notificationPreset = preset, customNotificationTime = null) }

    fun onCustomNotificationTimeSelected(time: LocalTime) =
        _uiState.update { it.copy(customNotificationTime = time) }

    fun onSaveEvent() {
        val state = _uiState.value
        val name = cleanEventText(state.eventName)
        val loc = cleanEventText(state.location)
        if (name.isEmpty()) {
            _uiState.update { it.copy(validationError = "Please enter the event name / ദയവായി പരിപാടിയുടെ പേര് നൽകുക") }
            return
        }
        if (loc.isEmpty()) {
            _uiState.update { it.copy(validationError = "Please enter the location / ദയവായി സ്ഥലം നൽകുക") }
            return
        }

        val eventInstant = state.eventDate.atTime(state.eventTime).toInstant(istZone)
        val eventMillis = eventInstant.toEpochMilliseconds()

        _uiState.update { it.copy(isSaving = true, validationError = null) }

        viewModelScope.launch {
            try {
                val reminders = if (state.notificationEnabled) {
                    val notifMillis = if (state.customNotificationTime != null) {
                        state.eventDate.atTime(state.customNotificationTime).toInstant(istZone).toEpochMilliseconds()
                            .coerceAtMost(eventMillis)
                    } else {
                        eventMillis - state.notificationPreset.minutes * 60_000L
                    }.coerceAtLeast(System.currentTimeMillis() + 5_000L)
                    listOf(
                        Reminder(
                            eventId = state.editingEventId ?: 0L,
                            triggerAt = Instant.fromEpochMilliseconds(notifMillis),
                            type = ReminderType.BeforeEvent,
                            isEnabled = true
                        )
                    )
                } else {
                    emptyList()
                }

                val descParts = mutableListOf<String>()
                if (state.alarmEnabled) {
                    val label = state.customAlarmTime?.let { "Custom (${formatClock12(it)})" }
                        ?: "${state.alarmPreset.minutes} min before"
                    descParts.add("Alarm: $label")
                }
                if (state.notificationEnabled) {
                    val label = state.customNotificationTime?.let { "Custom (${formatClock12(it)})" }
                        ?: "${state.notificationPreset.minutes} min before"
                    descParts.add("Notification: $label")
                }

                val event = Event(
                    id = state.editingEventId ?: 0L,
                    title = name,
                    description = descParts.joinToString(" • "),
                    startDateTime = eventInstant,
                    location = loc,
                    categoryId = 1L
                )

                if (state.editingEventId != null) {
                    updateEventUseCase.execute(event, reminders)
                } else {
                    createEventUseCase.execute(event, reminders)
                }

                if (state.alarmEnabled) {
                    val alarmMillis = if (state.customAlarmTime != null) {
                        state.eventDate.atTime(state.customAlarmTime).toInstant(istZone).toEpochMilliseconds()
                            .coerceAtMost(eventMillis)
                    } else {
                        eventMillis - state.alarmPreset.minutes * 60_000L
                    }
                    if (alarmMillis > System.currentTimeMillis()) {
                        val alarmDt = Instant.fromEpochMilliseconds(alarmMillis).toLocalDateTime(istZone)
                        val alarm = Alarm(
                            title = name,
                            date = alarmDt.date,
                            time = alarmDt.time,
                            triggerAtMillis = alarmMillis,
                            repeat = AlarmRepeat.NONE,
                            isEnabled = true
                        )
                        val alarmId = alarmRepository.insertAlarm(alarm)
                        val res = alarmController.scheduleAlarm(alarm.withId(alarmId))
                        if (!res.scheduled) {
                            alarmRepository.deleteAlarm(alarmId)
                            _uiState.update {
                                it.copy(
                                    isSaving = false,
                                    validationError = "Event saved, but could not schedule alarm"
                                )
                            }
                            return@launch
                        }
                    }
                }

                _uiState.update { it.copy(isSaving = false, saveSuccess = true) }
                // Push live to Neon Postgres for instant 4-device sync
                val alarmMins = if (state.alarmEnabled) {
                    if (state.customAlarmTime != null) {
                        ((eventMillis - state.eventDate.atTime(state.customAlarmTime).toInstant(istZone).toEpochMilliseconds()) / 60_000L).toInt().coerceAtLeast(0)
                    } else state.alarmPreset.minutes.toInt()
                } else 0
                val notifMins = if (state.notificationEnabled) {
                    if (state.customNotificationTime != null) {
                        ((eventMillis - state.eventDate.atTime(state.customNotificationTime).toInstant(istZone).toEpochMilliseconds()) / 60_000L).toInt().coerceAtLeast(0)
                    } else state.notificationPreset.minutes.toInt()
                } else 0
                cloudSyncManager.pushEvent(
                    event = event,
                    alarmEnabled = state.alarmEnabled,
                    alarmMinutesBefore = alarmMins,
                    notificationEnabled = state.notificationEnabled,
                    notificationMinutesBefore = notifMins,
                    previousSyncId = previousSyncId
                )
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, validationError = "Could not save event") }
            }
        }
    }

    fun resetForm() {
        previousSyncId = null
        _uiState.value = EventFormUiState()
    }
}

data class EventFormUiState(
    val editingEventId: Long? = null,
    val eventName: String = "",
    val eventDate: LocalDate = nowLocal().date,
    val eventTime: LocalTime = nowLocal().time,
    val location: String = "",
    val alarmEnabled: Boolean = false,
    val notificationEnabled: Boolean = false,
    val alarmPreset: AlertPresetMinutes = AlertPresetMinutes.TEN,
    val customAlarmTime: LocalTime? = null,
    val notificationPreset: AlertPresetMinutes = AlertPresetMinutes.TEN,
    val customNotificationTime: LocalTime? = null,
    val isSaving: Boolean = false,
    val saveSuccess: Boolean = false,
    val validationError: String? = null
)

private fun cleanEventText(text: String): String {
    val trimmed = text.trim().replace(Regex("\\s+"), " ")
    if (trimmed.isEmpty()) return trimmed
    return trimmed.split(" ").joinToString(" ") { word ->
        val allAscii = word.all { it.code < 128 }
        when {
            !allAscii -> word
            word.length in 2..4 && word == word.uppercase() && word.all { it.isLetter() } -> word
            else -> word.lowercase().replaceFirstChar { it.uppercase() }
        }
    }
}

private fun formatClock12(time: LocalTime): String {
    val hour12 = when {
        time.hour == 0 -> 12
        time.hour > 12 -> time.hour - 12
        else -> time.hour
    }
    val ampm = if (time.hour >= 12) "PM" else "AM"
    return "%d:%02d %s".format(hour12, time.minute, ampm)
}
