package org.example.personalagent.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.example.personalagent.data.local.dao.ProviderProfileDao
import org.example.personalagent.data.local.entity.ProviderProfileEntity
import org.example.personalagent.data.remote.ModelClient
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.provider.ApiKeySanitizer
import org.example.personalagent.domain.provider.ChatCredentials
import org.example.personalagent.domain.provider.ModelConnectionResult
import org.example.personalagent.domain.provider.ModelErrorCategory
import org.example.personalagent.domain.provider.ProviderProfile
import org.example.personalagent.domain.provider.ProviderProfileDraft
import org.example.personalagent.domain.provider.ProviderProfileRepository
import org.example.personalagent.domain.provider.ProviderValidator
import org.example.personalagent.platform.clock.ClockProvider
import org.example.personalagent.platform.security.ApiKeyCipher
import java.util.UUID

class ProviderProfileRepositoryImpl(
    private val dao: ProviderProfileDao,
    private val cipher: ApiKeyCipher,
    private val modelClient: ModelClient,
    private val clock: ClockProvider
) : ProviderProfileRepository {
    override fun observeAll(): Flow<List<ProviderProfile>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: String): ProviderProfile? = dao.getById(id)?.toDomain()

    override suspend fun getCurrent(): ProviderProfile? = dao.getCurrent()?.toDomain()

    override suspend fun save(existingId: String?, draft: ProviderProfileDraft) {
        val existing = existingId?.let { dao.getById(it) }
        val existingHasKey = existing?.apiKeyCipher?.isNotBlank() == true
        ProviderValidator.validateDraft(draft, existingHasKey)?.let {
            throw IllegalArgumentException(it)
        }

        val sanitizedKey = ApiKeySanitizer.sanitize(draft.apiKey.orEmpty())
        val cipherText = when {
            sanitizedKey.isNotBlank() -> cipher.encrypt(sanitizedKey)
            existing != null -> existing.apiKeyCipher
            else -> throw IllegalArgumentException("API Key 不能为空")
        }
        val now = AbsoluteInstant.of(clock.now(), clock.zone()).epochMillis
        val id = existing?.id ?: UUID.randomUUID().toString()
        val shouldBeCurrent = existing?.isCurrent ?: (dao.getCurrent() == null)
        val entity = ProviderProfileEntity(
            id = id,
            name = draft.name.trim(),
            presetKey = draft.presetKey,
            baseUrl = draft.baseUrl.trim().trimEnd('/'),
            apiKeyCipher = cipherText,
            textModel = draft.textModel.trim(),
            imageModel = draft.imageModel?.trim()?.takeIf { it.isNotEmpty() },
            isCurrent = shouldBeCurrent,
            createdAtEpochMillis = existing?.createdAtEpochMillis ?: now,
            updatedAtEpochMillis = now
        )
        if (existing == null) {
            dao.insert(entity)
        } else {
            dao.update(entity)
        }
        if (dao.getCurrent() == null) {
            dao.setCurrent(id)
        }
    }

    override suspend fun delete(id: String) {
        dao.delete(id)
    }

    override suspend fun setCurrent(id: String) {
        dao.setCurrent(id)
    }

    override suspend fun testConnection(id: String): ModelConnectionResult {
        val entity = dao.getById(id) ?: return ModelConnectionResult(
            success = false,
            message = "模型档案不存在",
            category = ModelErrorCategory.INVALID_CONFIG
        )
        val apiKey = try {
            cipher.decrypt(entity.apiKeyCipher)
        } catch (e: Exception) {
            return ModelConnectionResult(
                success = false,
                message = "无法读取本机密钥，请重新填写 API Key",
                category = ModelErrorCategory.INVALID_CONFIG
            )
        }
        return modelClient.testConnection(
            baseUrl = entity.baseUrl,
            apiKey = apiKey,
            model = entity.textModel
        )
    }

    override suspend fun currentChatCredentials(): ChatCredentials {
        val entity = dao.getCurrent()
            ?: return ChatCredentials.Missing("尚未配置模型服务，请到设置中添加。")
        if (entity.apiKeyCipher.isBlank()) {
            return ChatCredentials.Missing("当前模型服务未填写 API Key，请到设置中补充。")
        }
        if (!ProviderValidator.validateBaseUrl(entity.baseUrl)) {
            return ChatCredentials.Missing("当前模型服务的 Base URL 无效，请到设置中检查。")
        }
        if (entity.textModel.isBlank()) {
            return ChatCredentials.Missing("当前模型服务未填写文本模型。")
        }
        val apiKey = try {
            cipher.decrypt(entity.apiKeyCipher)
        } catch (e: Exception) {
            return ChatCredentials.Missing("无法读取本机密钥，请到设置中重新填写 API Key。")
        }
        if (apiKey.isBlank()) {
            return ChatCredentials.Missing("当前模型服务的 API Key 为空，请到设置中补充。")
        }
        return ChatCredentials.Ready(
            baseUrl = entity.baseUrl,
            model = entity.textModel,
            apiKey = apiKey,
            presetKey = entity.presetKey,
            imageModel = entity.imageModel?.takeIf { it.isNotBlank() }
        )
    }

    private fun ProviderProfileEntity.toDomain(): ProviderProfile = ProviderProfile(
        id = id,
        name = name,
        presetKey = presetKey,
        baseUrl = baseUrl,
        hasApiKey = apiKeyCipher.isNotBlank(),
        textModel = textModel,
        imageModel = imageModel,
        isCurrent = isCurrent,
        createdAt = AbsoluteInstant(createdAtEpochMillis),
        updatedAt = AbsoluteInstant(updatedAtEpochMillis)
    )
}