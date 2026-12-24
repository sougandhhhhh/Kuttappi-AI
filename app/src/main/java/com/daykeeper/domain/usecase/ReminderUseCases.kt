package com.daykeeper.domain.usecase

import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.repository.ReminderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant
import javax.inject.Inject

class GetPendingRemindersUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    operator fun invoke(): Flow<List<Reminder>> = reminderRepository.observePendingReminders()
    suspend fun execute(limit: Int = 100): List<Reminder> = reminderRepository.getPendingReminders(limit)
}

class GetRemindersForEventUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    operator fun invoke(eventId: Long): Flow<List<Reminder>> = reminderRepository.observeRemindersForEvent(eventId)
    suspend fun execute(eventId: Long): List<Reminder> = reminderRepository.getRemindersForEvent(eventId)
}

class CreateRemindersUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(reminders: List<Reminder>): List<Long> = reminderRepository.insertReminders(reminders)
}

class UpdateReminderUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(reminder: Reminder): Int = reminderRepository.updateReminder(reminder)
}

class DeleteReminderUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(id: Long): Int = reminderRepository.deleteReminder(id)
}

class SnoozeReminderUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(reminderId: Long, snoozeUntil: Instant): Int =
        reminderRepository.snoozeReminder(reminderId, snoozeUntil.toEpochMilliseconds())
}

class RescheduleReminderUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(reminderId: Long, newTriggerAt: Instant): Int =
        reminderRepository.rescheduleReminder(reminderId, newTriggerAt.toEpochMilliseconds())
}

class MarkReminderDeliveredUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(reminderId: Long): Int = reminderRepository.markDelivered(reminderId)
}

class GetOverdueRemindersUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(): List<Reminder> = reminderRepository.getOverdueReminders()
}

class GetDeliveredRemindersUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(limit: Int = 50): List<Reminder> = reminderRepository.getDeliveredReminders(limit)
}

class GetSnoozedRemindersUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(): List<Reminder> = reminderRepository.getSnoozedReminders()
}

class CleanupOldRemindersUseCase @Inject constructor(
    private val reminderRepository: ReminderRepository
) {
    suspend fun execute(before: Instant): Int = reminderRepository.cleanupOldReminders(before.toEpochMilliseconds())
}
