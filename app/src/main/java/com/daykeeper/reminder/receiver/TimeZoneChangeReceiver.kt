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
class TimeZoneChangeReceiver : BroadcastReceiver() {

    @Inject lateinit var database: DayKeeperDatabase
    @Inject lateinit var alarmScheduler: AlarmScheduler
    @Inject lateinit var alarmRepository: AlarmRepository
    @Inject lateinit var kuttappiAlarmController: KuttappiAlarmController
    @Inject lateinit var coroutineScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_DATE_CHANGED
        ) return

        val pendingResult = goAsync()
        coroutineScope.launch(Dispatchers.IO) {
            try {
                alarmRepository.getEnabledAlarms().forEach { alarm ->
                    kuttappiAlarmController.cancelAlarm(alarm.id)
                    kuttappiAlarmController.scheduleAlarm(alarm)
                }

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
