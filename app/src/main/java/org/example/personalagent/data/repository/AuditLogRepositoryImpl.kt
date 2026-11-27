package org.example.personalagent.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.example.personalagent.data.local.dao.AuditLogDao
import org.example.personalagent.data.local.mapper.toDomain
import org.example.personalagent.data.local.mapper.toEntity
import org.example.personalagent.domain.model.AuditLog
import org.example.personalagent.domain.repository.AuditLogRepository

class AuditLogRepositoryImpl(
    private val dao: AuditLogDao
) : AuditLogRepository {
    override fun observeAll(): Flow<List<AuditLog>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun append(log: AuditLog): Long = dao.insert(log.toEntity())
}