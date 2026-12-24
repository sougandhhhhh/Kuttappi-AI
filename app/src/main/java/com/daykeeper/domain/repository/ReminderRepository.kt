package com.daykeeper.domain.repository

import com.daykeeper.domain.model.Reminder
import kotlinx.coroutines.flow.Flow

interface ReminderRepository {
    suspend fun getReminder(id: Long): Reminder?
    suspend fun getRemindersForEvent(eventId: Long): List<Reminder>
    suspend fun getPendingReminders(limit: Int = 100): List<Reminder>
    suspend fun getOverdueReminders(): List<Reminder>
    suspend fun getDeliveredReminders(limit: Int = 50): List<Reminder>
    suspend fun getSnoozedReminders(): List<Reminder>
    fun observePendingReminders(): Flow<List<Reminder>>
    fun observeRemindersForEvent(eventId: Long): Flow<List<Reminder>>
    suspend fun insertReminder(reminder: Reminder): Long
    suspend fun insertReminders(reminders: List<Reminder>): List<Long>
    suspend fun updateReminder(reminder: Reminder): Int
    suspend fun deleteReminder(id: Long): Int
    suspend fun deleteRemindersForEvent(eventId: Long): Int
    suspend fun markDelivered(id: Long): Int
    suspend fun snoozeReminder(id: Long, snoozeUntil: Long): Int
    suspend fun rescheduleReminder(id: Long, newTriggerAt: Long): Int
    suspend fun cleanupOldReminders(before: Long): Int
}