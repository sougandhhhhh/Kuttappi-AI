package com.daykeeper.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.daykeeper.data.local.entity.ReminderEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

@Dao
interface ReminderDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(reminders: List<ReminderEntity>): List<Long>

    @Update
    suspend fun update(reminder: ReminderEntity): Int

    @Delete
    suspend fun delete(reminder: ReminderEntity): Int

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM reminders WHERE event_id = :eventId")
    suspend fun deleteByEventId(eventId: Long): Int

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE id = :id")
    fun observeById(id: Long): Flow<ReminderEntity?>

    @Query("SELECT * FROM reminders WHERE event_id = :eventId ORDER BY trigger_at ASC")
    suspend fun getByEventId(eventId: Long): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE event_id = :eventId ORDER BY trigger_at ASC")
    fun observeByEventId(eventId: Long): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE is_enabled = 1 AND is_delivered = 0 AND trigger_at >= :now ORDER BY trigger_at ASC LIMIT :limit")
    suspend fun getPending(now: Instant, limit: Int): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE is_enabled = 1 AND is_delivered = 0 AND trigger_at >= :now ORDER BY trigger_at ASC LIMIT :limit")
    fun observePending(now: Instant, limit: Int): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE is_enabled = 1 AND is_delivered = 0 AND trigger_at < :now ORDER BY trigger_at DESC")
    suspend fun getOverdue(now: Instant): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE is_enabled = 1 AND is_delivered = 0 AND trigger_at < :now ORDER BY trigger_at DESC")
    fun observeOverdue(now: Instant): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE is_enabled = 1 AND is_delivered = 1 ORDER BY trigger_at DESC LIMIT :limit")
    suspend fun getDelivered(limit: Int): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE is_enabled = 1 AND snoozed_until IS NOT NULL AND snoozed_until > :now ORDER BY snoozed_until ASC")
    suspend fun getSnoozed(now: Instant): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE is_enabled = 1 AND snoozed_until IS NOT NULL AND snoozed_until > :now ORDER BY snoozed_until ASC")
    fun observeSnoozed(now: Instant): Flow<List<ReminderEntity>>

    @Query("UPDATE reminders SET is_delivered = 1 WHERE id = :id")
    suspend fun markDelivered(id: Long): Int

    @Query("UPDATE reminders SET snoozed_until = :snoozeUntil WHERE id = :id")
    suspend fun snooze(id: Long, snoozeUntil: Instant): Int

    @Query("UPDATE reminders SET trigger_at = :newTriggerAt, snoozed_until = NULL WHERE id = :id")
    suspend fun reschedule(id: Long, newTriggerAt: Instant): Int

    @Query("UPDATE reminders SET is_enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean): Int

    @Query("DELETE FROM reminders WHERE trigger_at < :before AND is_delivered = 1")
    suspend fun cleanupDeliveredBefore(before: Instant): Int

    @Transaction
    suspend fun insertForEvent(eventId: Long, reminders: List<ReminderEntity>): List<Long> {
        return reminders.map { it.copy(eventId = eventId) }.map { insert(it) }
    }
}