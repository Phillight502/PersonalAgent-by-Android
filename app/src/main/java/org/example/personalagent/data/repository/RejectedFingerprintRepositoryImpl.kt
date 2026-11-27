package org.example.personalagent.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.example.personalagent.data.local.dao.RejectedFingerprintDao
import org.example.personalagent.data.local.mapper.toDomain
import org.example.personalagent.data.local.mapper.toEntity
import org.example.personalagent.domain.model.RejectedFingerprint
import org.example.personalagent.domain.repository.RejectedFingerprintRepository

class RejectedFingerprintRepositoryImpl(
    private val dao: RejectedFingerprintDao
) : RejectedFingerprintRepository {
    override fun observeAll(): Flow<List<RejectedFingerprint>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun add(fingerprint: RejectedFingerprint) {
        dao.insert(fingerprint.toEntity())
    }

    override suspend fun contains(fingerprint: String): Boolean = dao.exists(fingerprint)

    override suspend fun remove(fingerprint: String) {
        dao.delete(fingerprint)
    }

    override suspend fun clear() {
        dao.clear()
    }
}