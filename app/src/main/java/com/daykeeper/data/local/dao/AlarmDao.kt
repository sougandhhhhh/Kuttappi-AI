package com.daykeeper.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.daykeeper.data.local.entity.AlarmEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(alarm: AlarmEntity): Long

    @Update
    suspend fun update(alarm: AlarmEntity): Int

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun getById(id: Long): AlarmEntity?

    @Query("SELECT * FROM alarms ORDER BY date ASC, time ASC")
    fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms ORDER BY date ASC, time ASC")
    suspend fun getAll(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE is_enabled = 1 ORDER BY trigger_at_millis ASC")
    suspend fun getAllEnabled(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE date = :date ORDER BY time ASC")
    fun observeByDate(date: String): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC, time ASC")
    fun observeByDateRange(startDate: String, endDate: String): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC, time ASC")
    suspend fun getByDateRange(startDate: String, endDate: String): List<AlarmEntity>

    @Query("UPDATE alarms SET is_enabled = :enabled, updated_at_millis = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean, updatedAt: Long): Int
}
