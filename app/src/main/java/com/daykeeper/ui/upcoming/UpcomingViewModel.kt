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
import com.daykeeper.sync.CloudSyncManager
import com.daykeeper.voice.ai.GeminiClient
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
    private val alarmController: KuttappiAlarmController,
    private val cloudSyncManager: CloudSyncManager,
    private val geminiClient: GeminiClient
) : ViewModel() {

    private var currentIsMl: Boolean = false
    private var translations: Map<String, String> = emptyMap()

    fun setLanguageMode(isMl: Boolean) {
        currentIsMl = isMl
        translateDisplayedItems()
    }

    private fun translateDisplayedItems() {
        val rawTexts = allEvents.flatMap { listOf(it.title, it.location) }.filter { it.isNotBlank() }.distinct()
        if (rawTexts.isEmpty()) return
        val modeSnapshot = currentIsMl
        viewModelScope.launch {
            val result = geminiClient.translateBatch(rawTexts, toMalayalam = modeSnapshot)
            if (currentIsMl == modeSnapshot && result.isNotEmpty()) {
                translations = result
                rebuildList()
            }
        }
    }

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
        viewModelScope.launch {
            cloudSyncManager.syncVersion.collect {
                refresh()
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            allEvents = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
            rebuildList()
            translateDisplayedItems()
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
                val existing = runCatching { eventRepository.getEvent(item.id) }.getOrNull()
                deleteEventUseCase.execute(item.id)
                if (existing != null) {
                    cloudSyncManager.pushDelete(existing.title, existing.startDateTime.toEpochMilliseconds())
                }
                refresh()
            }
        }
    }

    private fun rebuildList() {
        val nowInstant = Clock.System.now()
        val today = nowInstant.toLocalDateTime(istZone).date
        val maxDate = _uiState.value.selectedRange.days?.let { today.plus(it, DateTimeUnit.DAY) }

        val items = mutableListOf<CalendarItem>()

        // Upcoming shows strictly future EVENTS only (with alarm/notification badges)
        allEvents.forEach { event ->
            val dt = event.startDateTime.toLocalDateTime(istZone)
            val isFuture = event.startDateTime >= nowInstant
            val inRange = isFuture && dt.date >= today && (maxDate == null || dt.date <= maxDate)
            if (inRange && event.status != EventStatus.Cancelled) {
                val desc = event.description
                val hasMatchingAlarm = allAlarms.any { alarm ->
                    alarm.date == dt.date && alarm.title.equals(event.title, ignoreCase = true)
                } || desc.contains("അലാറം") || desc.contains("Alarm", ignoreCase = true)
                val hasMatchingNotif = event.categoryId == 2L || event.reminderIds.isNotEmpty() ||
                    desc.contains("നോട്ടിഫിക്കേഷൻ") || desc.contains("Notification", ignoreCase = true)

                items.add(
                    CalendarItem(
                        id = event.id,
                        type = if (event.categoryId == 2L) CalendarItemType.REMINDER else CalendarItemType.EVENT,
                        title = translations[event.title] ?: event.title,
                        subtitle = desc,
                        location = translations[event.location] ?: event.location,
                        date = dt.date,
                        time = dt.time,
                        isCompleted = event.status == EventStatus.Completed,
                        hasAlarm = hasMatchingAlarm,
                        hasNotification = hasMatchingNotif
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
