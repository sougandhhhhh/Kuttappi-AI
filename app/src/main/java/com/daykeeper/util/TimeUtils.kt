package com.daykeeper.util

import android.content.Context
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeUtils {
    private val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy 'at' h:mm a", Locale.getDefault())
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.getDefault())

    private fun toZonedJava(instant: Instant, zone: TimeZone) =
        java.time.Instant.ofEpochMilli(instant.toEpochMilliseconds())
            .atZone(ZoneId.of(zone.id))

    fun formatDate(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): String =
        toZonedJava(instant, zone).format(dateFormatter)

    fun formatTime(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): String =
        toZonedJava(instant, zone).format(timeFormatter)

    fun formatDateTime(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): String =
        toZonedJava(instant, zone).format(dateTimeFormatter)

    fun formatShortDate(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): String =
        toZonedJava(instant, zone).format(shortDateFormatter)

    fun formatShortTime(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): String =
        formatTime(instant, zone)

    fun formatRelativeTime(instant: Instant, @Suppress("UNUSED_PARAMETER") context: Context): String {
        val now = Clock.System.now()
        val diffMillis = instant.toEpochMilliseconds() - now.toEpochMilliseconds()
        val diffMinutes = diffMillis / 60_000L
        val diffHours = diffMinutes / 60L
        val diffDays = diffHours / 24L

        return when {
            diffMillis < 0 -> "Overdue"
            diffMinutes < 1 -> "Just now"
            diffMinutes < 60 -> "${diffMinutes}m"
            diffHours < 24 -> "${diffHours}h"
            diffDays == 1L -> "Tomorrow"
            diffDays < 7 -> "${diffDays}d"
            else -> formatShortDate(instant)
        }
    }

    fun parseDate(dateString: String, zone: TimeZone = TimeZone.currentSystemDefault()): Instant? =
        runCatching { LocalDate.parse(dateString).atStartOfDayIn(zone) }.getOrNull()

    fun parseTime(timeString: String): LocalDateTime? =
        runCatching {
            val time = LocalTime.parse(timeString)
            LocalDate(2000, 1, 1).atTime(time)
        }.getOrNull()

    fun parseDateTime(
        dateString: String,
        timeString: String,
        zone: TimeZone = TimeZone.currentSystemDefault()
    ): Instant? = runCatching {
        LocalDate.parse(dateString).atTime(LocalTime.parse(timeString)).toInstant(zone)
    }.getOrNull()

    fun getStartOfDay(zone: TimeZone = TimeZone.currentSystemDefault()): Instant =
        Clock.System.now().toLocalDateTime(zone).date.atStartOfDayIn(zone)

    fun getEndOfDay(zone: TimeZone = TimeZone.currentSystemDefault()): Instant {
        val today = Clock.System.now().toLocalDateTime(zone).date
        return Instant.fromEpochMilliseconds(today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds() - 1)
    }

    fun getStartOfWeek(zone: TimeZone = TimeZone.currentSystemDefault()): Instant {
        val today = Clock.System.now().toLocalDateTime(zone).date
        val monday = today.minus(today.dayOfWeek.value - 1, DateTimeUnit.DAY)
        return monday.atStartOfDayIn(zone)
    }

    fun getEndOfWeek(zone: TimeZone = TimeZone.currentSystemDefault()): Instant =
        Instant.fromEpochMilliseconds(getStartOfWeek(zone).toEpochMilliseconds() + 7L * 24 * 60 * 60 * 1000 - 1)

    fun getStartOfMonth(zone: TimeZone = TimeZone.currentSystemDefault()): Instant {
        val today = Clock.System.now().toLocalDateTime(zone).date
        return LocalDate(today.year, today.monthNumber, 1).atStartOfDayIn(zone)
    }

    fun getEndOfMonth(zone: TimeZone = TimeZone.currentSystemDefault()): Instant {
        val today = Clock.System.now().toLocalDateTime(zone).date
        val firstNextMonth = LocalDate(today.year, today.monthNumber, 1).plus(1, DateTimeUnit.MONTH)
        return Instant.fromEpochMilliseconds(firstNextMonth.atStartOfDayIn(zone).toEpochMilliseconds() - 1)
    }

    fun isToday(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): Boolean =
        instant.toLocalDateTime(zone).date == Clock.System.now().toLocalDateTime(zone).date

    fun isTomorrow(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): Boolean =
        instant.toLocalDateTime(zone).date == Clock.System.now().toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY)

    fun isThisWeek(instant: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): Boolean {
        val date = instant.toLocalDateTime(zone).date
        val start = getStartOfWeek(zone).toLocalDateTime(zone).date
        val end = getEndOfWeek(zone).toLocalDateTime(zone).date
        return date in start..end
    }

    fun getTimeZoneDisplayName(): String = TimeZone.currentSystemDefault().id

    fun getAvailableTimeZones(): List<String> = TimeZone.availableZoneIds.sorted()
}
