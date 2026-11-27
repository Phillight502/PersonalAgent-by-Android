package org.example.personalagent.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.example.personalagent.data.local.dao.MemoryDao
import org.example.personalagent.data.local.mapper.toDomain
import org.example.personalagent.data.local.mapper.toEntity
import org.example.personalagent.domain.model.Memory
import org.example.personalagent.domain.model.MemoryCategory
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.repository.MemoryRepository
import org.example.personalagent.platform.clock.ClockProvider

class MemoryRepositoryImpl(
    private val dao: MemoryDao,
    private val clock: ClockProvider
) : MemoryRepository {
    override fun observeAll(): Flow<List<Memory>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeByCategory(category: MemoryCategory): Flow<List<Memory>> =
        dao.observeByCategory(category.name)
            .map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: String): Memory? = dao.getById(id)?.toDomain()

    override suspend fun create(memory: Memory) {
        dao.insert(memory.toEntity())
    }

    override suspend fun update(memory: Memory) {
        val existing = dao.getById(memory.id)?.toDomain()
            ?: throw IllegalArgumentException("memory not found: ${memory.id}")
        dao.update(
            memory.copy(
                createdAt = existing.createdAt,
                updatedAt = now()
            ).toEntity()
        )
    }

    override suspend fun delete(id: String) {
        dao.delete(id)
    }

    override suspend fun search(keyword: String, category: MemoryCategory?): List<Memory> =
        dao.search(keyword, category?.name).map { it.toDomain() }

    private fun now(): AbsoluteInstant = AbsoluteInstant.of(clock.now(), clock.zone())
}