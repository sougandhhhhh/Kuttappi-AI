package com.daykeeper.data.repository

import com.daykeeper.data.local.DayKeeperDatabase
import com.daykeeper.data.local.dao.EventDao
import com.daykeeper.data.local.entity.EventEntity
import com.daykeeper.domain.model.Event
import com.daykeeper.domain.model.EventStatus
import com.daykeeper.domain.model.RepeatRule
import com.daykeeper.domain.repository.EventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventRepositoryImpl @Inject constructor(
    private val database: DayKeeperDatabase
) : EventRepository {
    private val dao: EventDao = database.eventDao()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun getEvent(id: Long): Event? = dao.getById(id)?.toDomain()

    override suspend fun getEventsByDateRange(start: Long, end: Long): List<Event> =
        dao.getByDateRange(Instant.fromEpochMilliseconds(start), Instant.fromEpochMilliseconds(end))
            .map { it.toDomain() }

    override suspend fun getTodaysEvents(): List<Event> {
        val zone = TimeZone.currentSystemDefault()
        val today = Clock.System.now().toLocalDateTime(zone).date
        val startOfDay = today.atStartOfDayIn(zone)
        val endOfDay = Instant.fromEpochMilliseconds(today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds() - 1)
        return dao.getByDateRange(startOfDay, endOfDay).map { it.toDomain() }
    }

    override suspend fun getUpcomingEvents(limit: Int): List<Event> =
        dao.getUpcoming(Clock.System.now(), limit).map { it.toDomain() }

    override suspend fun getOverdueEvents(): List<Event> =
        dao.getOverdue(Clock.System.now()).map { it.toDomain() }

    override suspend fun getAllEvents(): List<Event> = dao.getAll().map { it.toDomain() }

    override fun observeTodaysEvents(): Flow<List<Event>> {
        val zone = TimeZone.currentSystemDefault()
        val today = Clock.System.now().toLocalDateTime(zone).date
        val startOfDay = today.atStartOfDayIn(zone)
        val endOfDay = Instant.fromEpochMilliseconds(today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds() - 1)
        return dao.observeByDateRange(startOfDay, endOfDay).map { list -> list.map { it.toDomain() } }
    }

    override fun observeUpcomingEvents(): Flow<List<Event>> =
        dao.observeUpcoming(Clock.System.now(), 50).map { list -> list.map { it.toDomain() } }

    override fun observeOverdueEvents(): Flow<List<Event>> =
        dao.observeOverdue(Clock.System.now()).map { list -> list.map { it.toDomain() } }

    override fun observeEventsByDate(date: Long): Flow<List<Event>> {
        val zone = TimeZone.currentSystemDefault()
        val localDate = Instant.fromEpochMilliseconds(date).toLocalDateTime(zone).date
        val startOfDay = localDate.atStartOfDayIn(zone)
        val endOfDay = Instant.fromEpochMilliseconds(localDate.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds() - 1)
        return dao.observeByDateRange(startOfDay, endOfDay).map { list -> list.map { it.toDomain() } }
    }

    override suspend fun insertEvent(event: Event): Long = dao.insert(event.toEntity())

    override suspend fun updateEvent(event: Event): Int = dao.update(event.toEntity())

    override suspend fun deleteEvent(id: Long): Int = dao.deleteById(id)

    override suspend fun completeEvent(id: Long): Int = dao.complete(id, Clock.System.now())

    override suspend fun cancelEvent(id: Long): Int = dao.cancel(id, Clock.System.now())

    override suspend fun searchEvents(query: String): List<Event> =
        dao.search("%$query%").map { it.toDomain() }

    private fun EventEntity.toDomain(): Event {
        val parsedRule = runCatching { json.decodeFromString<RepeatRule>(repeatRule) }.getOrDefault(RepeatRule.None)
        val parsedReminderIds = runCatching { json.decodeFromString<List<Long>>(reminderIds) }.getOrDefault(emptyList())
        val domainStatus = when (status) {
            1 -> EventStatus.Completed
            2 -> EventStatus.Cancelled
            else -> EventStatus.Pending
        }
        return Event(
            id = id,
            title = title,
            description = description,
            startDateTime = startDateTime,
            endDateTime = endDateTime,
            location = location,
            categoryId = categoryId,
            repeatRule = parsedRule,
            status = domainStatus,
            createdAt = createdAt,
            updatedAt = updatedAt,
            reminderIds = parsedReminderIds
        )
    }

    private fun Event.toEntity(): EventEntity = EventEntity(
        id = id,
        title = title,
        description = description,
        startDateTime = startDateTime,
        endDateTime = endDateTime,
        location = location,
        categoryId = categoryId,
        repeatRule = json.encodeToString(repeatRule),
        status = when (status) {
            EventStatus.Completed -> 1
            EventStatus.Cancelled -> 2
            EventStatus.Pending -> 0
        },
        createdAt = createdAt,
        updatedAt = updatedAt,
        reminderIds = json.encodeToString(reminderIds)
    )
}
