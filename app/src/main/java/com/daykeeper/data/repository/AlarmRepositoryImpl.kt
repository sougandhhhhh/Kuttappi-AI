package com.daykeeper.data.repository

import com.daykeeper.data.local.DayKeeperDatabase
import com.daykeeper.data.local.entity.AlarmEntity
import com.daykeeper.domain.model.Alarm
import com.daykeeper.domain.model.AlarmRepeat
import com.daykeeper.domain.repository.AlarmRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmRepositoryImpl @Inject constructor(
    private val database: DayKeeperDatabase
) : AlarmRepository {
    private val dao = database.alarmDao()

    override fun observeAllAlarms(): Flow<List<Alarm>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeAlarmsByDateRange(startDate: String, endDate: String): Flow<List<Alarm>> =
        dao.observeByDateRange(startDate, endDate).map { list -> list.map { it.toDomain() } }

    override suspend fun getAlarmsByDateRange(startDate: String, endDate: String): List<Alarm> =
        dao.getByDateRange(startDate, endDate).map { it.toDomain() }

    override suspend fun getAllAlarms(): List<Alarm> = dao.getAll().map { it.toDomain() }

    override suspend fun getEnabledAlarms(): List<Alarm> = dao.getAllEnabled().map { it.toDomain() }

    override suspend fun getAlarm(id: Long): Alarm? = dao.getById(id)?.toDomain()

    override suspend fun insertAlarm(alarm: Alarm): Long = dao.insert(alarm.toEntity())

    override suspend fun updateAlarm(alarm: Alarm): Int = dao.update(alarm.toEntity())

    override suspend fun deleteAlarm(id: Long): Int = dao.deleteById(id)

    override suspend fun setAlarmEnabled(id: Long, enabled: Boolean): Int =
        dao.setEnabled(id, enabled, System.currentTimeMillis())

    private fun AlarmEntity.toDomain(): Alarm = Alarm(
        id = id,
        title = title,
        date = LocalDate.parse(date),
        time = LocalTime.parse(time),
        triggerAtMillis = triggerAtMillis,
        repeat = AlarmRepeat.fromWire(repeat),
        isEnabled = isEnabled,
        soundEnabled = soundEnabled,
        vibrateEnabled = vibrateEnabled,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun Alarm.toEntity(): AlarmEntity = AlarmEntity(
        id = id,
        title = title,
        date = date.toString(),
        time = "%02d:%02d".format(time.hour, time.minute),
        triggerAtMillis = triggerAtMillis,
        repeat = repeat.wireValue,
        isEnabled = isEnabled,
        soundEnabled = soundEnabled,
        vibrateEnabled = vibrateEnabled,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}
