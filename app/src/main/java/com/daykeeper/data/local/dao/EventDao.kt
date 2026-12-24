package com.daykeeper.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.daykeeper.data.local.entity.EventEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

@Dao
interface EventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: EventEntity): Long

    @Update
    suspend fun update(event: EventEntity): Int

    @Delete
    suspend fun delete(event: EventEntity): Int

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun getById(id: Long): EventEntity?

    @Query("SELECT * FROM events WHERE id = :id")
    fun observeById(id: Long): Flow<EventEntity?>

    @Query("SELECT * FROM events WHERE start_date_time >= :start AND start_date_time <= :end ORDER BY start_date_time ASC")
    suspend fun getByDateRange(start: Instant, end: Instant): List<EventEntity>

    @Query("SELECT * FROM events WHERE start_date_time >= :start AND start_date_time <= :end ORDER BY start_date_time ASC")
    fun observeByDateRange(start: Instant, end: Instant): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE date(start_date_time) = date(:date) ORDER BY start_date_time ASC")
    suspend fun getByDate(date: Instant): List<EventEntity>

    @Query("SELECT * FROM events WHERE date(start_date_time) = date(:date) ORDER BY start_date_time ASC")
    fun observeByDate(date: Instant): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE start_date_time >= :now AND status = 0 ORDER BY start_date_time ASC LIMIT :limit")
    suspend fun getUpcoming(now: Instant, limit: Int): List<EventEntity>

    @Query("SELECT * FROM events WHERE start_date_time >= :now AND status = 0 ORDER BY start_date_time ASC LIMIT :limit")
    fun observeUpcoming(now: Instant, limit: Int): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE start_date_time < :now AND status = 0 ORDER BY start_date_time DESC")
    suspend fun getOverdue(now: Instant): List<EventEntity>

    @Query("SELECT * FROM events WHERE start_date_time < :now AND status = 0 ORDER BY start_date_time DESC")
    fun observeOverdue(now: Instant): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE status = 0 ORDER BY start_date_time ASC")
    suspend fun getAllPending(): List<EventEntity>

    @Query("SELECT * FROM events ORDER BY created_at DESC")
    suspend fun getAll(): List<EventEntity>

    @Query("SELECT * FROM events ORDER BY created_at DESC")
    fun observeAll(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE title LIKE :query OR description LIKE :query OR location LIKE :query ORDER BY start_date_time ASC")
    suspend fun search(query: String): List<EventEntity>

    @Query("UPDATE events SET status = 1, updated_at = :now WHERE id = :id")
    suspend fun complete(id: Long, now: Instant): Int

    @Query("UPDATE events SET status = 2, updated_at = :now WHERE id = :id")
    suspend fun cancel(id: Long, now: Instant): Int

    @Query("UPDATE events SET reminder_ids = :reminderIds, updated_at = :now WHERE id = :id")
    suspend fun updateReminderIds(id: Long, reminderIds: String, now: Instant): Int

    @Transaction
    suspend fun insertWithReminders(event: EventEntity, reminderIds: List<Long>) {
        val id = insert(event)
        // Reminder IDs are stored as JSON in the event entity
        // The reminders themselves are inserted separately via ReminderDao
    }
}