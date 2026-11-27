package org.example.personalagent.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "audit_logs",
    indices = [
        Index(value = ["created_at"]),
        Index(value = ["object_id"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actor: String,
    val action: String,
    @ColumnInfo(name = "object_type") val objectType: String,
    @ColumnInfo(name = "object_id") val objectId: String?,
    val summary: String?,
    val diff: String?,
    @ColumnInfo(name = "created_at") val createdAtEpochMillis: Long
)