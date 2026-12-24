package com.daykeeper.ui.upcoming

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daykeeper.domain.model.Alarm
import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.EventStatus
import com.daykeeper.domain.repository.AlarmRepository
import com.daykeeper.domain.repository.EventRepository
import com.daykeeper.domain.usecase.CompleteEventUseCase
import com.daykeeper.domain.usecase.DeleteEventUseCase
import com.daykeeper.reminder.scheduler.KuttappiAlarmController
import com.daykeeper.ui.calendar.CalendarItem
import com.daykeeper.ui.calendar.CalendarItemType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import javax.inject.Inject

enum class UpcomingRange(val label: String, val days: Int?) {
    TODAY("Today", 0),
    NEXT_3_DAYS("Next 3 days", 3),
    NEXT_7_DAYS("Next 7 days", 7),
    NEXT_14_DAYS("Next 14 days", 14),
    NEXT_30_DAYS("Next 30 days", 30),
    ALL("All upcoming", null)
}

private val istZone = TimeZone.of("Asia/Kolkata")

@HiltViewModel
class UpcomingViewModel @Inject constructor(
    private val alarmRepository: AlarmRepository,
    private val eventRepository: EventRepository,
    private val completeEventUseCase: CompleteEventUseCase,
    private val deleteEventUseCase: DeleteEventUseCase,
    private val alarmController: KuttappiAlarmController
) : ViewModel() {

    private val _uiState = MutableStateFlow(UpcomingUiState())
    val uiState: StateFlow<UpcomingUiState> = _uiState

    private var allAlarms: List<Alarm> = emptyList()
    private var allEvents: List<Event> = emptyList()

    init {
        viewModelScope.launch {
            alarmRepository.observeAllAlarms().collect { alarms ->
                allAlarms = alarms
                rebuildList()
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            allEvents = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
            rebuildList()
        }
    }

    fun onRangeSelected(range: UpcomingRange) {
        _uiState.update { it.copy(selectedRange = range) }
        rebuildList()
    }

    fun toggleAlarm(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            alarmRepository.setAlarmEnabled(id, enabled)
            val alarm = alarmRepository.getAlarm(id) ?: return@launch
            if (enabled) alarmController.scheduleAlarm(alarm) else alarmController.cancelAlarm(id)
        }
    }

    fun completeItem(item: CalendarItem) {
        if (item.type == CalendarItemType.ALARM) return
        viewModelScope.launch {
            completeEventUseCase.execute(item.id)
            refresh()
        }
    }

    fun deleteItem(item: CalendarItem) {
        viewModelScope.launch {
            if (item.type == CalendarItemType.ALARM) {
                alarmController.cancelAlarm(item.id)
                alarmRepository.deleteAlarm(item.id)
            } else {
                deleteEventUseCase.execute(item.id)
                refresh()
            }
        }
    }

    private fun rebuildList() {
        val nowInstant = Clock.System.now()
        val nowMillis = nowInstant.toEpochMilliseconds()
        val today = nowInstant.toLocalDateTime(istZone).date
        val maxDate = _uiState.value.selectedRange.days?.let { today.plus(it, DateTimeUnit.DAY) }

        val items = mutableListOf<CalendarItem>()

        allAlarms.forEach { alarm ->
            // Only strictly future alarms in Upcoming (past/attended stay in Calendar)
            val isFuture = alarm.triggerAtMillis >= nowMillis
            val inRange = isFuture && alarm.date >= today && (maxDate == null || alarm.date <= maxDate)
            if (inRange) {
                items.add(
                    CalendarItem(
                        id = alarm.id,
                        type = CalendarItemType.ALARM,
                        title = alarm.title,
                        subtitle = alarm.repeat.label,
                        location = "",
                        date = alarm.date,
                        time = alarm.time,
                        isEnabled = alarm.isEnabled
                    )
                )
            }
        }

        allEvents.forEach { event ->
            val dt = event.startDateTime.toLocalDateTime(istZone)
            // Only strictly future events in Upcoming (past/attended stay in Calendar)
            val isFuture = event.startDateTime >= nowInstant
            val inRange = isFuture && dt.date >= today && (maxDate == null || dt.date <= maxDate)
            if (inRange && event.status != EventStatus.Cancelled) {
                items.add(
                    CalendarItem(
                        id = event.id,
                        type = if (event.categoryId == 2L) CalendarItemType.REMINDER else CalendarItemType.EVENT,
                        title = event.title,
                        subtitle = event.description,
                        location = event.location,
                        date = dt.date,
                        time = dt.time,
                        isCompleted = event.status == EventStatus.Completed
                    )
                )
            }
        }

        _uiState.update {
            it.copy(
                items = items.sortedWith(compareBy({ item -> item.date }, { item -> item.time })),
                isLoading = false
            )
        }
    }
}

data class UpcomingUiState(
    val selectedRange: UpcomingRange = UpcomingRange.NEXT_7_DAYS,
    val items: List<CalendarItem> = emptyList(),
    val isLoading: Boolean = true
)
