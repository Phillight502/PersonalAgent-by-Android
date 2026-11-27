package org.example.personalagent.domain.repository

import kotlinx.coroutines.flow.Flow
import org.example.personalagent.domain.model.AuditActor
import org.example.personalagent.domain.model.AuditLog
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.Memory
import org.example.personalagent.domain.model.MemoryCategory
import org.example.personalagent.domain.model.Message
import org.example.personalagent.domain.model.RejectedFingerprint
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.model.time.EntryDate

interface EntryRepository {
    fun observeAll(): Flow<List<Entry>>
    fun observeBetween(from: EntryDate, to: EntryDate): Flow<List<Entry>>
    fun observeFiltered(status: EntryStatus?, category: EntryCategory?): Flow<List<Entry>>
    fun observeArchived(): Flow<List<Entry>>
    suspend fun getById(id: String): Entry?
    suspend fun create(entry: Entry, actor: AuditActor = AuditActor.USER)
    suspend fun update(entry: Entry, actor: AuditActor = AuditActor.USER)
    suspend fun delete(id: String, actor: AuditActor = AuditActor.USER)
    suspend fun clearAll()
    suspend fun setStatus(id: String, status: EntryStatus, actor: AuditActor = AuditActor.USER)
}

interface MessageRepository {
    fun observeRecent(limit: Int = 50): Flow<List<Message>>
    suspend fun getById(id: String): Message?
    suspend fun append(message: Message)
    suspend fun updateAttachmentDigest(id: String, digest: String?)
    suspend fun attachmentUris(): List<String>
    suspend fun delete(id: String)
    suspend fun clearAll()
    suspend fun latestAssistantId(): String?
}

interface MemoryRepository {
    fun observeAll(): Flow<List<Memory>>
    fun observeByCategory(category: MemoryCategory): Flow<List<Memory>>
    suspend fun getById(id: String): Memory?
    suspend fun create(memory: Memory)
    suspend fun update(memory: Memory)
    suspend fun delete(id: String)
    suspend fun search(keyword: String, category: MemoryCategory? = null): List<Memory>
}

interface SettingsRepository {
    val settings: Flow<Settings>
    suspend fun read(): Settings
    suspend fun update(settings: Settings)
    fun apiKey(): String
    suspend fun setLastReadMessageId(id: String?)
}

interface AuditLogRepository {
    fun observeAll(): Flow<List<AuditLog>>
    suspend fun append(log: AuditLog): Long
}

interface RejectedFingerprintRepository {
    fun observeAll(): Flow<List<RejectedFingerprint>>
    suspend fun add(fingerprint: RejectedFingerprint)
    suspend fun contains(fingerprint: String): Boolean
    suspend fun remove(fingerprint: String)
    suspend fun clear()
}