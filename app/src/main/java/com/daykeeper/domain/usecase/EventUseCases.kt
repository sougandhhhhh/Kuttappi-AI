package com.daykeeper.domain.usecase

import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.repository.EventRepository
import com.daykeeper.domain.repository.ReminderRepository
import com.daykeeper.reminder.scheduler.AlarmScheduler
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetTodaysEventsUseCase @Inject constructor(
    private val eventRepository: EventRepository
) {
    operator fun invoke(): Flow<List<Event>> = eventRepository.observeTodaysEvents()
    suspend fun execute(): List<Event> = eventRepository.getTodaysEvents()
}

class GetUpcomingEventsUseCase @Inject constructor(
    private val eventRepository: EventRepository
) {
    operator fun invoke(limit: Int = 5): Flow<List<Event>> = eventRepository.observeUpcomingEvents()
    suspend fun execute(limit: Int = 5): List<Event> = eventRepository.getUpcomingEvents(limit)
}

class GetNextEventUseCase @Inject constructor(
    private val eventRepository: EventRepository
) {
    suspend fun execute(): Event? = eventRepository.getUpcomingEvents(1).firstOrNull()
}

class GetAllEventsUseCase @Inject constructor(
    private val eventRepository: EventRepository
) {
    suspend fun execute(): List<Event> = eventRepository.getAllEvents()
}

class CreateEventUseCase @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderRepository: ReminderRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend fun execute(event: Event, reminders: List<Reminder>): Long {
        val eventId = eventRepository.insertEvent(event)
        val remindersWithEventId = reminders.map { it.copy(eventId = eventId) }
        val reminderIds = reminderRepository.insertReminders(remindersWithEventId)
        val updatedEvent = event.withId(eventId).withReminderIds(reminderIds)
        eventRepository.updateEvent(updatedEvent)

        // Automatically schedule real Android alarms for every reminder
        remindersWithEventId.zip(reminderIds).forEach { (reminder, id) ->
            alarmScheduler.scheduleReminder(reminder.withId(id))
        }
        return eventId
    }
}

class UpdateEventUseCase @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderRepository: ReminderRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend fun execute(event: Event, newReminders: List<Reminder>? = null): Int {
        val updated = event.withUpdatedAt()
        val result = eventRepository.updateEvent(updated)
        if (result > 0 && newReminders != null) {
            reminderRepository.getRemindersForEvent(event.id).forEach {
                alarmScheduler.cancelReminder(it.id)
            }
            reminderRepository.deleteRemindersForEvent(event.id)
            val remindersWithEventId = newReminders.map { it.copy(eventId = event.id) }
            val reminderIds = reminderRepository.insertReminders(remindersWithEventId)
            eventRepository.updateEvent(updated.withReminderIds(reminderIds))
            remindersWithEventId.zip(reminderIds).forEach { (reminder, id) ->
                alarmScheduler.scheduleReminder(reminder.withId(id))
            }
        }
        return result
    }
}

class DeleteEventUseCase @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderRepository: ReminderRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend fun execute(eventId: Long): Int {
        reminderRepository.getRemindersForEvent(eventId).forEach {
            alarmScheduler.cancelReminder(it.id)
        }
        reminderRepository.deleteRemindersForEvent(eventId)
        return eventRepository.deleteEvent(eventId)
    }
}

class CompleteEventUseCase @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderRepository: ReminderRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend fun execute(eventId: Long): Int {
        val result = eventRepository.completeEvent(eventId)
        if (result > 0) {
            val reminders = reminderRepository.getRemindersForEvent(eventId)
            reminders.filter { it.isPending }.forEach { reminder ->
                alarmScheduler.cancelReminder(reminder.id)
                reminderRepository.markDelivered(reminder.id)
            }
        }
        return result
    }
}

class SearchEventsUseCase @Inject constructor(
    private val eventRepository: EventRepository
) {
    suspend fun execute(query: String): List<Event> = eventRepository.searchEvents(query)
}

class GetEventsByDateUseCase @Inject constructor(
    private val eventRepository: EventRepository
) {
    operator fun invoke(date: Long): Flow<List<Event>> = eventRepository.observeEventsByDate(date)
    suspend fun execute(date: Long): List<Event> = eventRepository.getEventsByDateRange(date, date + 86_400_000L)
    suspend fun executeRange(start: Long, end: Long): List<Event> = eventRepository.getEventsByDateRange(start, end)
}
