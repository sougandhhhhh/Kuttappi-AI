package com.daykeeper.domain.repository

import com.daykeeper.domain.model.Alarm
import kotlinx.coroutines.flow.Flow

interface AlarmRepository {
    fun observeAllAlarms(): Flow<List<Alarm>>
    fun observeAlarmsByDateRange(startDate: String, endDate: String): Flow<List<Alarm>>
    suspend fun getAlarmsByDateRange(startDate: String, endDate: String): List<Alarm>
    suspend fun getAllAlarms(): List<Alarm>
    suspend fun getEnabledAlarms(): List<Alarm>
    suspend fun getAlarm(id: Long): Alarm?
    suspend fun insertAlarm(alarm: Alarm): Long
    suspend fun updateAlarm(alarm: Alarm): Int
    suspend fun deleteAlarm(id: Long): Int
    suspend fun setAlarmEnabled(id: Long, enabled: Boolean): Int
}
