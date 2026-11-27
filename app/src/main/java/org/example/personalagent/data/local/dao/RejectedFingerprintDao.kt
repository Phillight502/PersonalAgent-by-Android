package org.example.personalagent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.example.personalagent.data.local.entity.RejectedFingerprintEntity

@Dao
interface RejectedFingerprintDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RejectedFingerprintEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM rejected_fingerprints WHERE fingerprint = :fingerprint)")
    suspend fun exists(fingerprint: String): Boolean

    @Query("SELECT * FROM rejected_fingerprints ORDER BY created_at DESC, fingerprint DESC")
    fun observeAll(): Flow<List<RejectedFingerprintEntity>>

    @Query("DELETE FROM rejected_fingerprints WHERE fingerprint = :fingerprint")
    suspend fun delete(fingerprint: String)

    @Query("DELETE FROM rejected_fingerprints")
    suspend fun clear()
}