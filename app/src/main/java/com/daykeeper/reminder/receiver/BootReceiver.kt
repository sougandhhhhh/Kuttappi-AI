package com.daykeeper.reminder.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.daykeeper.data.local.DayKeeperDatabase
import com.daykeeper.data.local.entity.ReminderEntity
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.domain.repository.AlarmRepository
import com.daykeeper.reminder.scheduler.AlarmScheduler
import com.daykeeper.reminder.scheduler.KuttappiAlarmController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var database: DayKeeperDatabase
    @Inject lateinit var alarmScheduler: AlarmScheduler
    @Inject lateinit var alarmRepository: AlarmRepository
    @Inject lateinit var kuttappiAlarmController: KuttappiAlarmController
    @Inject lateinit var coroutineScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) return

        val pendingResult = goAsync()
        coroutineScope.launch(Dispatchers.IO) {
            try {
                // Reschedule all enabled alarms
                alarmRepository.getEnabledAlarms().forEach { alarm ->
                    kuttappiAlarmController.scheduleAlarm(alarm)
                }

                // Reschedule pending & snoozed reminders
                val now = Clock.System.now()
                database.reminderDao().getPending(now, 1000).forEach {
                    alarmScheduler.scheduleReminder(it.toDomain())
                }
                database.reminderDao().getSnoozed(now).forEach {
                    alarmScheduler.scheduleReminder(it.toDomain())
                }
            } finally {
                pendingResult.finish()
            }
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
}
