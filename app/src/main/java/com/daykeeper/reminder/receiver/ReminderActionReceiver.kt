package com.daykeeper.reminder.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.daykeeper.data.local.DayKeeperDatabase
import com.daykeeper.data.local.entity.ReminderEntity
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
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
class ReminderActionReceiver : BroadcastReceiver() {

    @Inject lateinit var database: DayKeeperDatabase
    @Inject lateinit var notificationHelper: NotificationHelper
    @Inject lateinit var alarmScheduler: AlarmScheduler
    @Inject lateinit var coroutineScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.getStringExtra("action") ?: return
        val reminderId = intent.getLongExtra("reminder_id", -1L)
        val eventId = intent.getLongExtra("event_id", -1L)
        val snoozeMillis = intent.getLongExtra("snooze_millis", -1L)
        if (reminderId == -1L) return

        val pendingResult = goAsync()
        coroutineScope.launch(Dispatchers.IO) {
            try {
                when (action) {
                    "snooze" -> handleSnooze(reminderId, snoozeMillis)
                    "complete" -> handleComplete(eventId, reminderId)
                    "dismiss" -> notificationHelper.cancelNotification(reminderId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleSnooze(reminderId: Long, snoozeMillis: Long) {
        if (snoozeMillis <= 0L) return
        val snoozeUntilMillis = Clock.System.now().toEpochMilliseconds() + snoozeMillis
        val snoozeUntil = Instant.fromEpochMilliseconds(snoozeUntilMillis)
        database.reminderDao().snooze(reminderId, snoozeUntil)
        val reminder = database.reminderDao().getById(reminderId) ?: return
        val domainReminder = reminder.toDomain()
        alarmScheduler.scheduleReminder(domainReminder)
        notificationHelper.cancelNotification(reminderId)
        notificationHelper.showSnoozedNotification(domainReminder, snoozeUntilMillis)
    }

    private suspend fun handleComplete(eventId: Long, reminderId: Long) {
        database.reminderDao().markDelivered(reminderId)
        if (eventId != -1L) {
            database.eventDao().complete(eventId, Clock.System.now())
        }
        notificationHelper.cancelNotification(reminderId)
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
}
