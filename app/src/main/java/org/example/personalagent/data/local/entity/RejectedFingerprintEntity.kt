package org.example.personalagent.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "rejected_fingerprints")
data class RejectedFingerprintEntity(
    @PrimaryKey val fingerprint: String,
    @ColumnInfo(name = "created_at") val createdAtEpochMillis: Long
)