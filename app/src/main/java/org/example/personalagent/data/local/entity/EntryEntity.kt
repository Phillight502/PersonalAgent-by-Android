package org.example.personalagent.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "entries",
    indices = [
        Index(value = ["date_epoch_day"]),
        Index(value = ["status"]),
        Index(value = ["category"])
    ]
)
data class EntryEntity(
    @PrimaryKey val id: String,
    val category: String,
    val title: String,
    val note: String?,
    @ColumnInfo(name = "date_epoch_day") val dateEpochDay: Long?,
    @ColumnInfo(name = "start_minute") val startMinute: Int?,
    @ColumnInfo(name = "end_minute") val endMinute: Int?,
    @ColumnInfo(name = "all_day") val allDay: Boolean,
    val location: String?,
    val participants: String?,
    val scope: String,
    val priority: String,
    @ColumnInfo(name = "repeat_rule") val repeatRule: String,
    @ColumnInfo(name = "reminder_enabled") val reminderEnabled: Boolean,
    @ColumnInfo(name = "remind_before_minutes") val remindBeforeMinutes: Int?,
    val status: String,
    val source: String,
    @ColumnInfo(name = "source_image_uri") val sourceImageUri: String?,
    @ColumnInfo(name = "created_at") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "updated_at") val updatedAtEpochMillis: Long,
    @ColumnInfo(name = "completed_at") val completedAtEpochMillis: Long?
)