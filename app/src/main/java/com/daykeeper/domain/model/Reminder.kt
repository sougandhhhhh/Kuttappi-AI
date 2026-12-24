package com.daykeeper.domain.model

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
data class Reminder(
    val id: Long = 0,
    val eventId: Long,
    val triggerAt: Instant,
    val type: ReminderType = ReminderType.BeforeEvent,
    val isEnabled: Boolean = true,
    val isDelivered: Boolean = false,
    val snoozedUntil: Instant? = null,
    val createdAt: Instant = Clock.System.now()
) {
    fun withId(id: Long): Reminder = copy(id = id)
    fun withDelivered(delivered: Boolean): Reminder = copy(isDelivered = delivered)
    fun withEnabled(enabled: Boolean): Reminder = copy(isEnabled = enabled)
    fun withSnoozedUntil(snoozedUntil: Instant?): Reminder = copy(snoozedUntil = snoozedUntil)
    fun withTriggerAt(triggerAt: Instant): Reminder = copy(triggerAt = triggerAt)

    val isPending: Boolean
        get() = isEnabled && !isDelivered && triggerAt >= Clock.System.now()

    val isOverdue: Boolean
        get() = isEnabled && !isDelivered && triggerAt < Clock.System.now()

    val isSnoozed: Boolean
        get() = snoozedUntil != null && snoozedUntil!! > Clock.System.now()

    val effectiveTriggerAt: Instant
        get() = snoozedUntil?.let { if (it > Clock.System.now()) it else triggerAt } ?: triggerAt
}

enum class ReminderType {
    AtEventTime,
    BeforeEvent,
    Custom
}

@Serializable
data class ReminderPreset(
    val id: String,
    val name: String,
    val minutesBefore: Long,
    val isDefault: Boolean = false
) {
    companion object {
        val presets = listOf(
            ReminderPreset("at_event", "At event time", 0, true),
            ReminderPreset("15_min", "15 minutes before", 15),
            ReminderPreset("30_min", "30 minutes before", 30),
            ReminderPreset("1_hour", "1 hour before", 60),
            ReminderPreset("2_hours", "2 hours before", 120),
            ReminderPreset("1_day", "1 day before", 1440),
            ReminderPreset("2_days", "2 days before", 2880),
            ReminderPreset("1_week", "1 week before", 10080)
        )

        fun getDefault(): ReminderPreset = presets.first { it.isDefault }
        fun getById(id: String): ReminderPreset? = presets.find { it.id == id }
    }
}