package com.daykeeper.ui.calendar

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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import javax.inject.Inject

enum class CalendarItemType {
    ALARM,
    REMINDER,
    EVENT
}

data class CalendarItem(
    val id: Long,
    val type: CalendarItemType,
    val title: String,
    val subtitle: String,
    val location: String,
    val date: LocalDate,
    val time: LocalTime,
    val isEnabled: Boolean = true,
    val isCompleted: Boolean = false,
    val hasAlarm: Boolean = false,
    val hasNotification: Boolean = false
)

private val istZone: TimeZone = TimeZone.of("Asia/Kolkata")
private fun todayIst(): LocalDate = Clock.System.now().toLocalDateTime(istZone).date

@HiltViewModel
class CalendarViewModel @Inject constructor(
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
                rebuildItems()
            }
        }
    }

    private val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState

    private var allEvents: List<Event> = emptyList()
    private var allAlarms: List<Alarm> = emptyList()

    init {
        viewModelScope.launch {
            alarmRepository.observeAllAlarms().collect { alarms ->
                allAlarms = alarms
                rebuildItems()
            }
        }
        viewModelScope.launch {
            cloudSyncManager.syncVersion.collect {
                refreshEvents()
            }
        }
        refreshEvents()
    }

    fun refreshEvents() {
        viewModelScope.launch {
            allEvents = runCatching { eventRepository.getAllEvents() }.getOrDefault(emptyList())
            rebuildItems()
            translateDisplayedItems()
        }
    }

    private fun rebuildItems() {
        val items = mutableListOf<CalendarItem>()
        allEvents.forEach { event ->
            val dt = event.startDateTime.toLocalDateTime(istZone)
            val isReminder = event.categoryId == 2L
            val desc = event.description
            val hasMatchingAlarm = allAlarms.any { alarm ->
                alarm.date == dt.date && alarm.title.equals(event.title, ignoreCase = true)
            } || desc.contains("അലാറം") || desc.contains("Alarm", ignoreCase = true)
            val hasMatchingNotif = isReminder || event.reminderIds.isNotEmpty() ||
                desc.contains("നോട്ടിഫിക്കേഷൻ") || desc.contains("Notification", ignoreCase = true)

            items.add(
                CalendarItem(
                    id = event.id,
                    type = if (isReminder) CalendarItemType.REMINDER else CalendarItemType.EVENT,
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
        _uiState.update { it.copy(allItems = items.sortedWith(compareBy({ item -> item.date }, { item -> item.time })), isLoading = false) }
    }

    fun onNextMonth() = _uiState.update {
        it.copy(currentMonth = it.currentMonth.plus(1, DateTimeUnit.MONTH))
    }

    fun onPreviousMonth() = _uiState.update {
        it.copy(currentMonth = it.currentMonth.minus(1, DateTimeUnit.MONTH))
    }

    fun onToday() {
        val today = todayIst()
        _uiState.update { it.copy(currentMonth = today, selectedDate = today) }
        refreshEvents()
    }

    fun onDayClick(date: LocalDate) = _uiState.update { it.copy(selectedDate = date) }

    fun toggleAlarm(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            alarmRepository.setAlarmEnabled(id, enabled)
            val alarm = alarmRepository.getAlarm(id) ?: return@launch
            if (enabled) alarmController.scheduleAlarm(alarm) else alarmController.cancelAlarm(id)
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
                refreshEvents()
            }
        }
    }

    fun completeItem(item: CalendarItem) {
        if (item.type == CalendarItemType.ALARM) return
        viewModelScope.launch {
            completeEventUseCase.execute(item.id)
            refreshEvents()
        }
    }
}

data class CalendarUiState(
    val currentMonth: LocalDate = todayIst(),
    val selectedDate: LocalDate = todayIst(),
    val allItems: List<CalendarItem> = emptyList(),
    val isLoading: Boolean = true
)
