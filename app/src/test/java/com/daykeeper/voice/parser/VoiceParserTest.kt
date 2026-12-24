package com.daykeeper.voice.parser

import com.daykeeper.domain.model.RepeatRule
import com.daykeeper.domain.model.ReminderPreset
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDate
import kotlinx.datetime.toLocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VoiceParserTest {

    private lateinit var parser: VoiceParser
    private val fixedNow = LocalDateTime(2025, 1, 15, 10, 0).toInstant(TimeZone.currentSystemDefault())

    @Before
    fun setup() {
        // Use fixed clock for testing
        Clock.fixed(fixedNow)
        parser = VoiceParser()
    }

    @Test
    fun testParseTodayWithTime() {
        val result = parser.parse("Meeting today at 2 PM", "en")

        assertNotNull(result.title)
        assertNotNull(result.startDateTime)
        assertEquals("Meeting", result.title)
        assertEquals(14, result.startDateTime?.atZone(TimeZone.currentSystemDefault()).hour)
    }

    @Test
    fun testParseTomorrowWithTime() {
        val result = parser.parse("Doctor appointment tomorrow at 10 AM", "en")

        assertNotNull(result.title)
        assertNotNull(result.startDateTime)
        assertEquals("Doctor appointment", result.title)
        val expectedDate = LocalDate.now(TimeZone.currentSystemDefault()).plusDays(1)
        assertEquals(expectedDate, result.startDateTime?.atZone(TimeZone.currentSystemDefault()).toLocalDate())
        assertEquals(10, result.startDateTime?.atZone(TimeZone.currentSystemDefault()).hour)
    }

    @Test
    fun testParseNextMonday() {
        val result = parser.parse("Team meeting next Monday at 9 AM", "en")

        assertNotNull(result.startDateTime)
        val dayOfWeek = result.startDateTime!!.atZone(TimeZone.currentSystemDefault()).dayOfWeek.value
        assertEquals(1, dayOfWeek) // Monday = 1
        assertEquals(9, result.startDateTime!!.atZone(TimeZone.currentSystemDefault()).hour)
    }

    @Test
    fun testParseWithReminders() {
        val result = parser.parse("Meeting with Ravi next Monday at 10 AM. Remind me 1 hour before and 1 day before.", "en")

        assertNotNull(result.reminders)
        assertTrue(result.reminders.size >= 2)
        val has1Hour = result.reminders.any { it.minutesBefore == 60 }
        val has1Day = result.reminders.any { it.minutesBefore == 1440 }
        assertTrue(has1Hour)
        assertTrue(has1Day)
    }

    @Test
    fun testParseWithLocation() {
        val result = parser.parse("Lunch at Central Park at 1 PM", "en")

        assertNotNull(result.location)
        assertEquals("Central Park", result.location)
    }

    @Test
    fun testParseAmbiguousDate() {
        val result = parser.parse("Meeting on Monday", "en")

        assertTrue(result.isAmbiguous)
        assertTrue(result.clarificationNeeded.any { it.contains("this") || it.contains("next") })
    }

    @Test
    fun testParseRecurrence() {
        val result = parser.parse("Weekly team meeting every Monday at 10 AM", "en")

        assertNotNull(result.repeatRule)
        assertTrue(result.repeatRule is RepeatRule.Weekly)
    }

    @Test
    fun testParseMalayalamToday() {
        val result = parser.parse("ഇന്ന് യോഗം 2 മണിക്ക്", "ml")

        assertNotNull(result.startDateTime)
        assertEquals(LocalDate.now(TimeZone.currentSystemDefault()), result.startDateTime!!.atZone(TimeZone.currentSystemDefault()).toLocalDate())
    }

    @Test
    fun testParseMalayalamTomorrow() {
        val result = parser.parse("നാളെ ഡോക്ടർ അപോയിന്മെന്റ് 10 മണിക്ക്", "ml")

        assertNotNull(result.startDateTime)
        assertEquals(LocalDate.now(TimeZone.currentSystemDefault()).plusDays(1), result.startDateTime!!.atZone(TimeZone.currentSystemDefault()).toLocalDate())
    }

    @Test
    fun testReminderPresets() {
        val presets = ReminderPreset.presets
        assertTrue(presets.size >= 8)
        assertNotNull(ReminderPreset.getById("15_min"))
        assertNotNull(ReminderPreset.getById("1_day"))
        assertEquals(0, ReminderPreset.getDefault().minutesBefore)
    }
}