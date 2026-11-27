package org.example.personalagent.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.example.personalagent.data.local.dao.MessageDao
import org.example.personalagent.data.local.mapper.toDomain
import org.example.personalagent.data.local.mapper.toEntity
import org.example.personalagent.domain.model.Message
import org.example.personalagent.domain.model.MessageRole
import org.example.personalagent.domain.repository.MessageRepository

class MessageRepositoryImpl(
    private val dao: MessageDao
) : MessageRepository {
    override fun observeRecent(limit: Int): Flow<List<Message>> =
        dao.observeRecentDesc(limit)
            .map { entities -> entities.asReversed().map { it.toDomain() } }

    override suspend fun getById(id: String): Message? = dao.getById(id)?.toDomain()

    override suspend fun append(message: Message) {
        dao.insert(message.toEntity())
    }

    override suspend fun updateAttachmentDigest(id: String, digest: String?) {
        dao.updateAttachmentDigest(id, digest)
    }

    override suspend fun attachmentUris(): List<String> = dao.attachmentUris()

    override suspend fun delete(id: String) {
        dao.delete(id)
    }

    override suspend fun clearAll() {
        dao.clearAll()
    }

    override suspend fun latestAssistantId(): String? =
        dao.latestIdByRole(MessageRole.ASSISTANT.name)
}