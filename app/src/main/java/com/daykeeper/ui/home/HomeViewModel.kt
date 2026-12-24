package com.daykeeper.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.usecase.CompleteEventUseCase
import com.daykeeper.domain.usecase.DeleteEventUseCase
import com.daykeeper.domain.usecase.GetOverdueRemindersUseCase
import com.daykeeper.domain.usecase.GetTodaysEventsUseCase
import com.daykeeper.domain.usecase.GetUpcomingEventsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getTodaysEventsUseCase: GetTodaysEventsUseCase,
    private val getUpcomingEventsUseCase: GetUpcomingEventsUseCase,
    private val getOverdueRemindersUseCase: GetOverdueRemindersUseCase,
    private val completeEventUseCase: CompleteEventUseCase,
    private val deleteEventUseCase: DeleteEventUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    init {
        loadData()
    }

    private fun loadData() {
        viewModelScope.launch {
            val overdue = runCatching { getOverdueRemindersUseCase.execute() }.getOrDefault(emptyList())
            combine(
                getTodaysEventsUseCase().distinctUntilChanged(),
                getUpcomingEventsUseCase(5).distinctUntilChanged()
            ) { today, upcoming ->
                HomeUiState(
                    todaysEvents = today,
                    nextEvent = upcoming.firstOrNull(),
                    overdueReminders = overdue,
                    isLoading = false
                )
            }.collect { _uiState.value = it }
        }
    }

    fun onEventClick(@Suppress("UNUSED_PARAMETER") event: Event) {}

    fun onCompleteEvent(eventId: Long) {
        viewModelScope.launch { completeEventUseCase.execute(eventId) }
    }

    fun onDeleteEvent(eventId: Long) {
        viewModelScope.launch { deleteEventUseCase.execute(eventId) }
    }

    fun onSnoozeReminder(@Suppress("UNUSED_PARAMETER") reminder: Reminder, @Suppress("UNUSED_PARAMETER") minutes: Long) {}

    fun refresh() {
        loadData()
    }
}

data class HomeUiState(
    val todaysEvents: List<Event> = emptyList(),
    val nextEvent: Event? = null,
    val overdueReminders: List<Reminder> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)
