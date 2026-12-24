package com.daykeeper.domain.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

data class Alarm(
    val id: Long = 0,
    val title: String,
    val date: LocalDate,
    val time: LocalTime,
    val triggerAtMillis: Long,
    val repeat: AlarmRepeat = AlarmRepeat.NONE,
    val isEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun withId(id: Long): Alarm = copy(id = id)
}

enum class AlarmRepeat(val wireValue: String, val label: String) {
    NONE("none", "Does not repeat"),
    DAILY("daily", "Daily"),
    WEEKDAYS("weekdays", "Weekdays"),
    WEEKENDS("weekends", "Weekends"),
    WEEKLY("weekly", "Weekly");

    companion object {
        fun fromWire(value: String?): AlarmRepeat =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: NONE
    }
}
