package org.example.personalagent.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "messages",
    indices = [Index(value = ["created_at"])]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val role: String,
    val text: String?,
    @ColumnInfo(name = "image_uri") val imageUri: String?,
    @ColumnInfo(name = "attachment_kind") val attachmentKind: String? = null,
    @ColumnInfo(name = "attachment_uri") val attachmentUri: String? = null,
    @ColumnInfo(name = "attachment_name") val attachmentName: String? = null,
    @ColumnInfo(name = "attachment_digest") val attachmentDigest: String? = null,
    @ColumnInfo(name = "trace") val trace: String? = null,
    @ColumnInfo(name = "created_at") val createdAtEpochMillis: Long
)