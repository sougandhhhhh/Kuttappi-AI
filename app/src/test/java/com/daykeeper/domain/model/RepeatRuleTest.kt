package com.daykeeper.domain.model

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RepeatRuleTest {

    private val zone = TimeZone.currentSystemDefault()
    private val baseDate = LocalDate(2025, 1, 15) // Wednesday
    private val baseTime = LocalDateTime(2025, 1, 15, 10, 0)
    private val baseInstant = baseTime.toInstant(zone)

    @Before
    fun setup() {
        Clock.fixed(baseInstant)
    }

    @Test
    fun testDailyRecurrence() {
        val rule = RepeatRule.Daily(interval = 1)
        val next = rule.getNextOccurrence(baseInstant, zone)

        assertNotNull(next)
        val expected = baseInstant.plusMillis(24 * 60 * 60 * 1000)
        assertEquals(expected.epochMilliseconds, next!!.epochMilliseconds)
    }

    @Test
    fun testDailyRecurrenceWithInterval() {
        val rule = RepeatRule.Daily(interval = 3)
        val next = rule.getNextOccurrence(baseInstant, zone)

        assertNotNull(next)
        val expected = baseInstant.plusMillis(3 * 24 * 60 * 60 * 1000)
        assertEquals(expected.epochMilliseconds, next!!.epochMilliseconds)
    }

    @Test
    fun testWeeklyRecurrence() {
        val rule = RepeatRule.Weekly(interval = 1, daysOfWeek = setOf(1, 3, 5)) // Mon, Wed, Fri
        val next = rule.getNextOccurrence(baseInstant, zone)

        assertNotNull(next)
        // From Wednesday, next should be Friday (day 5)
        val nextDay = next!!.atZone(zone).dayOfWeek.value
        assertEquals(5, nextDay)
    }

    @Test
    fun testWeeklyRecurrenceNextWeek() {
        val rule = RepeatRule.Weekly(interval = 1, daysOfWeek = setOf(1)) // Monday only
        val next = rule.getNextOccurrence(baseInstant, zone)

        assertNotNull(next)
        // From Wednesday, next Monday is 5 days later
        val daysDiff = (next!!.epochMilliseconds - baseInstant.epochMilliseconds) / (24 * 60 * 60 * 1000)
        assertEquals(5, daysDiff)
    }

    @Test
    fun testMonthlyRecurrence() {
        val rule = RepeatRule.Monthly(interval = 1, dayOfMonth = 15)
        val next = rule.getNextOccurrence(baseInstant, zone)

        assertNotNull(next)
        val nextLocal = next!!.atZone(zone).toLocalDate()
        assertEquals(2, nextLocal.monthNumber) // February
        assertEquals(15, nextLocal.dayOfMonth)
    }

    @Test
    fun testMonthlyRecurrenceEndOfMonth() {
        // January 31st -> February 28th (or 29th in leap year)
        val jan31 = LocalDateTime(2025, 1, 31, 10, 0).toInstant(zone)
        val rule = RepeatRule.Monthly(interval = 1, dayOfMonth = 31)
        val next = rule.getNextOccurrence(jan31, zone)

        assertNotNull(next)
        val nextLocal = next!!.atZone(zone).toLocalDate()
        assertEquals(2, nextLocal.monthNumber)
        assertEquals(28, nextLocal.dayOfMonth) // 2025 is not a leap year
    }

    @Test
    fun testYearlyRecurrence() {
        val rule = RepeatRule.Yearly(interval = 1, month = 6, dayOfMonth = 15)
        val next = rule.getNextOccurrence(baseInstant, zone)

        assertNotNull(next)
        val nextLocal = next!!.atZone(zone).toLocalDate()
        assertEquals(2025, nextLocal.year)
        assertEquals(6, nextLocal.monthNumber)
        assertEquals(15, nextLocal.dayOfMonth)
    }

    @Test
    fun testYearlyRecurrenceNextYear() {
        val dec31 = LocalDateTime(2025, 12, 31, 10, 0).toInstant(zone)
        val rule = RepeatRule.Yearly(interval = 1, month = 1, dayOfMonth = 1)
        val next = rule.getNextOccurrence(dec31, zone)

        assertNotNull(next)
        val nextLocal = next!!.atZone(zone).toLocalDate()
        assertEquals(2026, nextLocal.year)
        assertEquals(1, nextLocal.monthNumber)
        assertEquals(1, nextLocal.dayOfMonth)
    }

    @Test
    fun testNoneRecurrence() {
        val rule = RepeatRule.None
        val next = rule.getNextOccurrence(baseInstant, zone)
        assertNull(next)
    }

    @Test
    fun testRecurrenceWithCount() {
        var count = 0
        var current = baseInstant
        val rule = RepeatRule.Daily(interval = 1, count = 3)

        while (count < 5) {
            val next = rule.getNextOccurrence(current, zone)
            if (next == null) break
            current = next!!
            count++
        }
        // Should only generate 3 occurrences (count = 3)
        assertEquals(3, count)
    }

    @Test
    fun testRecurrenceWithUntil() {
        val until = baseInstant.plusMillis(10 * 24 * 60 * 60 * 1000) // 10 days
        val rule = RepeatRule.Daily(interval = 1, until = until)
        var current = baseInstant
        var count = 0

        while (true) {
            val next = rule.getNextOccurrence(current, zone)
            if (next == null || next.epochMilliseconds > until.epochMilliseconds) break
            current = next!!
            count++
        }
        // Should generate occurrences for 10 days (including start day)
        assertEquals(10, count)
    }
}