package com.daykeeper.reminder.scheduler

import com.daykeeper.domain.model.Reminder
import com.daykeeper.domain.model.ReminderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineDispatcher
import kotlinx.coroutines.test.TestCoroutineScope
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.*

@ExperimentalCoroutinesApi
class AlarmSchedulerTest {

    private val testDispatcher = TestCoroutineDispatcher()
    private val testScope = TestCoroutineScope(testDispatcher)
    private val zone = TimeZone.currentSystemDefault()
    private val baseTime = LocalDateTime(2025, 1, 15, 10, 0).toInstant(zone)

    @Before
    fun setup() {
        Clock.fixed(baseTime)
    }

    @Test
    fun testReminderIsPending() {
        val futureTime = baseTime.plusMillis(60 * 60 * 1000) // 1 hour from now
        val reminder = Reminder(
            id = 1,
            eventId = 100,
            triggerAt = futureTime,
            type = ReminderType.BeforeEvent,
            isEnabled = true,
            isDelivered = false
        )

        assertTrue(reminder.isPending)
        assertFalse(reminder.isOverdue)
        assertFalse(reminder.isDelivered)
    }

    @Test
    fun testReminderIsOverdue() {
        val pastTime = baseTime.minusMillis(30 * 60 * 1000) // 30 minutes ago
        val reminder = Reminder(
            id = 1,
            eventId = 100,
            triggerAt = pastTime,
            type = ReminderType.BeforeEvent,
            isEnabled = true,
            isDelivered = false
        )

        assertTrue(reminder.isOverdue)
        assertFalse(reminder.isPending)
    }

    @Test
    fun testReminderIsDelivered() {
        val futureTime = baseTime.plusMillis(60 * 60 * 1000)
        val reminder = Reminder(
            id = 1,
            eventId = 100,
            triggerAt = futureTime,
            type = ReminderType.BeforeEvent,
            isEnabled = true,
            isDelivered = true
        )

        assertFalse(reminder.isPending)
        assertFalse(reminder.isOverdue)
        assertTrue(reminder.isDelivered)
    }

    @Test
    fun testReminderSnoozed() {
        val futureTime = baseTime.plusMillis(60 * 60 * 1000)
        val snoozeUntil = baseTime.plusMillis(10 * 60 * 1000) // 10 minutes from now
        val reminder = Reminder(
            id = 1,
            eventId = 100,
            triggerAt = futureTime,
            type = ReminderType.BeforeEvent,
            isEnabled = true,
            isDelivered = false,
            snoozedUntil = snoozeUntil
        )

        assertTrue(reminder.isSnoozed)
        assertEquals(snoozeUntil, reminder.effectiveTriggerAt)
    }

    @Test
    fun testReminderSnoozeExpired() {
        val futureTime = baseTime.plusMillis(60 * 60 * 1000)
        val snoozeUntil = baseTime.minusMillis(10 * 60 * 1000) // 10 minutes ago
        val reminder = Reminder(
            id = 1,
            eventId = 100,
            triggerAt = futureTime,
            type = ReminderType.BeforeEvent,
            isEnabled = true,
            isDelivered = false,
            snoozedUntil = snoozeUntil
        )

        assertFalse(reminder.isSnoozed)
        assertEquals(futureTime, reminder.effectiveTriggerAt)
    }

    @Test
    fun testReminderDisabled() {
        val futureTime = baseTime.plusMillis(60 * 60 * 1000)
        val reminder = Reminder(
            id = 1,
            eventId = 100,
            triggerAt = futureTime,
            type = ReminderType.BeforeEvent,
            isEnabled = false,
            isDelivered = false
        )

        assertFalse(reminder.isPending)
        assertFalse(reminder.isOverdue)
    }

    @Test
    fun testAtEventReminderType() {
        val eventTime = baseTime.plusMillis(2 * 60 * 60 * 1000) // 2 hours from now
        val reminder = Reminder(
            id = 1,
            eventId = 100,
            triggerAt = eventTime,
            type = ReminderType.AtEventTime,
            isEnabled = true,
            isDelivered = false
        )

        assertEquals(ReminderType.AtEventTime, reminder.type)
        assertTrue(reminder.isPending)
    }

    @Test
    fun testCustomReminderType() {
        val customTime = baseTime.plusMillis(3 * 24 * 60 * 60 * 1000) // 3 days from now
        val reminder = Reminder(
            id = 1,
            eventId = 100,
            triggerAt = customTime,
            type = ReminderType.Custom,
            isEnabled = true,
            isDelivered = false
        )

        assertEquals(ReminderType.Custom, reminder.type)
    }
}