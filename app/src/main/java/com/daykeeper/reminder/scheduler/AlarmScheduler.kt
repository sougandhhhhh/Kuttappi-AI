package com.daykeeper.reminder.scheduler

import com.daykeeper.domain.model.Reminder

interface AlarmScheduler {
    fun scheduleReminder(reminder: Reminder)
    fun cancelReminder(reminderId: Long)
    fun cancelAllRemindersForEvent(eventId: Long)
    fun rescheduleReminder(reminder: Reminder)
    fun rescheduleAllReminders()
    fun checkExactAlarmPermission(): Boolean
    fun requestExactAlarmPermission()
}