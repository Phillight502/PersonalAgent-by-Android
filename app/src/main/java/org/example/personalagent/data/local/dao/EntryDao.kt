package org.example.personalagent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.example.personalagent.data.local.entity.EntryEntity

@Dao
interface EntryDao {
    @Query(
        "SELECT * FROM entries ORDER BY date_epoch_day IS NULL, date_epoch_day ASC, " +
            "start_minute IS NULL, start_minute ASC, id ASC"
    )
    fun observeAll(): Flow<List<EntryEntity>>

    @Query(
        "SELECT * FROM entries WHERE date_epoch_day IS NOT NULL " +
            "AND date_epoch_day BETWEEN :fromEpochDay AND :toEpochDay " +
            "ORDER BY date_epoch_day ASC, start_minute IS NULL, start_minute ASC, id ASC"
    )
    fun observeBetween(fromEpochDay: Long, toEpochDay: Long): Flow<List<EntryEntity>>

    @Query(
        "SELECT * FROM entries WHERE (:status IS NULL OR status = :status) " +
            "AND (:category IS NULL OR category = :category) " +
            "ORDER BY date_epoch_day IS NULL, date_epoch_day ASC, start_minute IS NULL, start_minute ASC, id ASC"
    )
    fun observeFiltered(status: String?, category: String?): Flow<List<EntryEntity>>

    @Query(
        "SELECT * FROM entries WHERE status != :activeStatus " +
            "ORDER BY updated_at DESC, id DESC"
    )
    fun observeArchived(activeStatus: String): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun getById(id: String): EntryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: EntryEntity)

    @Update
    suspend fun update(entity: EntryEntity)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM entries")
    suspend fun clearAll()

    @Query(
        "UPDATE entries SET status = :status, completed_at = :completedAt, updated_at = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun updateStatus(id: String, status: String, completedAt: Long?, updatedAt: Long)
}