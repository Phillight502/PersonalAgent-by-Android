package org.example.personalagent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.example.personalagent.data.local.entity.ProviderProfileEntity

@Dao
interface ProviderProfileDao {
    @Query("SELECT * FROM provider_profiles ORDER BY is_current DESC, updated_at DESC")
    fun observeAll(): Flow<List<ProviderProfileEntity>>

    @Query("SELECT * FROM provider_profiles WHERE id = :id")
    suspend fun getById(id: String): ProviderProfileEntity?

    @Query("SELECT * FROM provider_profiles WHERE is_current = 1 LIMIT 1")
    suspend fun getCurrent(): ProviderProfileEntity?

    @Insert
    suspend fun insert(entity: ProviderProfileEntity)

    @Update
    suspend fun update(entity: ProviderProfileEntity)

    @Query("DELETE FROM provider_profiles WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE provider_profiles SET is_current = 0")
    suspend fun clearCurrent()

    @Query("UPDATE provider_profiles SET is_current = 1 WHERE id = :id")
    suspend fun markCurrent(id: String)

    @Transaction
    suspend fun setCurrent(id: String) {
        clearCurrent()
        markCurrent(id)
    }
}