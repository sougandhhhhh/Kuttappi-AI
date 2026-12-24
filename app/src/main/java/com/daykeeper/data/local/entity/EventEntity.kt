package com.daykeeper.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("start_date_time"),
        Index("category_id"),
        Index("status"),
        Index("created_at")
    ]
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    @ColumnInfo(name = "start_date_time") val startDateTime: Instant,
    @ColumnInfo(name = "end_date_time") val endDateTime: Instant? = null,
    val location: String = "",
    @ColumnInfo(name = "category_id") val categoryId: Long = 1,
    @ColumnInfo(name = "repeat_rule") val repeatRule: String = "NONE",
    val status: Int = 0, // 0=Pending, 1=Completed, 2=Cancelled
    @ColumnInfo(name = "created_at") val createdAt: Instant = Clock.System.now(),
    @ColumnInfo(name = "updated_at") val updatedAt: Instant = Clock.System.now(),
    @ColumnInfo(name = "reminder_ids") val reminderIds: String = "[]"
) {
    companion object {
        const val STATUS_PENDING = 0
        const val STATUS_COMPLETED = 1
        const val STATUS_CANCELLED = 2
    }
}
