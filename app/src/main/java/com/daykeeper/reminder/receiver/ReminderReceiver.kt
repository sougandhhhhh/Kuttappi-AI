package com.daykeeper.reminder.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.daykeeper.data.local.DayKeeperDatabase
import com.daykeeper.data.local.converter.Converters
import com.daykeeper.data.local.entity.EventEntity
import com.daykeeper.data.local.entity.ReminderEntity
import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.domain.model.RepeatRule
import com.daykeeper.reminder.notification.NotificationHelper
import com.daykeeper.reminder.scheduler.AlarmScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {

    @Inject lateinit var database: DayKeeperDatabase
    @Inject lateinit var notificationHelper: NotificationHelper
    @Inject lateinit var alarmScheduler: AlarmScheduler
    @Inject lateinit var coroutineScope: CoroutineScope

    private val converters = Converters()

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra("reminder_id", -1L)
        val eventId = intent.getLongExtra("event_id", -1L)
        if (reminderId == -1L || eventId == -1L) return

        val pendingResult = goAsync()
        coroutineScope.launch(Dispatchers.IO) {
            try {
                handleReminder(reminderId, eventId)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleReminder(reminderId: Long, eventId: Long) {
        val reminderDao = database.reminderDao()
        val eventDao = database.eventDao()

        val reminder = reminderDao.getById(reminderId) ?: return
        val event = eventDao.getById(eventId) ?: return
        if (!reminder.isEnabled || reminder.isDelivered) return

        val now = Clock.System.now()
        val snoozedUntil = reminder.snoozedUntil
        if (snoozedUntil != null && snoozedUntil > now) {
            alarmScheduler.scheduleReminder(reminder.toDomain())
            return
        }

        reminderDao.markDelivered(reminderId)
        val domainEvent = event.toDomain()
        notificationHelper.showReminderNotification(domainEvent, reminder.toDomain())

        if (domainEvent.repeatRule != RepeatRule.None) {
            scheduleNextOccurrence(event, domainEvent)
        }
    }

    private suspend fun scheduleNextOccurrence(event: EventEntity, domainEvent: Event) {
        val now = Clock.System.now()
        val nextOccurrence = domainEvent.repeatRule.getNextOccurrence(now) ?: return
        val durationMillis = domainEvent.endDateTime?.let {
            it.toEpochMilliseconds() - domainEvent.startDateTime.toEpochMilliseconds()
        }
        val nextEventEntity = event.copy(
            id = 0,
            startDateTime = nextOccurrence,
            endDateTime = durationMillis?.let { Instant.fromEpochMilliseconds(nextOccurrence.toEpochMilliseconds() + it) },
            createdAt = now,
            updatedAt = now,
            reminderIds = "[]"
        )
        val newEventId = database.eventDao().insert(nextEventEntity)

        val reminders = database.reminderDao().getByEventId(event.id)
        val newReminders = reminders.map { r ->
            val offsetMillis = r.triggerAt.toEpochMilliseconds() - event.startDateTime.toEpochMilliseconds()
            r.copy(
                id = 0,
                eventId = newEventId,
                triggerAt = Instant.fromEpochMilliseconds(nextOccurrence.toEpochMilliseconds() + offsetMillis),
                isDelivered = false,
                snoozedUntil = null,
                createdAt = now
            )
        }
        val ids = database.reminderDao().insertAll(newReminders)
        newReminders.zip(ids).forEach { (r, id) ->
            alarmScheduler.scheduleReminder(r.copy(id = id).toDomain())
        }
    }

    private fun ReminderEntity.toDomain(): Reminder = Reminder(
        id = id,
        eventId = eventId,
        triggerAt = triggerAt,
        type = when (type) {
            0 -> ReminderType.AtEventTime
            2 -> ReminderType.Custom
            else -> ReminderType.BeforeEvent
        },
        isEnabled = isEnabled,
        isDelivered = isDelivered,
        snoozedUntil = snoozedUntil,
        createdAt = createdAt
    )

    private fun EventEntity.toDomain(): Event = Event(
        id = id,
        title = title,
        description = description,
        startDateTime = startDateTime,
        endDateTime = endDateTime,
        location = location,
        categoryId = categoryId,
        repeatRule = converters.toRepeatRule(repeatRule),
        status = converters.toEventStatus(status),
        createdAt = createdAt,
        updatedAt = updatedAt,
        reminderIds = converters.toLongList(reminderIds)
    )
}
