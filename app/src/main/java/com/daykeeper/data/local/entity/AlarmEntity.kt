package com.daykeeper.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "alarms",
    indices = [
        Index("date"),
        Index("is_enabled"),
        Index("trigger_at_millis")
    ]
)
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** ISO-8601 local date YYYY-MM-DD in Asia/Kolkata */
    val date: String,
    /** 24-hour local time HH:mm */
    val time: String,
    @ColumnInfo(name = "trigger_at_millis") val triggerAtMillis: Long,
    /** "none", "daily", "weekly", "weekdays", "weekends" */
    val repeat: String = "none",
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "sound_enabled") val soundEnabled: Boolean = true,
    @ColumnInfo(name = "vibrate_enabled") val vibrateEnabled: Boolean = true,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long = System.currentTimeMillis()
)
