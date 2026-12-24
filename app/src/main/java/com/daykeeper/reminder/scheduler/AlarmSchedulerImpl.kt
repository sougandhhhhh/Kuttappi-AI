package com.daykeeper.reminder.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.reminder.receiver.ReminderReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmSchedulerImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val coroutineScope: CoroutineScope
) : AlarmScheduler {

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    override fun scheduleReminder(reminder: Reminder) {
        if (!reminder.isEnabled || reminder.isDelivered) return
        if (reminder.effectiveTriggerAt < Clock.System.now()) return

        coroutineScope.launch(Dispatchers.IO) {
            scheduleReminderInternal(reminder)
        }
    }

    private fun scheduleReminderInternal(reminder: Reminder) {
        val triggerAtMillis = reminder.effectiveTriggerAt.toEpochMilliseconds()
        val intent = createReminderIntent(reminder)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            getRequestCode(reminder.id),
            intent,
            getPendingIntentFlags()
        )

        try {
            if (canUseExactAlarms() && shouldUseExactAlarm(reminder)) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                val windowMillis = if (reminder.type == ReminderType.AtEventTime) 0L else 60_000L
                alarmManager.setWindow(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    windowMillis,
                    pendingIntent
                )
            }
        } catch (e: SecurityException) {
            scheduleInexactFallback(pendingIntent, triggerAtMillis)
        }
    }

    private fun scheduleInexactFallback(pendingIntent: PendingIntent, triggerAtMillis: Long) {
        alarmManager.setWindow(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            300_000L,
            pendingIntent
        )
    }

    override fun cancelReminder(reminderId: Long) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("reminder_id", reminderId)
            action = "com.daykeeper.REMINDER_$reminderId"
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            getRequestCode(reminderId),
            intent,
            getPendingIntentFlags()
        )
        alarmManager.cancel(pendingIntent)
    }

    override fun cancelAllRemindersForEvent(eventId: Long) {
        // Requires querying reminder IDs for eventId in caller
    }

    override fun rescheduleReminder(reminder: Reminder) {
        cancelReminder(reminder.id)
        scheduleReminder(reminder)
    }

    override fun rescheduleAllReminders() {
        // Triggered from BootReceiver
    }

    override fun checkExactAlarmPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    override fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun canUseExactAlarms(): Boolean = checkExactAlarmPermission()

    private fun shouldUseExactAlarm(reminder: Reminder): Boolean {
        val minutesUntil = (reminder.effectiveTriggerAt.toEpochMilliseconds() - Clock.System.now().toEpochMilliseconds()) / 60_000L
        return reminder.type == ReminderType.AtEventTime || minutesUntil < 60L
    }

    private fun createReminderIntent(reminder: Reminder): Intent =
        Intent(context, ReminderReceiver::class.java).apply {
            putExtra("reminder_id", reminder.id)
            putExtra("event_id", reminder.eventId)
            putExtra("reminder_type", reminder.type.ordinal)
            action = "com.daykeeper.REMINDER_${reminder.id}"
        }

    private fun getRequestCode(reminderId: Long): Int =
        (reminderId xor (reminderId shr 32)).toInt()

    private fun getPendingIntentFlags(): Int =
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
