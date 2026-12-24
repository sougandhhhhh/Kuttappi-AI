package com.daykeeper.util

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TimeUtilsTest {

    private val zone = TimeZone.currentSystemDefault()
    private val baseTime = LocalDateTime(2025, 1, 15, 10, 0).toInstant(zone)

    @Before
    fun setup() {
        Clock.fixed(baseTime)
    }

    @Test
    fun testFormatDate() {
        val formatted = TimeUtils.formatDate(baseTime)
        assertNotNull(formatted)
        assertTrue(formatted.contains("Jan"))
        assertTrue(formatted.contains("15"))
        assertTrue(formatted.contains("2025"))
    }

    @Test
    fun testFormatTime() {
        val formatted = TimeUtils.formatTime(baseTime)
        assertNotNull(formatted)
        assertTrue(formatted.contains("10") || formatted.contains("AM") || formatted.contains("PM"))
    }

    @Test
    fun testFormatDateTime() {
        val formatted = TimeUtils.formatDateTime(baseTime)
        assertNotNull(formatted)
        assertTrue(formatted.contains("Jan"))
        assertTrue(formatted.contains("10"))
    }

    @Test
    fun testIsToday() {
        assertTrue(TimeUtils.isToday(baseTime))
        val tomorrow = baseTime.plusMillis(24 * 60 * 60 * 1000)
        assertTrue(!TimeUtils.isToday(tomorrow))
    }

    @Test
    fun testIsTomorrow() {
        val tomorrow = baseTime.plusMillis(24 * 60 * 60 * 1000)
        assertTrue(TimeUtils.isTomorrow(tomorrow))
        assertTrue(!TimeUtils.isTomorrow(baseTime))
    }

    @Test
    fun testGetStartOfDay() {
        val startOfDay = TimeUtils.getStartOfDay()
        val local = startOfDay.atZone(zone).toLocalDateTime()
        assertEquals(0, local.hour)
        assertEquals(0, local.minute)
        assertEquals(0, local.second)
    }

    @Test
    fun testGetEndOfDay() {
        val endOfDay = TimeUtils.getEndOfDay()
        val local = endOfDay.atZone(zone).toLocalDateTime()
        assertEquals(23, local.hour)
        assertEquals(59, local.minute)
    }

    @Test
    fun testGetStartOfWeek() {
        val startOfWeek = TimeUtils.getStartOfWeek()
        val local = startOfWeek.atZone(zone).toLocalDate()
        assertEquals(1, local.dayOfWeek.value) // Monday
    }

    @Test
    fun testGetStartOfMonth() {
        val startOfMonth = TimeUtils.getStartOfMonth()
        val local = startOfMonth.atZone(zone).toLocalDate()
        assertEquals(1, local.dayOfMonth)
    }

    @Test
    fun testRelativeTimeFuture() {
        val in1Hour = baseTime.plusMillis(60 * 60 * 1000)
        val relative = TimeUtils.formatRelativeTime(in1Hour, android.app.Application())
        assertTrue(relative.contains("1h") || relative.contains("60m"))
    }

    @Test
    fun testRelativeTimePast() {
        val past = baseTime.minusMillis(30 * 60 * 1000)
        val relative = TimeUtils.formatRelativeTime(past, android.app.Application())
        assertEquals("Overdue", relative)
    }

    @Test
    fun testRelativeTimeJustNow() {
        val relative = TimeUtils.formatRelativeTime(baseTime, android.app.Application())
        assertTrue(relative.contains("Just now") || relative.contains("0m"))
    }
}