package com.daykeeper.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("event_id"),
        Index("trigger_at"),
        Index("is_enabled"),
        Index("is_delivered"),
        Index("snoozed_until")
    ]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "event_id") val eventId: Long,
    @ColumnInfo(name = "trigger_at") val triggerAt: Instant,
    val type: Int = 1, // 0=AtEventTime, 1=BeforeEvent, 2=Custom
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "is_delivered") val isDelivered: Boolean = false,
    @ColumnInfo(name = "snoozed_until") val snoozedUntil: Instant? = null,
    @ColumnInfo(name = "created_at") val createdAt: Instant = Clock.System.now()
) {
    companion object {
        const val TYPE_AT_EVENT = 0
        const val TYPE_BEFORE_EVENT = 1
        const val TYPE_CUSTOM = 2
    }
}
