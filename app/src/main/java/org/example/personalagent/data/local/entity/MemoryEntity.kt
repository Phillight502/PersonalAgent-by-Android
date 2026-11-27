package org.example.personalagent.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "memories",
    indices = [Index(value = ["category"])]
)
data class MemoryEntity(
    @PrimaryKey val id: String,
    val category: String,
    val title: String?,
    val content: String,
    @ColumnInfo(name = "anniversary_epoch_day") val anniversaryEpochDay: Long?,
    @ColumnInfo(name = "anniversary_month_day") val anniversaryMonthDay: Int?,
    @ColumnInfo(name = "created_at") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "updated_at") val updatedAtEpochMillis: Long
)