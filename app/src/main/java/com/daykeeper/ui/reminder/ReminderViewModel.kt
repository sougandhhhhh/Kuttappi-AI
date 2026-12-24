package com.daykeeper.ui.reminder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.usecase.CleanupOldRemindersUseCase
import com.daykeeper.domain.usecase.DeleteReminderUseCase
import com.daykeeper.domain.usecase.GetDeliveredRemindersUseCase
import com.daykeeper.domain.usecase.GetOverdueRemindersUseCase
import com.daykeeper.domain.usecase.GetPendingRemindersUseCase
import com.daykeeper.domain.usecase.GetSnoozedRemindersUseCase
import com.daykeeper.domain.usecase.MarkReminderDeliveredUseCase
import com.daykeeper.domain.usecase.RescheduleReminderUseCase
import com.daykeeper.domain.usecase.SnoozeReminderUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject

@HiltViewModel
class ReminderViewModel @Inject constructor(
    private val getPendingRemindersUseCase: GetPendingRemindersUseCase,
    private val getOverdueRemindersUseCase: GetOverdueRemindersUseCase,
    private val getDeliveredRemindersUseCase: GetDeliveredRemindersUseCase,
    private val getSnoozedRemindersUseCase: GetSnoozedRemindersUseCase,
    private val snoozeReminderUseCase: SnoozeReminderUseCase,
    private val rescheduleReminderUseCase: RescheduleReminderUseCase,
    private val markReminderDeliveredUseCase: MarkReminderDeliveredUseCase,
    private val deleteReminderUseCase: DeleteReminderUseCase,
    private val cleanupOldRemindersUseCase: CleanupOldRemindersUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReminderUiState())
    val uiState: StateFlow<ReminderUiState> = _uiState

    init {
        loadData()
    }

    private fun loadData() {
        viewModelScope.launch {
            getPendingRemindersUseCase().distinctUntilChanged().collect { pending ->
                val overdue = runCatching { getOverdueRemindersUseCase.execute() }.getOrDefault(emptyList())
                val delivered = runCatching { getDeliveredRemindersUseCase.execute(50) }.getOrDefault(emptyList())
                val snoozed = runCatching { getSnoozedRemindersUseCase.execute() }.getOrDefault(emptyList())
                _uiState.update {
                    it.copy(
                        pendingReminders = pending,
                        overdueReminders = overdue,
                        deliveredReminders = delivered,
                        snoozedReminders = snoozed,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun onSnooze(reminder: Reminder, minutes: Long) {
        val snoozeUntil = Instant.fromEpochMilliseconds(Clock.System.now().toEpochMilliseconds() + minutes * 60_000L)
        viewModelScope.launch {
            snoozeReminderUseCase.execute(reminder.id, snoozeUntil)
            refreshLists()
        }
    }

    fun onReschedule(reminder: Reminder, newTriggerAt: Instant) {
        viewModelScope.launch {
            rescheduleReminderUseCase.execute(reminder.id, newTriggerAt)
            refreshLists()
        }
    }

    fun onComplete(reminder: Reminder) {
        viewModelScope.launch {
            markReminderDeliveredUseCase.execute(reminder.id)
            refreshLists()
        }
    }

    fun onDismiss(reminder: Reminder) {
        viewModelScope.launch {
            deleteReminderUseCase.execute(reminder.id)
            refreshLists()
        }
    }

    fun onCleanup() {
        viewModelScope.launch {
            val thirtyDaysAgo = Instant.fromEpochMilliseconds(
                Clock.System.now().toEpochMilliseconds() - 30L * 24 * 60 * 60 * 1000
            )
            cleanupOldRemindersUseCase.execute(thirtyDaysAgo)
            refreshLists()
        }
    }

    private suspend fun refreshLists() {
        val overdue = runCatching { getOverdueRemindersUseCase.execute() }.getOrDefault(emptyList())
        val delivered = runCatching { getDeliveredRemindersUseCase.execute(50) }.getOrDefault(emptyList())
        val snoozed = runCatching { getSnoozedRemindersUseCase.execute() }.getOrDefault(emptyList())
        _uiState.update {
            it.copy(overdueReminders = overdue, deliveredReminders = delivered, snoozedReminders = snoozed)
        }
    }

    fun refresh() {
        viewModelScope.launch { refreshLists() }
    }
}

data class ReminderUiState(
    val pendingReminders: List<Reminder> = emptyList(),
    val overdueReminders: List<Reminder> = emptyList(),
    val deliveredReminders: List<Reminder> = emptyList(),
    val snoozedReminders: List<Reminder> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)
