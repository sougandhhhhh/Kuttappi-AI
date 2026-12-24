package com.daykeeper.data.local.converter

import androidx.room.TypeConverter
import com.daykeeper.domain.model.EventStatus
import com.daykeeper.domain.model.ReminderType
import com.daykeeper.domain.model.RepeatRule
import kotlinx.datetime.Instant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromInstant(instant: Instant?): Long? = instant?.toEpochMilliseconds()

    @TypeConverter
    fun toInstant(millis: Long?): Instant? = millis?.let { Instant.fromEpochMilliseconds(it) }

    @TypeConverter
    fun fromRepeatRule(rule: RepeatRule): String = json.encodeToString(rule)

    @TypeConverter
    fun toRepeatRule(jsonString: String): RepeatRule = runCatching {
        json.decodeFromString<RepeatRule>(jsonString)
    }.getOrDefault(RepeatRule.None)

    @TypeConverter
    fun fromEventStatus(status: EventStatus): Int = when (status) {
        EventStatus.Pending -> 0
        EventStatus.Completed -> 1
        EventStatus.Cancelled -> 2
    }

    @TypeConverter
    fun toEventStatus(value: Int): EventStatus = when (value) {
        1 -> EventStatus.Completed
        2 -> EventStatus.Cancelled
        else -> EventStatus.Pending
    }

    @TypeConverter
    fun fromReminderType(type: ReminderType): Int = when (type) {
        ReminderType.AtEventTime -> 0
        ReminderType.BeforeEvent -> 1
        ReminderType.Custom -> 2
    }

    @TypeConverter
    fun toReminderType(value: Int): ReminderType = when (value) {
        0 -> ReminderType.AtEventTime
        2 -> ReminderType.Custom
        else -> ReminderType.BeforeEvent
    }

    @TypeConverter
    fun fromLongList(list: List<Long>): String = json.encodeToString(list)

    @TypeConverter
    fun toLongList(jsonString: String): List<Long> = runCatching {
        json.decodeFromString<List<Long>>(jsonString)
    }.getOrDefault(emptyList())
}
