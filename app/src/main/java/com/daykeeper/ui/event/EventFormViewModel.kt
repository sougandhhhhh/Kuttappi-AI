package com.daykeeper.ui.event

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daykeeper.domain.model.Alarm
import com.daykeeper.domain.model.AlarmRepeat
import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderPreset
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.domain.repository.AlarmRepository
import com.daykeeper.domain.usecase.CreateEventUseCase
import com.daykeeper.reminder.scheduler.KuttappiAlarmController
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

@HiltViewModel
class EventFormViewModel @Inject constructor(
    private val createEventUseCase: CreateEventUseCase,
    private val alarmRepository: AlarmRepository,
    private val alarmController: KuttappiAlarmController
) : ViewModel() {

    private val _uiState = MutableStateFlow(EventFormUiState())
    val uiState: StateFlow<EventFormUiState> = _uiState

    fun onEventNameChange(name: String) =
        _uiState.update { it.copy(eventName = name, validationError = null) }

    fun onEventDateChange(date: LocalDate) =
        _uiState.update { it.copy(eventDate = date, validationError = null) }

    fun onEventTimeChange(time: LocalTime) =
        _uiState.update { it.copy(eventTime = time, validationError = null) }

    fun onLocationChange(location: String) =
        _uiState.update { it.copy(location = location) }

    fun onAlarmEnabledChange(enabled: Boolean) =
        _uiState.update { it.copy(alarmEnabled = enabled, validationError = null) }

    fun onRemindBeforeChange(preset: ReminderPreset) =
        _uiState.update { it.copy(remindBefore = preset, customAlarmTime = null) }

    fun onCustomAlarmTimeSelected(time: LocalTime) =
        _uiState.update { it.copy(customAlarmTime = time) }

    fun onNotificationBeforeChange(preset: ReminderPreset) =
        _uiState.update { it.copy(notificationBefore = preset, customNotificationTime = null) }

    fun onCustomNotificationTimeSelected(time: LocalTime) =
        _uiState.update { it.copy(customNotificationTime = time) }

    fun onSaveEvent() {
        val state = _uiState.value
        val name = state.eventName.trim()
        if (name.isEmpty()) {
            _uiState.update { it.copy(validationError = "ദയവായി പരിപാടിയുടെ പേര് നൽകുക") }
            return
        }

        val eventInstant = state.eventDate.atTime(state.eventTime).toInstant(istZone)
        val eventMillis = eventInstant.toEpochMilliseconds()

        _uiState.update { it.copy(isSaving = true, validationError = null) }

        viewModelScope.launch {
            try {
                val reminders = if (state.alarmEnabled) {
                    val notifMillis = if (state.customNotificationTime != null) {
                        state.eventDate.atTime(state.customNotificationTime).toInstant(istZone).toEpochMilliseconds()
                    } else {
                        eventMillis - state.notificationBefore.minutesBefore * 60_000L
                    }.coerceAtLeast(System.currentTimeMillis() + 5_000L)
                    listOf(
                        Reminder(
                            eventId = 0L,
                            triggerAt = Instant.fromEpochMilliseconds(notifMillis),
                            type = if (state.customNotificationTime == null && state.notificationBefore.minutesBefore == 0L)
                                ReminderType.AtEventTime else ReminderType.BeforeEvent,
                            isEnabled = true
                        )
                    )
                } else {
                    emptyList()
                }

                val alarmLabel = state.customAlarmTime?.let { "കസ്റ്റം (${formatClock12(it)})" }
                    ?: malayalamPresetLabel(state.remindBefore)
                val notifLabel = state.customNotificationTime?.let { "കസ്റ്റം (${formatClock12(it)})" }
                    ?: malayalamPresetLabel(state.notificationBefore)

                val event = Event(
                    title = name,
                    description = if (state.alarmEnabled) {
                        "അലാറം: $alarmLabel • നോട്ടിഫിക്കേഷൻ: $notifLabel"
                    } else "",
                    startDateTime = eventInstant,
                    location = state.location.trim(),
                    categoryId = 1L
                )

                createEventUseCase.execute(event, reminders)

                if (state.alarmEnabled) {
                    val alarmMillis = if (state.customAlarmTime != null) {
                        state.eventDate.atTime(state.customAlarmTime).toInstant(istZone).toEpochMilliseconds()
                    } else {
                        eventMillis - state.remindBefore.minutesBefore * 60_000L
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
                                    validationError = "പരിപാടി സേവ് ചെയ്തു, പക്ഷേ അലാറം സെറ്റ് ചെയ്യാൻ കഴിഞ്ഞില്ല"
                                )
                            }
                            return@launch
                        }
                    }
                }

                _uiState.update { it.copy(isSaving = false, saveSuccess = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, validationError = "പരിപാടി സേവ് ചെയ്യാൻ കഴിഞ്ഞില്ല") }
            }
        }
    }

    fun resetForm() {
        _uiState.value = EventFormUiState()
    }
}

fun malayalamPresetLabel(preset: ReminderPreset): String = when (preset.minutesBefore) {
    0L -> "പരിപാടി സമയത്ത്"
    15L -> "15 മിനിറ്റ് മുമ്പ്"
    30L -> "30 മിനിറ്റ് മുമ്പ്"
    60L -> "1 മണിക്കൂർ മുമ്പ്"
    120L -> "2 മണിക്കൂർ മുമ്പ്"
    1440L -> "1 ദിവസം മുമ്പ്"
    2880L -> "2 ദിവസം മുമ്പ്"
    10080L -> "1 ആഴ്ച മുമ്പ്"
    else -> preset.name
}

data class EventFormUiState(
    val eventName: String = "",
    val eventDate: LocalDate = nowLocal().date,
    val eventTime: LocalTime = nowLocal().time,
    val location: String = "",
    val alarmEnabled: Boolean = false,
    val remindBefore: ReminderPreset = ReminderPreset.presets[0],
    val customAlarmTime: LocalTime? = null,
    val notificationBefore: ReminderPreset = ReminderPreset.presets[1],
    val customNotificationTime: LocalTime? = null,
    val isSaving: Boolean = false,
    val saveSuccess: Boolean = false,
    val validationError: String? = null
)

private fun formatClock12(time: LocalTime): String {
    val hour12 = when {
        time.hour == 0 -> 12
        time.hour > 12 -> time.hour - 12
        else -> time.hour
    }
    val ampm = if (time.hour >= 12) "PM" else "AM"
    return "%d:%02d %s".format(hour12, time.minute, ampm)
}
