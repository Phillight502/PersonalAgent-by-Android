package org.example.personalagent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.example.personalagent.data.local.entity.MessageEntity

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY created_at DESC, id DESC LIMIT :limit")
    fun observeRecentDesc(limit: Int): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun getById(id: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: MessageEntity)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM messages")
    suspend fun clearAll()

    @Query("UPDATE messages SET attachment_digest = :digest WHERE id = :id")
    suspend fun updateAttachmentDigest(id: String, digest: String?)

    @Query(
        "SELECT attachment_uri FROM messages WHERE attachment_uri IS NOT NULL " +
            "UNION SELECT image_uri FROM messages WHERE image_uri IS NOT NULL"
    )
    suspend fun attachmentUris(): List<String>

    @Query(
        "SELECT id FROM messages WHERE role = :role ORDER BY created_at DESC, id DESC LIMIT 1"
    )
    suspend fun latestIdByRole(role: String): String?
}