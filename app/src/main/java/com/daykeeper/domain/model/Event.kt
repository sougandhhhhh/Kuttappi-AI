package com.daykeeper.domain.model

import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import java.time.YearMonth

@Serializable
data class Event(
    val id: Long = 0,
    val title: String,
    val description: String = "",
    val startDateTime: Instant,
    val endDateTime: Instant? = null,
    val location: String = "",
    val categoryId: Long = 1,
    val repeatRule: RepeatRule = RepeatRule.None,
    val status: EventStatus = EventStatus.Pending,
    val createdAt: Instant = Clock.System.now(),
    val updatedAt: Instant = Clock.System.now(),
    val reminderIds: List<Long> = emptyList()
) {
    fun withId(id: Long): Event = copy(id = id)
    fun withUpdatedAt(updatedAt: Instant = Clock.System.now()): Event = copy(updatedAt = updatedAt)
    fun withStatus(status: EventStatus): Event = copy(status = status)
    fun withReminderIds(reminderIds: List<Long>): Event = copy(reminderIds = reminderIds)

    fun getStartDateTimeInZone(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDateTime =
        startDateTime.toLocalDateTime(zone)

    fun getEndDateTimeInZone(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDateTime? =
        endDateTime?.toLocalDateTime(zone)

    val isAllDay: Boolean
        get() = endDateTime == null

    val isOverdue: Boolean
        get() = status == EventStatus.Pending && startDateTime < Clock.System.now()

    val isToday: Boolean
        get() {
            val zone = TimeZone.currentSystemDefault()
            return startDateTime.toLocalDateTime(zone).date == Clock.System.now().toLocalDateTime(zone).date
        }

    val isUpcoming: Boolean
        get() = status == EventStatus.Pending && startDateTime >= Clock.System.now()
}

enum class EventStatus {
    Pending,
    Completed,
    Cancelled
}

@Serializable
sealed class RepeatRule {
    @Serializable
    data class Daily(val interval: Int = 1, val count: Int? = null, val until: Instant? = null) : RepeatRule()
    @Serializable
    data class Weekly(val interval: Int = 1, val daysOfWeek: Set<Int>, val count: Int? = null, val until: Instant? = null) : RepeatRule()
    @Serializable
    data class Monthly(val interval: Int = 1, val dayOfMonth: Int? = null, val weekOfMonth: Int? = null, val dayOfWeek: Int? = null, val count: Int? = null, val until: Instant? = null) : RepeatRule()
    @Serializable
    data class Yearly(val interval: Int = 1, val month: Int? = null, val dayOfMonth: Int? = null, val count: Int? = null, val until: Instant? = null) : RepeatRule()
    @Serializable
    data object None : RepeatRule()

    fun getNextOccurrence(after: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): Instant? {
        return when (this) {
            is None -> null
            is Daily -> calculateDaily(this, after, zone)
            is Weekly -> calculateWeekly(this, after, zone)
            is Monthly -> calculateMonthly(this, after, zone)
            is Yearly -> calculateYearly(this, after, zone)
        }
    }

    private fun calculateDaily(rule: Daily, after: Instant, zone: TimeZone): Instant {
        val local = after.toLocalDateTime(zone)
        val nextDate = local.date.plus(rule.interval, DateTimeUnit.DAY)
        return LocalDateTime(nextDate, local.time).toInstant(zone)
    }

    private fun calculateWeekly(rule: Weekly, after: Instant, zone: TimeZone): Instant {
        val local = after.toLocalDateTime(zone)
        val currentDayOfWeek = local.dayOfWeek.value // 1-7 (Mon-Sun)
        val sortedDays = rule.daysOfWeek.sorted().ifEmpty { listOf(currentDayOfWeek) }
        val nextDay = sortedDays.firstOrNull { it > currentDayOfWeek } ?: sortedDays.first()
        val daysToAdd = if (nextDay > currentDayOfWeek) nextDay - currentDayOfWeek else 7 - currentDayOfWeek + nextDay
        val nextDate = local.date.plus(daysToAdd * rule.interval, DateTimeUnit.DAY)
        return LocalDateTime(nextDate, local.time).toInstant(zone)
    }

    private fun calculateMonthly(rule: Monthly, after: Instant, zone: TimeZone): Instant {
        val local = after.toLocalDateTime(zone)
        var year = local.year
        var month = local.monthNumber + rule.interval
        while (month > 12) {
            month -= 12
            year++
        }
        val maxDay = YearMonth.of(year, month).lengthOfMonth()
        val day = (rule.dayOfMonth ?: local.dayOfMonth).coerceAtMost(maxDay)
        return LocalDateTime(year, month, day, local.hour, local.minute, local.second).toInstant(zone)
    }

    private fun calculateYearly(rule: Yearly, after: Instant, zone: TimeZone): Instant {
        val local = after.toLocalDateTime(zone)
        val year = local.year + rule.interval
        val month = rule.month ?: local.monthNumber
        val maxDay = YearMonth.of(year, month).lengthOfMonth()
        val day = (rule.dayOfMonth ?: local.dayOfMonth).coerceAtMost(maxDay)
        return LocalDateTime(year, month, day, local.hour, local.minute, local.second).toInstant(zone)
    }
}
