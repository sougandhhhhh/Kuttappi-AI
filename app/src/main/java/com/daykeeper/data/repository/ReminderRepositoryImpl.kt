package com.daykeeper.data.repository

import com.daykeeper.data.local.DayKeeperDatabase
import com.daykeeper.data.local.dao.ReminderDao
import com.daykeeper.data.local.entity.ReminderEntity
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.domain.repository.ReminderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderRepositoryImpl @Inject constructor(
    private val database: DayKeeperDatabase
) : ReminderRepository {
    private val dao: ReminderDao = database.reminderDao()

    override suspend fun getReminder(id: Long): Reminder? = dao.getById(id)?.toDomain()

    override suspend fun getRemindersForEvent(eventId: Long): List<Reminder> =
        dao.getByEventId(eventId).map { it.toDomain() }

    override suspend fun getPendingReminders(limit: Int): List<Reminder> =
        dao.getPending(Clock.System.now(), limit).map { it.toDomain() }

    override suspend fun getOverdueReminders(): List<Reminder> =
        dao.getOverdue(Clock.System.now()).map { it.toDomain() }

    override suspend fun getDeliveredReminders(limit: Int): List<Reminder> =
        dao.getDelivered(limit).map { it.toDomain() }

    override suspend fun getSnoozedReminders(): List<Reminder> =
        dao.getSnoozed(Clock.System.now()).map { it.toDomain() }

    override fun observePendingReminders(): Flow<List<Reminder>> =
        dao.observePending(Clock.System.now(), 100).map { list -> list.map { it.toDomain() } }

    override fun observeRemindersForEvent(eventId: Long): Flow<List<Reminder>> =
        dao.observeByEventId(eventId).map { list -> list.map { it.toDomain() } }

    override suspend fun insertReminder(reminder: Reminder): Long = dao.insert(reminder.toEntity())

    override suspend fun insertReminders(reminders: List<Reminder>): List<Long> =
        dao.insertAll(reminders.map { it.toEntity() })

    override suspend fun updateReminder(reminder: Reminder): Int = dao.update(reminder.toEntity())

    override suspend fun deleteReminder(id: Long): Int = dao.deleteById(id)

    override suspend fun deleteRemindersForEvent(eventId: Long): Int = dao.deleteByEventId(eventId)

    override suspend fun markDelivered(id: Long): Int = dao.markDelivered(id)

    override suspend fun snoozeReminder(id: Long, snoozeUntil: Long): Int =
        dao.snooze(id, Instant.fromEpochMilliseconds(snoozeUntil))

    override suspend fun rescheduleReminder(id: Long, newTriggerAt: Long): Int =
        dao.reschedule(id, Instant.fromEpochMilliseconds(newTriggerAt))

    override suspend fun cleanupOldReminders(before: Long): Int =
        dao.cleanupDeliveredBefore(Instant.fromEpochMilliseconds(before))

    private fun ReminderEntity.toDomain(): Reminder {
        val domainType = when (type) {
            0 -> ReminderType.AtEventTime
            2 -> ReminderType.Custom
            else -> ReminderType.BeforeEvent
        }
        return Reminder(
            id = id,
            eventId = eventId,
            triggerAt = triggerAt,
            type = domainType,
            isEnabled = isEnabled,
            isDelivered = isDelivered,
            snoozedUntil = snoozedUntil,
            createdAt = createdAt
        )
    }

    private fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
        id = id,
        eventId = eventId,
        triggerAt = triggerAt,
        type = when (type) {
            ReminderType.AtEventTime -> 0
            ReminderType.Custom -> 2
            ReminderType.BeforeEvent -> 1
        },
        isEnabled = isEnabled,
        isDelivered = isDelivered,
        snoozedUntil = snoozedUntil,
        createdAt = createdAt
    )
}
