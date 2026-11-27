package org.example.personalagent.data.repository

import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.example.personalagent.data.local.dao.EntryDao
import org.example.personalagent.data.local.mapper.toDomain
import org.example.personalagent.data.local.mapper.toEntity
import org.example.personalagent.domain.audit.EntryChangeDescriber
import org.example.personalagent.domain.model.AuditAction
import org.example.personalagent.domain.model.AuditActor
import org.example.personalagent.domain.model.AuditLog
import org.example.personalagent.domain.model.AuditObjectType
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.repository.AuditLogRepository
import org.example.personalagent.domain.repository.EntryRepository
import org.example.personalagent.domain.repository.ReminderGateway
import org.example.personalagent.domain.repository.StatusBarGateway
import org.example.personalagent.platform.clock.ClockProvider

class EntryRepositoryImpl(
    private val dao: EntryDao,
    private val clock: ClockProvider,
    private val auditLogRepository: AuditLogRepository,
    private val reminderGateway: ReminderGateway? = null,
    private val statusBarGateway: StatusBarGateway? = null
) : EntryRepository {
    override fun observeAll(): Flow<List<Entry>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeBetween(from: EntryDate, to: EntryDate): Flow<List<Entry>> =
        dao.observeBetween(from.epochDay, to.epochDay)
            .map { entities -> entities.map { it.toDomain() } }

    override fun observeFiltered(status: EntryStatus?, category: EntryCategory?): Flow<List<Entry>> =
        dao.observeFiltered(status?.name, category?.name)
            .map { entities -> entities.map { it.toDomain() } }

    override fun observeArchived(): Flow<List<Entry>> =
        dao.observeArchived(EntryStatus.ACTIVE.name)
            .map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: String): Entry? = dao.getById(id)?.toDomain()

    override suspend fun create(entry: Entry, actor: AuditActor) {
        dao.insert(entry.toEntity())
        audit(
            entry = entry,
            action = AuditAction.CREATE,
            actor = actor,
            summary = EntryChangeDescriber.createSummary(entry),
            diff = null
        )
        syncReminder(entry)
        refreshStatusBar()
    }

    override suspend fun update(entry: Entry, actor: AuditActor) {
        val existing = dao.getById(entry.id)?.toDomain()
            ?: throw IllegalArgumentException("entry not found: ${entry.id}")
        existing.requireActive()
        require(entry.status == EntryStatus.ACTIVE) {
            "status changes must go through setStatus"
        }
        val updated = entry.copy(
            createdAt = existing.createdAt,
            completedAt = null,
            updatedAt = now()
        )
        dao.update(updated.toEntity())
        val diff = EntryChangeDescriber.updateDiff(existing, updated)
        if (diff != null) {
            audit(
                entry = updated,
                action = AuditAction.UPDATE,
                actor = actor,
                summary = "修改条目：${updated.title}",
                diff = diff
            )
        }
        syncReminder(updated)
        refreshStatusBar()
    }

    override suspend fun delete(id: String, actor: AuditActor) {
        val existing = dao.getById(id)?.toDomain() ?: return
        dao.delete(id)
        audit(
            entry = existing,
            action = AuditAction.DELETE,
            actor = actor,
            summary = "删除条目：${existing.title}",
            diff = null
        )
        runCatching { reminderGateway?.remove(id) }
            .onFailure { Log.w(TAG, "撤销提醒失败", it) }
        refreshStatusBar()
    }

    override suspend fun clearAll() {
        dao.clearAll()
        runCatching { reminderGateway?.cancelAll() }
            .onFailure { Log.w(TAG, "清空提醒失败", it) }
        refreshStatusBar()
    }

    override suspend fun setStatus(id: String, status: EntryStatus, actor: AuditActor) {
        val existing = dao.getById(id)?.toDomain() ?: return
        if (existing.status == status) return
        if (existing.status != EntryStatus.ACTIVE) {
            require(status == EntryStatus.ACTIVE) { "archived entry can only be restored" }
        }
        val updatedAt = now()
        val completedAt = if (status == EntryStatus.COMPLETED) updatedAt else null
        dao.updateStatus(id, status.name, completedAt?.epochMillis, updatedAt.epochMillis)
        syncReminder(existing.copy(status = status, completedAt = completedAt, updatedAt = updatedAt))
        val action = when (status) {
            EntryStatus.COMPLETED -> AuditAction.COMPLETE
            EntryStatus.CANCELLED -> AuditAction.CANCEL
            EntryStatus.ACTIVE -> AuditAction.RESTORE
        }
        val summary = when (status) {
            EntryStatus.COMPLETED -> "完成条目：${existing.title}"
            EntryStatus.CANCELLED -> "取消条目：${existing.title}"
            EntryStatus.ACTIVE -> "恢复条目：${existing.title}"
        }
        audit(entry = existing, action = action, actor = actor, summary = summary, diff = null)
        refreshStatusBar()
    }

    private suspend fun audit(
        entry: Entry,
        action: AuditAction,
        actor: AuditActor,
        summary: String,
        diff: String?
    ) {
        auditLogRepository.append(
            AuditLog(
                actor = actor,
                action = action,
                objectType = AuditObjectType.ENTRY,
                objectId = entry.id,
                summary = summary,
                diff = diff,
                createdAt = now()
            )
        )
    }

    private fun now(): AbsoluteInstant = AbsoluteInstant.of(clock.now(), clock.zone())

    private suspend fun syncReminder(entry: Entry) {
        runCatching { reminderGateway?.sync(entry) }
            .onFailure { Log.w(TAG, "同步提醒失败", it) }
    }

    private suspend fun refreshStatusBar() {
        runCatching { statusBarGateway?.refresh() }
            .onFailure { Log.w(TAG, "刷新常驻状态失败", it) }
    }

    suspend fun create(entry: Entry) = create(entry, AuditActor.USER)

    suspend fun update(entry: Entry) = update(entry, AuditActor.USER)

    suspend fun delete(id: String) = delete(id, AuditActor.USER)

    suspend fun setStatus(id: String, status: EntryStatus) = setStatus(id, status, AuditActor.USER)

    private companion object {
        const val TAG = "EntryRepository"
    }
}